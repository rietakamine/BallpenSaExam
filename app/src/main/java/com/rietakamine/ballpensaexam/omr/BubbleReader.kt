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
        val shaded: ShadedMarks,
    )

    /** [bin] = binarized flat sheet (ink = 255), [grid] = located bubble centres. */
    fun read(
        bin: Mat,
        grid: ResolvedGrid,
        idRowDigits: List<Int>,
        idMinDigits: Int = grid.idColumns.size,
    ): Reading = withMats {
        val ir = (grid.radius * config.innerRadiusFactor).roundToInt().coerceAtLeast(2)
        val size = 2 * ir + 1
        val mask = Mat.zeros(size, size, CvType.CV_8UC1).track()
        Imgproc.circle(mask, Point(ir.toDouble(), ir.toDouble()), ir, Scalar(255.0), Imgproc.FILLED)

        fun fill(c: Pt) = fillRatio(bin, mask, ir, c)
        fun decide(fills: List<Double>) = MarkDecider.decide(fills, config.markMinFill, config.dominanceGap)

        val fills = grid.questions.map { row -> row.map(::fill) }
        val answers = fills.map(::decide)

        val picks = grid.idColumns.map { column -> decide(column.map(::fill)) }
        val id = readId(picks, idRowDigits, idMinDigits)

        val versionFills = grid.keyVersion.map(::fill)
        val versionPick = if (versionFills.isEmpty()) AnswerMark.BLANK else decide(versionFills)

        fun mask(row: List<Double>) =
            row.foldIndexed(0) { i, m, f -> if (f >= config.markMinFill) m or (1 shl i) else m }
        val shaded = ShadedMarks(
            questions = fills.map(::mask),
            idColumns = grid.idColumns.map { column -> mask(column.map(::fill)) },
            keyVersion = mask(versionFills),
        )

        Reading(
            answers = answers,
            fills = fills,
            studentId = id.text,
            idHasProblem = id.hasProblem,
            keyVersion = versionPick.takeIf { it >= 0 },
            shaded = shaded,
        )
    }

    private class IdReading(val text: String?, val hasProblem: Boolean)

    /**
     * Digit per column. When [minDigits] is below the column count, blank columns are allowed
     * at the left or right end only (a short ID); a blank in the middle is still a problem.
     * No columns at all (sheet without an ID grid) is not a problem, just no ID.
     */
    private fun readId(picks: List<Int>, rowDigits: List<Int>, minDigits: Int): IdReading {
        if (picks.isEmpty()) return IdReading(null, false)
        if (picks.all { it == AnswerMark.BLANK }) return IdReading(null, true)

        val first = picks.indexOfFirst { it != AnswerMark.BLANK }
        val last = picks.indexOfLast { it != AnswerMark.BLANK }
        val lenient = minDigits < picks.size
        val range = if (lenient) first..last else picks.indices
        val text = range.map { i -> picks[i].let { if (it >= 0) '0' + rowDigits[it] else '?' } }
            .joinToString("")
        val tooShort = text.length < minDigits
        return IdReading(text, '?' in text || tooShort)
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