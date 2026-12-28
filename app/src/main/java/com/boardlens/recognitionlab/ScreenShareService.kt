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
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class ScreenShareService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var panel: View? = null
    private var grid: GridView? = null
    private lateinit var wm: WindowManager
    private var gridOn = false
    private var engineIndex = 0
    private var engineLabel: TextView? = null

    private val engineNames = listOf("YOLO Medium", "YOLO Nano", "ChessRec", "ChessQ V6 Nano")
    private val engineIds = listOf("yolo_medium", "yolo_nano", "chessrec", "chessq_nano")

    override fun onCreate() { super.onCreate(); wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager; createChannel() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("BoardLens Recognition Lab")
            .setContentText("Screen sharing active for calibration testing").setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) ServiceCompat.startForeground(this, 4102, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(4102, notification)
        val code = intent?.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java) else legacyProjectionIntent(intent)
        val initialEngine = intent?.getStringExtra(EXTRA_ENGINE)
        engineIndex = engineIds.indexOf(initialEngine).takeIf { it >= 0 } ?: 0
        if (code == Activity.RESULT_OK && data != null && projection == null) startCapture(code, data)
        if (Settings.canDrawOverlays(this)) attachOverlay()
        updateEngineLabel()
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun legacyProjectionIntent(intent: Intent?): Intent? = intent?.getParcelableExtra(EXTRA_DATA)

    private fun startCapture(code: Int, data: Intent) {
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mgr.getMediaProjection(code, data).also { p ->
            p.registerCallback(object : MediaProjection.Callback() { override fun onStop() { stopSelf() } }, android.os.Handler(mainLooper))
        }
        val dm = resources.displayMetrics
        val w = dm.widthPixels.coerceAtLeast(1); val h = dm.heightPixels.coerceAtLeast(1)
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        reader?.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, android.os.Handler(mainLooper))
        virtualDisplay = projection?.createVirtualDisplay("BoardLensLab", w, h, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader?.surface, null, null)
    }

    private fun attachOverlay() {
        if (panel != null) return
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        grid = GridView(this).apply { visibility = View.GONE }
        val gridParams = WindowManager.LayoutParams(-1, -1, type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        runCatching { wm.addView(grid, gridParams) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(16, 12, 16, 12)
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 26f; setColor(Color.argb(238, 22, 24, 30)); setStroke(1, Color.argb(90, 255, 255, 255)) }
        }
        val dragHandle = TextView(this).apply { text = "BOARDLENS LAB • SHARING  ↕"; setTextColor(Color.WHITE); textSize = 12f; setPadding(4, 0, 4, 8) }
        box.addView(dragHandle)
        engineLabel = TextView(this).apply { setTextColor(Color.WHITE); textSize = 12f; setPadding(4, 4, 4, 4) }
        box.addView(engineLabel)
        box.addView(Button(this).apply {
            text = "Next recognition engine"
            setOnClickListener { engineIndex = (engineIndex + 1) % engineNames.size; updateEngineLabel() }
        })
        box.addView(Button(this).apply {
            text = "Show calibration grid"
            setOnClickListener { gridOn = !gridOn; grid?.visibility = if (gridOn) View.VISIBLE else View.GONE; text = if (gridOn) "Hide calibration grid" else "Show calibration grid" }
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
                }; return false
            }
        })
        panel = box; runCatching { wm.addView(box, lp) }
    }

    private fun updateEngineLabel() {
        engineLabel?.text = "Selected: ${engineNames[engineIndex]}\nAdapter status: not connected yet"
    }

    override fun onDestroy() {
        runCatching { panel?.let(wm::removeView) }; panel=null
        runCatching { grid?.let(wm::removeView) }; grid=null
        virtualDisplay?.release(); virtualDisplay=null; reader?.close(); reader=null; projection?.stop(); projection=null
        stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
    private fun createChannel() { if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Recognition Lab capture", NotificationManager.IMPORTANCE_LOW)) }

    private class GridView(context: Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.argb(220,80,220,255); style=Paint.Style.STROKE; strokeWidth=2.5f }
        private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.WHITE; textSize=26f; typeface=Typeface.DEFAULT_BOLD }
        override fun onDraw(c: Canvas) {
            val side=width.coerceAtMost(height)*0.78f; val x=(width-side)/2f; val y=(height-side)/2f
            c.drawRect(x,y,x+side,y+side,p)
            for (i in 1..7) { val q=i/8f; c.drawLine(x+side*q,y,x+side*q,y+side,p); c.drawLine(x,y+side*q,x+side,y+side*q,p) }
            c.drawText("DEBUG GRID • ALIGN TO BOARD",x,y.coerceAtLeast(30f)-8f,t)
        }
    }
    companion object { const val EXTRA_CODE="projection_code"; const val EXTRA_DATA="projection_data"; const val EXTRA_ENGINE="recognition_engine"; private const val CHANNEL="recognition_lab_capture" }
}
