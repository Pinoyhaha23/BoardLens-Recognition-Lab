package com.boardlens.recognitionlab

import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** Finds the outer quadrilateral of a square chessboard in a screen frame. */
internal object BoardDetector {
    data class Corners(val points: FloatArray, val confidence: Float) // TL, TR, BR, BL in source-frame pixels

    fun detect(rgbaBytes: ByteArray, width: Int, height: Int, rowStride: Int): Corners? {
        if (width < 80 || height < 80 || rgbaBytes.size < rowStride * height) return null
        val source = Mat(height, width, CvType.CV_8UC4)
        val gray = Mat()
        val small = Mat()
        val edges = Mat()
        val hierarchy = Mat()
        val contours = ArrayList<MatOfPoint>()
        try {
            val packed = ByteArray(width * height * 4)
            for (y in 0 until height) {
                System.arraycopy(rgbaBytes, y * rowStride, packed, y * width * 4, width * 4)
            }
            source.put(0, 0, packed)
            Imgproc.cvtColor(source, gray, Imgproc.COLOR_RGBA2GRAY)
            val scale = min(1.0, 960.0 / max(width, height))
            Imgproc.resize(gray, small, Size(max(1.0, width * scale), max(1.0, height * scale)))
            Imgproc.GaussianBlur(small, small, Size(5.0, 5.0), 0.0)
            Imgproc.Canny(small, edges, 45.0, 135.0)
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
            Imgproc.morphologyEx(edges, edges, Imgproc.MORPH_CLOSE, kernel)
            kernel.release()
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)

            val frameArea = small.cols().toDouble() * small.rows()
            var best: Corners? = null
            var bestScore = 0.0
            for (contour in contours) {
                val area = abs(Imgproc.contourArea(contour))
                if (area < frameArea * 0.035 || area > frameArea * 0.92) continue
                val curve = MatOfPoint2f(*contour.toArray())
                val approx = MatOfPoint2f()
                val perimeter = Imgproc.arcLength(curve, true)
                Imgproc.approxPolyDP(curve, approx, perimeter * 0.025, true)
                val pts = approx.toArray()
                curve.release(); approx.release()
                if (pts.size != 4) continue
                val polygon = MatOfPoint(*pts)
                val convex = Imgproc.isContourConvex(polygon)
                polygon.release()
                if (!convex) continue
                val ordered = order(pts) ?: continue
                val top = distance(ordered[0], ordered[1])
                val bottom = distance(ordered[3], ordered[2])
                val left = distance(ordered[0], ordered[3])
                val right = distance(ordered[1], ordered[2])
                val ratio = ((top + bottom) / 2.0) / max(1.0, (left + right) / 2.0)
                if (ratio !in 0.68..1.47) continue
                val sideBalance = min(ratio, 1.0 / ratio)
                val areaScore = area / frameArea
                val score = areaScore * (0.65 + 0.35 * sideBalance)
                if (score > bestScore) {
                    val coords = FloatArray(8)
                    ordered.forEachIndexed { i, p ->
                        coords[i * 2] = (p.x / scale).toFloat()
                        coords[i * 2 + 1] = (p.y / scale).toFloat()
                    }
                    best = Corners(coords, (sideBalance * min(1.0, areaScore * 2.5)).toFloat().coerceIn(0f, 1f))
                    bestScore = score
                }
            }
            return best
        } finally {
            source.release(); gray.release(); small.release(); edges.release(); hierarchy.release()
            contours.forEach { it.release() }
        }
    }

    private fun order(points: Array<Point>): Array<Point>? {
        if (points.size != 4) return null
        val tl = points.minByOrNull { it.x + it.y } ?: return null
        val br = points.maxByOrNull { it.x + it.y } ?: return null
        val tr = points.maxByOrNull { it.x - it.y } ?: return null
        val bl = points.minByOrNull { it.x - it.y } ?: return null
        val result = arrayOf(tl, tr, br, bl)
        if (result.toSet().size != 4) return null
        return result
    }

    private fun distance(a: Point, b: Point) = hypot(a.x - b.x, a.y - b.y)
}
