package com.boardlens.recognitionlab

import android.content.Context
import android.graphics.Bitmap
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import java.nio.FloatBuffer

/** Offline saved-image recognition using ChessTal's MIT-licensed 13-class CNN. */
internal class ChessTalRecognizer(private val context: Context) {
    fun scan(bitmap: Bitmap): String {
        check(bitmap.width >= 160 && bitmap.height >= 160) { "Image is too small." }
        val rgba = Mat()
        var warped = Mat()
        var warpedGray = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            val bytes = ByteArray(bitmap.width * bitmap.height * 4)
            rgba.get(0, 0, bytes)
            val corners = BoardDetector.detect(bytes, bitmap.width, bitmap.height, bitmap.width * 4)
                ?: return "No board found. Try a clearer saved screenshot with the complete board visible."
            val src = MatOfPoint2f(
                Point(corners.points[0].toDouble(), corners.points[1].toDouble()),
                Point(corners.points[2].toDouble(), corners.points[3].toDouble()),
                Point(corners.points[4].toDouble(), corners.points[5].toDouble()),
                Point(corners.points[6].toDouble(), corners.points[7].toDouble())
            )
            val dst = MatOfPoint2f(Point(0.0, 0.0), Point(512.0, 0.0), Point(512.0, 512.0), Point(0.0, 512.0))
            val transform = Imgproc.getPerspectiveTransform(src, dst)
            Imgproc.warpPerspective(rgba, warped, transform, Size(512.0, 512.0))
            Imgproc.cvtColor(warped, warpedGray, Imgproc.COLOR_RGBA2GRAY)

            val input = FloatArray(64 * 64 * 64)
            var offset = 0
            for (rank in 0 until 8) for (file in 0 until 8) {
                val margin = 3
                val tile = warpedGray.submat(Rect(file * 64 + margin, rank * 64 + margin, 64 - margin * 2, 64 - margin * 2))
                val resized = Mat()
                Imgproc.resize(tile, resized, Size(64.0, 64.0), 0.0, 0.0, Imgproc.INTER_AREA)
                val pixels = ByteArray(4096)
                resized.get(0, 0, pixels)
                for (pixel in pixels) input[offset++] = (pixel.toInt() and 0xFF) / 255.0f
                tile.release()
                resized.release()
            }

            val model = File(context.cacheDir, "chesstal.onnx")
            if (!model.exists()) context.assets.open("chesstal.onnx").use { source ->
                model.outputStream().use { target -> source.copyTo(target) }
            }
            val env = OrtEnvironment.getEnvironment()
            val options = ai.onnxruntime.OrtSession.SessionOptions()
            val session = env.createSession(model.absolutePath, options)
            options.close()
            try {
                val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(64, 64, 64, 1))
                try {
                    session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                        @Suppress("UNCHECKED_CAST")
                        val predictions = result.get(0).value as Array<FloatArray>
                        val labels = arrayOf("bb", "bk", "bn", "bp", "bq", "br", "empty", "wb", "wk", "wn", "wp", "wq", "wr")
                        val pieces = mapOf("bb" to 'b', "bk" to 'k', "bn" to 'n', "bp" to 'p', "bq" to 'q', "br" to 'r',
                            "wb" to 'B', "wk" to 'K', "wn" to 'N', "wp" to 'P', "wq" to 'Q', "wr" to 'R')
                        val board = Array(8) { CharArray(8) { ' ' } }
                        var confidence = 0.0
                        for (i in 0 until 64) {
                            val probs = predictions[i]
                            var best = 0
                            for (j in 1 until probs.size) if (probs[j] > probs[best]) best = j
                            confidence += probs[best]
                            board[i / 8][i % 8] = pieces[labels[best]] ?: ' '
                        }
                        val fen = buildString {
                            for (rank in 0 until 8) {
                                var empty = 0
                                for (file in 0 until 8) {
                                    val piece = board[rank][file]
                                    if (piece == ' ') empty++ else {
                                        if (empty > 0) { append(empty); empty = 0 }
                                        append(piece)
                                    }
                                }
                                if (empty > 0) append(empty)
                                if (rank != 7) append('/')
                            }
                        }
                        val average = (confidence / 64.0 * 100).toInt()
                        return "Board detected · geometry " + (corners.confidence * 100).toInt() +
                            "% · average square confidence " + average + "%\nPiece-placement FEN:\n" + fen +
                            "\n\nTurn and castling rights are not visible in a still image."
                    }
                } finally { tensor.close() }
            } finally { session.close() }
        } finally {
            rgba.release()
            warped.release()
            warpedGray.release()
        }
    }
}