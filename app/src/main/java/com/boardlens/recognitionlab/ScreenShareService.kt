package com.boardlens.recognitionlab

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.view.*
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import org.opencv.android.OpenCVLoader

class ScreenShareService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var panel: View? = null
    private var grid: GridView? = null
    private lateinit var wm: WindowManager
    private var gridOn = true
    @Volatile private var boardConfirmed = false
    @Volatile private var latestCandidate: FloatArray? = null
    @Volatile private var candidateWidth = 1
    @Volatile private var candidateHeight = 1
    private var engineIndex = 0
    private var engineLabel: TextView? = null
    private var detectionLabel: TextView? = null
    private var detectorThread: HandlerThread? = null
    private var detectorHandler: Handler? = null
    @Volatile private var lastProcessMs = 0L
    @Volatile private var missedFrames = 0

    private val engineNames = listOf("YOLO Medium", "YOLO Nano", "ChessRec", "ChessQ V6 Nano")
    private val engineIds = listOf("yolo_medium", "yolo_nano", "chessrec", "chessq_nano")

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
        openCvReady = runCatching { OpenCVLoader.initLocal() }.getOrDefault(false)
        detectorThread = HandlerThread("BoardLens-board-detector").also { it.start() }
        detectorHandler = Handler(detectorThread!!.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("BoardLens Recognition Lab")
            .setContentText("Screen sharing and automatic board detection").setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) ServiceCompat.startForeground(this, 4102, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(4102, notification)
        val code = intent?.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java) else legacyProjectionIntent(intent)
        val initialEngine = intent?.getStringExtra(EXTRA_ENGINE)
        engineIndex = engineIds.indexOf(initialEngine).takeIf { it >= 0 } ?: 0
        if (code == Activity.RESULT_OK && data != null && projection == null) startCapture(code, data)
        if (Settings.canDrawOverlays(this)) attachOverlay()
        updateEngineLabel()
        updateDetectionLabel(if (openCvReady) "Looking for chessboard…" else "OpenCV failed to load")
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun legacyProjectionIntent(intent: Intent?): Intent? = intent?.getParcelableExtra(EXTRA_DATA)

    private fun startCapture(code: Int, data: Intent) {
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mgr.getMediaProjection(code, data).also { p ->
            p.registerCallback(object : MediaProjection.Callback() { override fun onStop() { stopSelf() } }, Handler(mainLooper))
        }
        val dm = resources.displayMetrics
        val w = dm.widthPixels.coerceAtLeast(1)
        val h = dm.heightPixels.coerceAtLeast(1)
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        reader?.setOnImageAvailableListener({ source ->
            val now = SystemClock.elapsedRealtime()
            if (!openCvReady || now - lastProcessMs < 500L) {
                source.acquireLatestImage()?.close()
                return@setOnImageAvailableListener
            }
            lastProcessMs = now
            val frame = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val plane = frame.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val buffer = plane.buffer.duplicate()
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                val fw = frame.width
                val fh = frame.height
                val stride = plane.rowStride
                detectorHandler?.post {
                    val result = runCatching { BoardDetector.detect(bytes, fw, fh, stride) }.getOrNull()
                    Handler(mainLooper).post {
                        if (result != null) {
                            missedFrames = 0
                            if (!boardConfirmed) {
                                latestCandidate = result.points.copyOf()
                                candidateWidth = fw
                                candidateHeight = fh
                                grid?.setBoard(result.points, fw, fh, false)
                                updateDetectionLabel("Board size candidate · " + (result.confidence * 100).toInt() + "% geometry score")
                            }
                        } else {
                            missedFrames++
                            if (missedFrames >= 5 && !boardConfirmed) {
                                latestCandidate = null
                                grid?.setBoard(null, fw, fh, false)
                                updateDetectionLabel("Board not found · keep the full board visible")
                            }
                        }
                    }
                }
            } finally {
                frame.close()
            }
        }, detectorHandler)
        virtualDisplay = projection?.createVirtualDisplay(
            "BoardLensLab", w, h, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader?.surface, null, null
        )
    }

    private fun attachOverlay() {
        if (panel != null) return
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        grid = GridView(this).apply { visibility = View.VISIBLE }
        val gridParams = WindowManager.LayoutParams(-1, -1, type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        runCatching { wm.addView(grid, gridParams) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 12)
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 26f; setColor(Color.argb(238, 22, 24, 30)); setStroke(1, Color.argb(90, 255, 255, 255)) }
        }
        val dragHandle = TextView(this).apply { text = "BOARDLENS LAB • SHARING  ↕"; setTextColor(Color.WHITE); textSize = 12f; setPadding(4, 0, 4, 8) }
        box.addView(dragHandle)
        detectionLabel = TextView(this).apply { setTextColor(Color.rgb(120, 235, 180)); textSize = 12f; setPadding(4, 4, 4, 4) }
        box.addView(detectionLabel)
        engineLabel = TextView(this).apply { setTextColor(Color.WHITE); textSize = 12f; setPadding(4, 4, 4, 4) }
        box.addView(engineLabel)
        box.addView(Button(this).apply {
            text = "Confirm board size"
            setOnClickListener {
                val candidate = latestCandidate
                if (candidate != null) {
                    boardConfirmed = true
                    grid?.setBoard(candidate, candidateWidth, candidateHeight, true)
                    updateDetectionLabel("Board size confirmed · calibration locked")
                } else updateDetectionLabel("No board found to confirm")
            }
        })
        box.addView(Button(this).apply {
            text = "Re-detect board"
            setOnClickListener {
                boardConfirmed = false
                latestCandidate = null
                grid?.setBoard(null, resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels, false)
                missedFrames = 0
                updateDetectionLabel("Searching for board again…")
            }
        })
        box.addView(Button(this).apply {
            text = "Next recognition engine"
            setOnClickListener { engineIndex = (engineIndex + 1) % engineNames.size; updateEngineLabel() }
        })
        box.addView(Button(this).apply {
            text = "Hide detection overlay"
            setOnClickListener { gridOn = !gridOn; grid?.visibility = if (gridOn) View.VISIBLE else View.GONE; text = if (gridOn) "Hide detection overlay" else "Show detection overlay" }
        })
        box.addView(Button(this).apply { text = "Stop sharing"; setOnClickListener { stopSelf() } })
        box.addView(TextView(this).apply { text = "Drag panel to move"; setTextColor(Color.LTGRAY); textSize = 10f })
        val lp = WindowManager.LayoutParams(-2, -2, type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.END; x = 18; y = 120 }
        dragHandle.setOnTouchListener(object : View.OnTouchListener {
            var downX=0f; var downY=0f; var sx=0; var sy=0
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { downX=e.rawX; downY=e.rawY; sx=lp.x; sy=lp.y; return true }
                    MotionEvent.ACTION_MOVE -> { lp.x=(sx+downX-e.rawX).toInt(); lp.y=(sy+e.rawY-downY).toInt(); runCatching { wm.updateViewLayout(box, lp) }; return true }
                }
                return false
            }
        })
        panel = box
        runCatching { wm.addView(box, lp) }
    }

    private fun updateEngineLabel() {
        engineLabel?.text = "Selected: " + engineNames[engineIndex] + "\nPiece model: not connected yet"
    }

    private fun updateDetectionLabel(value: String) { detectionLabel?.text = value }

    override fun onDestroy() {
        runCatching { panel?.let(wm::removeView) }; panel=null
        runCatching { grid?.let(wm::removeView) }; grid=null
        virtualDisplay?.release(); virtualDisplay=null
        reader?.setOnImageAvailableListener(null, null)
        reader?.close(); reader=null
        projection?.stop(); projection=null
        detectorThread?.quitSafely(); detectorThread=null; detectorHandler=null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Recognition Lab capture", NotificationManager.IMPORTANCE_LOW))
    }

    private class GridView(context: Context) : View(context) {
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.argb(235,255,205,70); style=Paint.Style.STROKE; strokeWidth=3.0f }
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.WHITE; textSize=25f; typeface=Typeface.DEFAULT_BOLD; setShadowLayer(5f,0f,2f,Color.BLACK) }
        private var corners: FloatArray? = null
        private var frameWidth = 1
        private var frameHeight = 1
        private var confirmed = false

        fun setBoard(points: FloatArray?, sourceWidth: Int, sourceHeight: Int, isConfirmed: Boolean) {
            confirmed = isConfirmed
            corners = points?.copyOf()
            frameWidth = sourceWidth.coerceAtLeast(1)
            frameHeight = sourceHeight.coerceAtLeast(1)
            postInvalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val p = corners ?: run {
                canvas.drawText("Searching for chessboard…", 24f, 48f, label)
                return
            }
            fun point(index: Int): PointF = PointF(p[index * 2] * width / frameWidth, p[index * 2 + 1] * height / frameHeight)
            val tl=point(0); val tr=point(1); val br=point(2); val bl=point(3)
            line.color = if (confirmed) Color.argb(240,70,235,150) else Color.argb(240,255,205,70)
            val border=Path().apply { moveTo(tl.x,tl.y); lineTo(tr.x,tr.y); lineTo(br.x,br.y); lineTo(bl.x,bl.y); close() }
            canvas.drawPath(border,line)
            for (i in 1..7) {
                val t=i/8f
                val top=lerp(tl,tr,t); val bottom=lerp(bl,br,t)
                val left=lerp(tl,bl,t); val right=lerp(tr,br,t)
                canvas.drawLine(top.x,top.y,bottom.x,bottom.y,line)
                canvas.drawLine(left.x,left.y,right.x,right.y,line)
            }
            canvas.drawText(if (confirmed) "BOARD SIZE CONFIRMED" else "CHECK BOARD SIZE · TAP CONFIRM", tl.x, (tl.y-12f).coerceAtLeast(28f), label)
        }

        private fun lerp(a: PointF,b: PointF,t: Float)=PointF(a.x+(b.x-a.x)*t,a.y+(b.y-a.y)*t)
    }

    companion object {
        const val EXTRA_CODE="projection_code"
        const val EXTRA_DATA="projection_data"
        const val EXTRA_ENGINE="recognition_engine"
        private const val CHANNEL="recognition_lab_capture"
        @Volatile private var openCvReady = false
    }
}
