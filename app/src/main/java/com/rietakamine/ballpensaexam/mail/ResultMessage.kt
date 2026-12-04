package com.rietakamine.ballpensaexam.mail

import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.domain.model.formatPoints
import com.rietakamine.ballpensaexam.domain.scoring.ScoreReport
import kotlin.math.roundToInt

object ResultMessage {

    fun subject(examName: String) = "Your result: $examName"

    fun body(
        studentName: String,
        examName: String,
        report: ScoreReport,
        answers: List<Int>,
        key: AnswerKey,
        includeBreakdown: Boolean,
        senderName: String,
    ): String = buildString {
        val o = report.overall
        val t = o.tally
        val percent = if (o.maxPoints > 0) (o.points * 100 / o.maxPoints).roundToInt() else 0

        appendLine("Hi $studentName,")
        appendLine()
        appendLine("Here is your result for \"$examName\":")
        appendLine()
        appendLine("Score: ${o.points.formatPoints()} / ${o.maxPoints.formatPoints()} ($percent%)")
        appendLine("Correct: ${t.correct}   Incorrect: ${t.incorrect}   Unattempted: ${t.unattempted}")
        if (t.invalid > 0) {
            appendLine("(${t.invalid} question(s) had more than one answer marked and count as incorrect.)")
        }

        if (includeBreakdown) {
            val misses = (0 until key.size).filter { !key.accepts(it, answers.getOrElse(it) { AnswerMark.BLANK }) }
            appendLine()
            if (misses.isEmpty()) {
                appendLine("Perfect score. Nice work!")
            } else {
                appendLine("Items to review:")
                misses.forEach { i ->
                    val what = when (val given = answers.getOrElse(i) { AnswerMark.BLANK }) {
                        AnswerMark.BLANK -> "no answer marked"
                        AnswerMark.MULTIPLE -> "more than one answer marked"
                        else -> "you answered ${'A' + given}"
                    }
                    appendLine("  Q${i + 1}: $what, correct answer is ${key.label(i)}")
                }
            }
        }

        if (senderName.isNotBlank()) {
            appendLine()
            appendLine("Regards,")
            append(senderName)
        }
    }
}