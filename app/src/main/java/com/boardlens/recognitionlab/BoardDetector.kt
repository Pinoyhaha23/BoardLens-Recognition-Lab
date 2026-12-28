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
        val smallColor = Mat()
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
            // Downscale before color conversion: avoids a full-resolution grayscale copy.
            val scale = min(1.0, 640.0 / max(width, height))
            Imgproc.resize(source, smallColor, Size(max(1.0, width * scale), max(1.0, height * scale)), 0.0, 0.0, Imgproc.INTER_AREA)
            Imgproc.cvtColor(smallColor, small, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(small, small, Size(5.0, 5.0), 0.0)
            Imgproc.Canny(small, edges, 45.0, 135.0)
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
            Imgproc.morphologyEx(edges, edges, Imgproc.MORPH_CLOSE, kernel)
            kernel.release()
            // External contours avoid spending time approximating hundreds of inner tile/piece edges.
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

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
            // Keep the live detector predictable and fast. The exhaustive checkerboard
            // sliding-window fallback was the source of long stalls on phone hardware.
            return best?.let { expandBoardBounds(it, width, height) }
        } finally {
            source.release(); smallColor.release(); small.release(); edges.release(); hierarchy.release()
            contours.forEach { it.release() }
        }
    }


    /**
     * Fallback for digital boards whose individual grid lines/pieces prevent the
     * outer edge from becoming one clean four-point contour. Scores square
     * candidates by the alternating light/dark tile pattern.
     */
    private fun detectAxisAlignedCheckerboard(gray: Mat, scale: Double): Corners? {
        val w = gray.cols()
        val h = gray.rows()
        val minSide = min(w, h)
        if (minSide < 100) return null
        val step = max(6, minSide / 50)
        val minCandidate = max(80, (minSide * 0.55).toInt())
        val maxCandidate = minSide
        var bestScore = 0.0
        var best: Corners? = null

        var side = minCandidate
        while (side <= maxCandidate) {
            var y = 0
            while (y + side <= h) {
                var x = 0
                while (x + side <= w) {
                    var light = 0.0
                    var dark = 0.0
                    var lightN = 0
                    var darkN = 0
                    for (row in 0 until 8) {
                        for (col in 0 until 8) {
                            // Four off-centre samples reduce interference from piece silhouettes.
                            val offsets = arrayOf(0.28 to 0.28, 0.72 to 0.28, 0.28 to 0.72, 0.72 to 0.72)
                            var tile = 0.0
                            for ((ox, oy) in offsets) {
                                val px = (x + (col + ox) * side / 8.0).toInt().coerceIn(0, w - 1)
                                val py = (y + (row + oy) * side / 8.0).toInt().coerceIn(0, h - 1)
                                tile += gray.get(py, px)[0]
                            }
                            tile /= offsets.size
                            if ((row + col) % 2 == 0) { light += tile; lightN++ }
                            else { dark += tile; darkN++ }
                        }
                    }
                    val contrast = abs(light / lightN - dark / darkN)
                    // Require a meaningful alternating tile contrast; reject plain square UI panels.
                    val areaFraction = (side.toDouble() * side / (w.toDouble() * h)).coerceIn(0.0, 1.0)
                    // Contrast validates the tile pattern; area rewards the complete board,
                    // rather than a smaller patch that happens to contain alternating squares.
                    val score = (contrast / 255.0) * sqrt(areaFraction)
                    if (score > bestScore && contrast >= 18.0) {
                        bestScore = score
                        val left = x / scale
                        val top = y / scale
                        val right = (x + side) / scale
                        val bottom = (y + side) / scale
                        best = Corners(floatArrayOf(left.toFloat(), top.toFloat(), right.toFloat(), top.toFloat(),
                            right.toFloat(), bottom.toFloat(), left.toFloat(), bottom.toFloat()),
                            (contrast / 90.0).toFloat().coerceIn(0f, 0.85f))
                    }
                    x += step
                }
                y += step
            }
            side += step
        }
        return best
    }


    /**
     * Digital board borders can be faint, causing the contour to sit just inside
     * the outermost squares. Expand modestly in X and Y to include the board frame.
     */
    private fun expandBoardBounds(board: Corners, frameWidth: Int, frameHeight: Int): Corners {
        val p = board.points.copyOf()
        val cx = (p[0] + p[2] + p[4] + p[6]) / 4f
        val cy = (p[1] + p[3] + p[5] + p[7]) / 4f
        for (i in 0 until 4) {
            val xIndex = i * 2
            val yIndex = xIndex + 1
            p[xIndex] = (cx + (p[xIndex] - cx) * 1.08f).coerceIn(0f, frameWidth.toFloat())
            p[yIndex] = (cy + (p[yIndex] - cy) * 1.02f).coerceIn(0f, frameHeight.toFloat())
        }
        return Corners(p, board.confidence)
    }

    private fun quadArea(points: FloatArray): Double {
        if (points.size < 8) return 0.0
        var sum = 0.0
        for (i in 0..3) {
            val j = (i + 1) % 4
            sum += points[i * 2] * points[j * 2 + 1] - points[j * 2] * points[i * 2 + 1]
        }
        return abs(sum) * 0.5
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
