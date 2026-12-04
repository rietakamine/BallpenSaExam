package com.rietakamine.ballpensaexam.data.export

import com.rietakamine.ballpensaexam.data.local.relation.ScanWithStudent
import com.rietakamine.ballpensaexam.domain.model.formatPoints
import com.rietakamine.ballpensaexam.domain.scoring.GradingSetup
import java.util.Locale

object ResultsCsv {

    /** UTF-8 with a BOM (so Excel shows names correctly), CRLF line breaks, sorted by section then name. */
    /** [sectionsByStudent]: student row id -> section names. A student in several sections shows them all, "; " apart. */
    fun build(setup: GradingSetup, rows: List<ScanWithStudent>, sectionsByStudent: Map<Long, List<String>>): String {
        val header = listOf(
            "StudentID", "Name", "Email", "Section", "Key", "Score", "MaxScore", "Percent",
            "Correct", "Incorrect", "Wrong", "MultipleMarks", "Unattempted", "Marked", "NeedsCheck", "Emailed",
        )

        fun sectionOf(r: ScanWithStudent) = r.student?.id?.let { sectionsByStudent[it] }.orEmpty().joinToString("; ")

        val body = rows
            .sortedWith(
                compareBy<ScanWithStudent>(
                    { sectionOf(it).ifEmpty { "\uFFFF" }.lowercase() }, // no section last
                    { (it.student?.name ?: it.scan.studentId.orEmpty()).lowercase() },
                )
            )
            .map { row ->
                val scan = row.scan
                val o = setup.report(scan.answers, scan.keySetId).overall
                val t = o.tally
                listOf(
                    scan.studentId.orEmpty(),
                    row.student?.name.orEmpty(),
                    row.student?.email.orEmpty(),
                    sectionOf(row),
                    setup.keySets.firstOrNull { it.id == scan.keySetId }?.name.orEmpty(),
                    o.points.formatPoints(),
                    o.maxPoints.formatPoints(),
                    if (o.maxPoints > 0) String.format(Locale.US, "%.1f", o.points * 100 / o.maxPoints) else "",
                    t.correct.toString(),
                    t.incorrect.toString(),
                    t.wrong.toString(),
                    t.invalid.toString(),
                    t.unattempted.toString(),
                    t.attempted.toString(),
                    if (scan.needsAttention) "yes" else "",
                    if (scan.emailedAt != null) "yes" else "",
                )
            }

        return "\uFEFF" + (listOf(header) + body).joinToString("\r\n") { cells ->
            cells.joinToString(",") { field(it) }
        } + "\r\n"
    }

    private fun field(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else value
}