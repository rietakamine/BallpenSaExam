package com.rietakamine.ballpensaexam.ui.review

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.omr.ResolvedGrid
import com.rietakamine.ballpensaexam.omr.template.Pt
import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
import com.rietakamine.ballpensaexam.omr.template.WarpGeometry

private val Green = Color(0xFF00C853)
private val Red = Color(0xFFFF1744)
private val Yellow = Color(0xFFFFC400)
private val Orange = Color(0xFFFF6D00)
private val Cyan = Color(0xFF00B8D4)
private val Magenta = Color(0xFFD500F9)

/**
 * thick green = correct, thick red = wrong (thin green = right answer), orange = multiple,
 * yellow = student ID, cyan = every located bubble, magenta cross = where each black
 * registration square SHOULD be after flattening.
 */
fun DrawScope.drawSheetOverlay(
    spec: TemplateSpec,
    geometry: WarpGeometry,
    grid: ResolvedGrid,
    questionCount: Int,
    answers: List<Int>,
    key: AnswerKey,
    studentId: String?,
    showGrid: Boolean,
    showMarkers: Boolean,
) {
    val k = (size.width / geometry.width).toFloat()
    fun at(p: Pt) = Offset(p.x.toFloat() * k, p.y.toFloat() * k)

    val r = grid.radius.toFloat() * k
    val thick = Stroke(width = r * 0.35f)
    val thin = Stroke(width = r * 0.15f)
    val ringR = r * 1.15f

    if (showGrid) {
        grid.questions.forEach { row -> row.forEach { drawCircle(Cyan, r, at(it), style = thin) } }
        grid.idColumns.forEach { col -> col.forEach { drawCircle(Cyan, r, at(it), style = thin) } }
    }

    if (showMarkers) {
        val arm = r * 1.6f
        spec.markers.map(geometry::map).forEach { m ->
            val c = at(m)
            drawLine(Magenta, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), strokeWidth = thin.width)
            drawLine(Magenta, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), strokeWidth = thin.width)
        }
    }

    for (q in 0 until minOf(questionCount, grid.questions.size, key.size)) {
        val row = grid.questions[q]
        val given = answers.getOrElse(q) { AnswerMark.BLANK }
        fun ringAccepted() = key.choices(q).forEach { c ->
            row.getOrNull(c)?.let { drawCircle(Green, ringR, at(it), style = thin) }
        }
        when {
            given == AnswerMark.MULTIPLE -> row.forEach { drawCircle(Orange, ringR, at(it), style = thick) }
            key.accepts(q, given) -> drawCircle(Green, ringR, at(row[given]), style = thick)
            given >= 0 -> { drawCircle(Red, ringR, at(row[given]), style = thick); ringAccepted() }
            else -> ringAccepted()
        }
    }

    studentId?.forEachIndexed { col, ch ->
        if (ch.isDigit() && col < grid.idColumns.size) {
            val row = spec.idRowDigits.indexOf(ch - '0')
            if (row >= 0) drawCircle(Yellow, ringR, at(grid.idColumns[col][row]), style = thick)
        }
    }
}