package com.rietakamine.ballpensaexam.omr

import com.rietakamine.ballpensaexam.omr.template.Pt
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class SheetDetector(private val config: OmrConfig) {

    /** [markers] = every filled square seen. [corners] = TL, TR, BR, BL, or null. */
    class Detection(val markers: List<Pt>, val corners: List<Pt>?)

    private class Square(val centre: Pt, val side: Double)

    /** [gray] = full-resolution grayscale frame. Result is in that frame's pixel coordinates. */
    fun detect(gray: Mat, expectedAspect: Double): Detection {
        val frameArea = gray.rows().toDouble() * gray.cols()
        val squares = consistentSize(
            findSquares(
                gray, config.detectWidth,
                minSide = sqrt(frameArea * config.minMarkerAreaFrac),
                maxSide = sqrt(frameArea * config.maxMarkerAreaFrac),
            )
        )
        val centres = squares.map { it.centre }
        return Detection(centres, pickCorners(centres, expectedAspect, frameArea))
    }

    fun findCorners(gray: Mat, expectedAspect: Double): List<Pt>? = detect(gray, expectedAspect).corners

    /** Second pass on an already-flattened sheet, where the square size is known. */
    fun findMarkersNear(flatGray: Mat, side: Double): List<Pt> =
        findSquares(flatGray, flatGray.cols(), side * 0.55, side * 1.7).map { it.centre }

    // ---------------------------------------------------------------------------------

    private fun findSquares(gray: Mat, workWidth: Int, minSide: Double, maxSide: Double): List<Square> = withMats {
        val scale = workWidth.toDouble() / gray.cols()
        val small = Mat().track()
        if (scale == 1.0) gray.copyTo(small)
        else Imgproc.resize(gray, small, Size(), scale, scale, Imgproc.INTER_AREA)
        Imgproc.GaussianBlur(small, small, Size(5.0, 5.0), 0.0)

        val bin = Mat().track()
        Imgproc.adaptiveThreshold(
            small, bin, 255.0,
            Imgproc.ADAPTIVE_THRESH_MEAN_C, Imgproc.THRESH_BINARY_INV, 51, 12.0
        )

        val contours = mutableListOf<MatOfPoint>()
        val mode = if (config.outerMarkersOnly) Imgproc.RETR_EXTERNAL else Imgproc.RETR_LIST
        Imgproc.findContours(bin, contours, Mat().track(), mode, Imgproc.CHAIN_APPROX_SIMPLE)
        contours.forEach { it.track() }

        contours.mapNotNull { squareOf(it, minSide * scale, maxSide * scale, scale) }
    }

    private fun MatScope.squareOf(c: MatOfPoint, minS: Double, maxS: Double, scale: Double): Square? {
        val area = Imgproc.contourArea(c)
        if (area < minS * minS * 0.5) return null

        val rect = Imgproc.minAreaRect(MatOfPoint2f(*c.toArray()).track())
        val w = rect.size.width
        val h = rect.size.height
        if (w <= 0 || h <= 0) return null

        val lo = min(w, h)
        val hi = max(w, h)
        if (lo < minS || hi > maxS) return null
        // Square and solid. A filled circle (a marked bubble) only scores ~0.78 on fill.
        if (lo / hi < 0.7 || area / (w * h) < 0.85) return null

        return Square(Pt(rect.center.x / scale, rect.center.y / scale), (w + h) / 2 / scale)
    }

    /** Real registration squares are all the same size; drop blobs that aren't. */
    private fun consistentSize(all: List<Square>): List<Square> {
        if (all.size < 5) return all
        val median = all.map { it.side }.sorted()[all.size / 2]
        return all.filter { it.side in median * 0.65..median * 1.5 }
    }

    private fun pickCorners(c: List<Pt>, expectedAspect: Double, frameArea: Double): List<Pt>? {
        if (c.size < 4) return null
        val quad = listOf(
            c.minBy { it.x + it.y },   // TL
            c.maxBy { it.x - it.y },   // TR
            c.maxBy { it.x + it.y },   // BR
            c.minBy { it.x - it.y },   // BL
        )
        if (quad.toSet().size < 4) return null
        return quad.takeIf { isPlausible(it, expectedAspect, frameArea) }
    }

    private fun isPlausible(q: List<Pt>, expectedAspect: Double, frameArea: Double): Boolean {
        val (tl, tr, br, bl) = q
        val aspect = ((dist(tl, tr) + dist(bl, br)) / 2) / ((dist(tl, bl) + dist(tr, br)) / 2)
        if (abs(aspect / expectedAspect - 1) > config.aspectTolerance) return false

        val area = abs(
            q.indices.sumOf { i ->
                val a = q[i]; val b = q[(i + 1) % 4]
                a.x * b.y - b.x * a.y
            }
        ) / 2
        return area >= frameArea * config.minSheetAreaFrac
    }

    private fun dist(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)
}