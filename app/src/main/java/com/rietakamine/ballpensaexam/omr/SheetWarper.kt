package com.rietakamine.ballpensaexam.omr

import com.rietakamine.ballpensaexam.omr.template.Pt
import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
import com.rietakamine.ballpensaexam.omr.template.WarpGeometry
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.ceil
import kotlin.math.hypot

/** The caller owns [image] and must release it. */
class FlatSheet(
    val image: Mat,
    val markersMatched: Int,
    val markersExpected: Int,
    /** False = perspective correction only (too few squares matched). */
    val flattened: Boolean,
)

class SheetWarper(private val config: OmrConfig, private val detector: SheetDetector) {

    fun flatten(frame: Mat, corners: List<Pt>, spec: TemplateSpec, geometry: WarpGeometry): FlatSheet = withMats {
        // 1. Perspective from the 4 outer squares.
        val src = MatOfPoint2f(*corners.map { Point(it.x, it.y) }.toTypedArray()).track()
        val dst = MatOfPoint2f(*geometry.warpedCorners.map { Point(it.x, it.y) }.toTypedArray()).track()
        val transform = Imgproc.getPerspectiveTransform(src, dst).track()
        val flat = Mat().track()
        Imgproc.warpPerspective(
            frame, flat, transform,
            Size(geometry.width.toDouble(), geometry.height.toDouble()), Imgproc.INTER_LINEAR
        )

        // 2. Find every registration square in the roughly-flat image and pair it with the
        //    spot the template says it belongs.
        val expected = spec.markers.map(geometry::map)
        val gray = Mat().track().also { OmrImage.toGray(flat, it) }
        val found = detector.findMarkersNear(gray, spec.markerSize * geometry.scale)
        val pairs = matchMarkers(expected, found, config.markerMatchTolFrac * geometry.width)

        // 3. Bend the page so each square lands exactly where it should.
        val bent = if (pairs.size >= config.flattenMinMatches) bend(flat, pairs, geometry) else null
        FlatSheet(bent ?: flat.clone(), pairs.size, expected.size, flattened = bent != null)
    }

    /** One-to-one, nearest first. */
    private fun matchMarkers(expected: List<Pt>, found: List<Pt>, tol: Double): List<Pair<Pt, Pt>> {
        val candidates = expected.flatMapIndexed { ei, e ->
            found.mapIndexedNotNull { fi, f ->
                val d = hypot(f.x - e.x, f.y - e.y)
                if (d <= tol) Triple(ei, fi, d) else null
            }
        }.sortedBy { it.third }

        val usedExpected = BooleanArray(expected.size)
        val usedFound = BooleanArray(found.size)
        val pairs = mutableListOf<Pair<Pt, Pt>>()
        for ((ei, fi, _) in candidates) {
            if (usedExpected[ei] || usedFound[fi]) continue
            usedExpected[ei] = true
            usedFound[fi] = true
            pairs += expected[ei] to found[fi]
        }
        return pairs
    }

    /**
     * remap() builds each output pixel from a source position. At an expected square the
     * source position is where the square really is, so the shift there is (found - expected).
     * The spline spreads those shifts smoothly over the whole page.
     */
    private fun MatScope.bend(flat: Mat, pairs: List<Pair<Pt, Pt>>, g: WarpGeometry): Mat? {
        val tps = runCatching {
            ThinPlateSpline(
                points = pairs.map { it.first },
                shiftX = pairs.map { it.second.x - it.first.x },
                shiftY = pairs.map { it.second.y - it.first.y },
                norm = g.width.toDouble(),
                smoothing = config.tpsSmoothing,
            )
        }.getOrNull() ?: return null

        val w = g.width
        val h = g.height
        val gw = ceil(w / GRID_STEP.toDouble()).toInt()
        val gh = ceil(h / GRID_STEP.toDouble()).toInt()

        // Evaluate the spline on a coarse grid (node centres), then upscale: much cheaper
        // than evaluating it for every pixel.
        val sx = FloatArray(gw * gh)
        val sy = FloatArray(gw * gh)
        for (gy in 0 until gh) for (gx in 0 until gw) {
            val x = (gx + 0.5) * GRID_STEP - 0.5
            val y = (gy + 0.5) * GRID_STEP - 0.5
            sx[gy * gw + gx] = tps.shiftX(x, y).toFloat()
            sy[gy * gw + gx] = tps.shiftY(x, y).toFloat()
        }
        val coarseX = Mat(gh, gw, CvType.CV_32FC1).track().also { it.put(0, 0, sx) }
        val coarseY = Mat(gh, gw, CvType.CV_32FC1).track().also { it.put(0, 0, sy) }
        val fullSize = Size((gw * GRID_STEP).toDouble(), (gh * GRID_STEP).toDouble())
        val shiftXFull = Mat().track()
        val shiftYFull = Mat().track()
        Imgproc.resize(coarseX, shiftXFull, fullSize, 0.0, 0.0, Imgproc.INTER_LINEAR)
        Imgproc.resize(coarseY, shiftYFull, fullSize, 0.0, 0.0, Imgproc.INTER_LINEAR)

        // map = identity grid + shift
        val baseX = Mat(1, w, CvType.CV_32FC1).track().also { m -> m.put(0, 0, FloatArray(w) { it.toFloat() }) }
        val baseY = Mat(h, 1, CvType.CV_32FC1).track().also { m -> m.put(0, 0, FloatArray(h) { it.toFloat() }) }
        val mapX = Mat().track()
        val mapY = Mat().track()
        Core.repeat(baseX, h, 1, mapX)
        Core.repeat(baseY, 1, w, mapY)
        Core.add(mapX, shiftXFull.submat(0, h, 0, w).track(), mapX)
        Core.add(mapY, shiftYFull.submat(0, h, 0, w).track(), mapY)

        val out = Mat()
        Imgproc.remap(flat, out, mapX, mapY, Imgproc.INTER_LINEAR, Core.BORDER_REPLICATE)
        return out
    }

    private companion object {
        const val GRID_STEP = 20
    }
}