package com.rietakamine.ballpensaexam.ui.review

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.omr.ResolvedGrid
import com.rietakamine.ballpensaexam.omr.ShadedMarks
import com.rietakamine.ballpensaexam.omr.template.Pt
import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
import com.rietakamine.ballpensaexam.omr.template.WarpGeometry

private val Green = Color(0xFF00C853)
private val Red = Color(0xFFFF1744)
private val Yellow = Color(0xFFFFC400)
private val Orange = Color(0xFFFF6D00)
private val Blue = Color(0xFF2979FF)
private val Pink = Color(0xFFFF4081)
private val Purple = Color(0xFF7C4DFF)
private val Magenta = Color(0xFFD500F9)

/**
 * Answer rows:
 *  - green  = shaded and correct
 *  - red    = shaded and wrong
 *  - purple = the correct answer that was NOT shaded (same size as the other rings, on wrong,
 *             multiple and unanswered rows)
 *  - orange = more than one shaded bubble; only the shaded bubbles are ringed
 *  - yellow = no shade / unanswered (whole row)
 * Pink = shaded student ID and key version bubbles.
 * Blue = every located bubble, magenta cross = where each black registration square SHOULD
 * be after flattening.
 */
fun DrawScope.drawSheetOverlay(
    spec: TemplateSpec,
    geometry: WarpGeometry,
    grid: ResolvedGrid,
    questionCount: Int,
    answers: List<Int>,
    key: AnswerKey,
    studentId: String?,
    shaded: ShadedMarks,
    showGrid: Boolean,
    showMarkers: Boolean,
) {
    val k = (size.width / geometry.width).toFloat()
    fun at(p: Pt) = Offset(p.x.toFloat() * k, p.y.toFloat() * k)

    val r = grid.radius.toFloat() * k
    val thick = Stroke(width = r * 0.35f)
    val ringR = r * 1.15f
    // Same size as the other rings so it never reaches into neighbouring bubbles.
    val keyR = ringR
    val keyStroke = Stroke(width = r * 0.3f)

    if (showGrid) {
        grid.questions.forEach { row -> row.forEach { drawCircle(Blue, r, at(it), style = thick) } }
        grid.idColumns.forEach { col -> col.forEach { drawCircle(Blue, r, at(it), style = thick) } }
    }

    if (showMarkers) {
        val arm = r * 1.6f
        spec.markers.map(geometry::map).forEach { m ->
            val c = at(m)
            drawLine(Magenta, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), strokeWidth = thick.width)
            drawLine(Magenta, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), strokeWidth = thick.width)
        }
    }

    fun bit(mask: Int, i: Int) = (mask shr i) and 1 == 1

    for (q in 0 until minOf(questionCount, grid.questions.size, key.size)) {
        val row = grid.questions[q]
        val given = answers.getOrElse(q) { AnswerMark.BLANK }
        val shadedMask = shaded.questions.getOrElse(q) { 0 }

        // Which bubbles count as shaded: a manual fix or a clean read is the one answer;
        // a multiple-mark row is exactly what the image showed.
        val marked: Set<Int> = when {
            given >= 0 -> setOf(given)
            given == AnswerMark.MULTIPLE ->
                row.indices.filter { bit(shadedMask, it) }.ifEmpty { row.indices.toList() }.toSet()
            else -> emptySet()
        }
        fun ringMissedKey() = key.choices(q).forEach { c ->
            if (c !in marked) row.getOrNull(c)?.let { drawCircle(Purple, keyR, at(it), style = keyStroke) }
        }

        when {
            given == AnswerMark.MULTIPLE -> {
                marked.forEach { drawCircle(Orange, ringR, at(row[it]), style = thick) }
                ringMissedKey()
            }
            key.accepts(q, given) -> drawCircle(Green, ringR, at(row[given]), style = thick)
            given >= 0 -> { drawCircle(Red, ringR, at(row[given]), style = thick); ringMissedKey() }
            else -> {
                row.forEach { drawCircle(Yellow, ringR, at(it), style = thick) }
                ringMissedKey()
            }
        }
    }

    // Student ID: a readable digit rings that digit; an unreadable column rings what was shaded.
    grid.idColumns.forEachIndexed { col, pts ->
        val ch = studentId?.getOrNull(col)
        val digitRow = if (ch != null && ch.isDigit()) spec.idRowDigits.indexOf(ch - '0') else -1
        val rows = if (digitRow >= 0) listOf(digitRow)
        else pts.indices.filter { bit(shaded.idColumns.getOrElse(col) { 0 }, it) }
        rows.forEach { drawCircle(Pink, ringR, at(pts[it]), style = thick) }
    }

    // Key version bubble(s), sheets that print one.
    grid.keyVersion.forEachIndexed { i, p ->
        if (bit(shaded.keyVersion, i)) drawCircle(Pink, ringR, at(p), style = thick)
    }
}