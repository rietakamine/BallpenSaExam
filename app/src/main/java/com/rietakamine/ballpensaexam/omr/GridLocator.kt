package com.rietakamine.ballpensaexam.omr

import com.rietakamine.ballpensaexam.omr.template.Pt
import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
import com.rietakamine.ballpensaexam.omr.template.WarpGeometry
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Rect
import org.opencv.imgproc.Imgproc
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Bubble centres in flattened-image pixels, after snapping to the printed circles. */
class ResolvedGrid(
    val questions: List<List<Pt>>,
    val idColumns: List<List<Pt>>,
    val keyVersion: List<Pt>,
    val radius: Double,
    val locatedShare: Double,
)

/**
 * The template says roughly where bubbles are. This finds the real printed circle near each
 * spot and uses its centre. Bubbles it can't find use the typical shift of their row.
 * Works the same on empty and filled bubbles: the outer outline is a disc either way.
 */
class GridLocator(private val config: OmrConfig) {

    fun locate(bin: Mat, spec: TemplateSpec, geometry: WarpGeometry, questionCount: Int): ResolvedGrid {
        val r = geometry.bubbleRadius
        val groups: List<List<Pt>> =
            spec.questions.take(questionCount).map { row -> row.map(geometry::map) } +
                    spec.idColumns.map { col -> col.map(geometry::map) } +
                    listOfNotNull(spec.keyVersion.takeIf { it.isNotEmpty() }?.map(geometry::map))

        val measured: List<List<Pt?>> = groups.map { g -> g.map { measure(bin, it, r) } }

        // Fallback shift for rows where fewer than two circles were found.
        val allShifts = groups.indices.flatMap { gi ->
            groups[gi].indices.mapNotNull { i -> measured[gi][i]?.let { shift(groups[gi][i], it) } }
        }
        val globalShift = medianShift(allShifts)

        var located = 0
        var total = 0
        val resolved = groups.indices.map { gi ->
            val expected = groups[gi]
            val shifts = expected.indices.mapNotNull { i -> measured[gi][i]?.let { shift(expected[i], it) } }
            val rowShift = if (shifts.size >= 2) medianShift(shifts) else globalShift

            expected.indices.map { i ->
                total++
                val m = measured[gi][i]
                val guess = Pt(expected[i].x + rowShift.x, expected[i].y + rowShift.y)
                if (m != null && hypot(m.x - guess.x, m.y - guess.y) <= r * config.snapOutlierFactor) {
                    located++
                    m
                } else guess
            }
        }

        val nq = minOf(questionCount, spec.questions.size)
        val nid = spec.idColumns.size
        return ResolvedGrid(
            questions = resolved.take(nq),
            idColumns = resolved.subList(nq, nq + nid),
            keyVersion = resolved.drop(nq + nid).firstOrNull().orEmpty(),
            radius = r,
            locatedShare = if (total == 0) 0.0 else located.toDouble() / total,
        )
    }

    /** Centre of the circle outline nearest to [centre], or null. */
    private fun measure(bin: Mat, centre: Pt, r: Double): Pt? = withMats {
        val half = (r * 1.8).roundToInt()
        val x0 = (centre.x.roundToInt() - half).coerceAtLeast(0)
        val y0 = (centre.y.roundToInt() - half).coerceAtLeast(0)
        val x1 = (centre.x.roundToInt() + half).coerceAtMost(bin.cols())
        val y1 = (centre.y.roundToInt() + half).coerceAtMost(bin.rows())
        if (x1 - x0 < 4 || y1 - y0 < 4) return@withMats null

        val roi = bin.submat(Rect(x0, y0, x1 - x0, y1 - y0)).track()
        val copy = roi.clone().track()
        val contours = mutableListOf<MatOfPoint>()
        Imgproc.findContours(copy, contours, Mat().track(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        contours.forEach { it.track() }

        val disc = PI * r * r
        var best: Pt? = null
        var bestDist = r * config.snapMaxOffsetFactor
        for (c in contours) {
            val area = Imgproc.contourArea(c)
            if (area < disc * 0.4 || area > disc * 2.2) continue
            val box = Imgproc.boundingRect(c)
            if (box.width.toDouble() / box.height !in 0.7..1.4) continue
            val m = Imgproc.moments(c)
            if (m.m00 == 0.0) continue
            val cx = m.m10 / m.m00 + x0
            val cy = m.m01 / m.m00 + y0
            val d = hypot(cx - centre.x, cy - centre.y)
            if (d < bestDist) { bestDist = d; best = Pt(cx, cy) }
        }
        best
    }

    private fun shift(from: Pt, to: Pt) = Pt(to.x - from.x, to.y - from.y)

    private fun medianShift(s: List<Pt>) =
        if (s.isEmpty()) Pt(0.0, 0.0) else Pt(median(s.map { it.x }), median(s.map { it.y }))

    private fun median(v: List<Double>): Double {
        val sorted = v.sorted()
        return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
    }
}