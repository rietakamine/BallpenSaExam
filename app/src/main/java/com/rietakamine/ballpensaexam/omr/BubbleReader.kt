package com.rietakamine.ballpensaexam.omr

import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.omr.template.Pt
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc
import kotlin.math.roundToInt

class BubbleReader(private val config: OmrConfig) {

    class Reading(
        val answers: List<Int>,
        val fills: List<List<Double>>,
        val studentId: String?,
        val idHasProblem: Boolean,
        val keyVersion: Int?,
    )

    /** [bin] = binarized flat sheet (ink = 255), [grid] = located bubble centres. */
    fun read(bin: Mat, grid: ResolvedGrid, idRowDigits: List<Int>): Reading = withMats {
        val ir = (grid.radius * config.innerRadiusFactor).roundToInt().coerceAtLeast(2)
        val size = 2 * ir + 1
        val mask = Mat.zeros(size, size, CvType.CV_8UC1).track()
        Imgproc.circle(mask, Point(ir.toDouble(), ir.toDouble()), ir, Scalar(255.0), Imgproc.FILLED)

        fun fill(c: Pt) = fillRatio(bin, mask, ir, c)
        fun decide(fills: List<Double>) = MarkDecider.decide(fills, config.markMinFill, config.dominanceGap)

        val fills = grid.questions.map { row -> row.map(::fill) }
        val answers = fills.map(::decide)

        val picks = grid.idColumns.map { column -> decide(column.map(::fill)) }
        val allBlank = picks.all { it == AnswerMark.BLANK }
        val idText = picks.map { if (it >= 0) ('0' + idRowDigits[it]) else '?' }.joinToString("")

        val versionPick =
            if (grid.keyVersion.isEmpty()) AnswerMark.BLANK else decide(grid.keyVersion.map(::fill))

        Reading(
            answers = answers,
            fills = fills,
            studentId = if (allBlank) null else idText,
            idHasProblem = allBlank || '?' in idText,
            keyVersion = versionPick.takeIf { it >= 0 },
        )
    }

    private fun fillRatio(bin: Mat, mask: Mat, ir: Int, centre: Pt): Double {
        val size = 2 * ir + 1
        val x = centre.x.roundToInt() - ir
        val y = centre.y.roundToInt() - ir
        if (x < 0 || y < 0 || x + size > bin.cols() || y + size > bin.rows()) return 0.0
        val roi = bin.submat(Rect(x, y, size, size))
        val ratio = Core.mean(roi, mask).`val`[0] / 255.0
        roi.release()
        return ratio
    }
}