package com.boardlens.recognitionlab
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.imgproc.Imgproc
import kotlin.math.max

/** Offline physical-board pipeline adapted from Let-It-Chessify Android (MIT). */
internal class PhysicalChessRecognizer(context: Context) {
    private val cornerDetector=CornerDetector(context)
    private val pieceDetector=PieceDetector(context)
    private val classifier=Classifier(context)
    data class Result(val preview:Bitmap,val fen:String,val boardConfidence:Double,val detectedPieces:Int,val classifiedPieces:Int,val details:List<String>,val warnings:List<String>)

    fun scan(source:Bitmap):Result {
        val bitmap=downscale(source,1500)
        val rgba=Mat(); val bgr=Mat()
        try {
            Utils.bitmapToMat(bitmap,rgba); Imgproc.cvtColor(rgba,bgr,Imgproc.COLOR_RGBA2BGR)
            val board=cornerDetector.detectPhysicalBoardCorners(bgr,0.5)
            val corners=board.corners ?: error("AI could not locate all four board corners. Try a photo showing the complete board.")
            val detections=pieceDetector.detectPieces(bgr,0.25)
            val assignments=BoardMapper.assignPiecesToSquares(detections,corners)
            val crops=mutableMapOf<Int,Mat>()
            try {
                for((square,assignment) in assignments){
                    val box=assignment.piece.bbox
                    val x=box[0].toInt().coerceIn(0,bgr.cols()-1); val y=box[1].toInt().coerceIn(0,bgr.rows()-1)
                    val w=(box[2]-box[0]).toInt().coerceAtLeast(1).coerceAtMost(bgr.cols()-x)
                    val h=(box[3]-box[1]).toInt().coerceAtLeast(1).coerceAtMost(bgr.rows()-y)
                    val crop=Mat(bgr,Rect(x,y,w,h)); val processed=Preprocessing.preprocessPhysicalCrop(crop)
                    crops[square]=Preprocessing.resizeToModelInput(processed,64)
                    crop.release(); processed.release()
                }
                val classifications=classifier.classifyBatch(crops,isPhysical=true)
                val labels=classifications.mapValues{it.value.label}
                val (fen,fenWarnings)=ChessFen.labelsToFen(labels,"w")
                val details=assignments.toSortedMap().mapNotNull{(sq,a)->
                    val c=classifications[sq] ?: return@mapNotNull null
                    "${a.squareName}: ${c.label} · ${(c.confidence*100).toInt()}% (box ${(a.piece.confidence*100).toInt()}%)"
                }
                val warnings=fenWarnings.toMutableList()
                if(board.confidence<0.60) warnings.add("Board corner confidence is low; check the detected outline.")
                if(assignments.size<detections.size) warnings.add("Some piece detections overlapped or fell outside the board and were skipped.")
                if(classifications.values.any{it.confidence<0.60f}) warnings.add("Some piece classifications have low confidence; verify them manually.")
                return Result(drawPreview(bitmap,corners,assignments,classifications),fen,board.confidence,detections.size,classifications.size,details,warnings)
            } finally { crops.values.forEach{it.release()} }
        } finally { rgba.release(); bgr.release() }
    }
    private fun downscale(b:Bitmap,maxEdge:Int):Bitmap{
        val edge=max(b.width,b.height); if(edge<=maxEdge)return b
        val s=maxEdge.toFloat()/edge
        return Bitmap.createScaledBitmap(b,(b.width*s).toInt().coerceAtLeast(1),(b.height*s).toInt().coerceAtLeast(1),true)
    }
    private fun drawPreview(source:Bitmap,corners:List<CornerOrdering.Point>,assignments:Map<Int,BoardMapper.SquareAssignment>,classes:Map<Int,Classifier.ClassResult>):Bitmap{
        val out=source.copy(Bitmap.Config.ARGB_8888,true); val canvas=Canvas(out)
        val outline=Paint(3).apply{color=android.graphics.Color.rgb(255,40,190);style=Paint.Style.STROKE;strokeWidth=(out.width/300f).coerceAtLeast(3f)}
        val path=Path().apply{moveTo(corners[0].x,corners[0].y);for(i in 1..3)lineTo(corners[i].x,corners[i].y);close()}
        canvas.drawPath(path,outline)
        val boxPaint=Paint(3).apply{color=android.graphics.Color.rgb(40,220,120);style=Paint.Style.STROKE;strokeWidth=(out.width/450f).coerceAtLeast(2f)}
        val textPaint=Paint(3).apply{color=android.graphics.Color.WHITE;textSize=(out.width/32f).coerceAtLeast(20f);setShadowLayer(4f,1f,1f,android.graphics.Color.BLACK)}
        for((sq,a) in assignments){
            val b=a.piece.bbox; canvas.drawRect(RectF(b[0].toFloat(),b[1].toFloat(),b[2].toFloat(),b[3].toFloat()),boxPaint)
            classes[sq]?.let{canvas.drawText("${it.label} ${(it.confidence*100).toInt()}%",b[0].toFloat(),(b[1].toFloat()-5f).coerceAtLeast(textPaint.textSize),textPaint)}
        }
        return out
    }
}