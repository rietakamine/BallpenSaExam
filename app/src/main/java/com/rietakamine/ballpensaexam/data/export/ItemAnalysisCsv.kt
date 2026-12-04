package com.rietakamine.ballpensaexam.data.export

import com.rietakamine.ballpensaexam.domain.analysis.KeySetAnalysis
import com.rietakamine.ballpensaexam.domain.analysis.ScoreStats
import com.rietakamine.ballpensaexam.domain.analysis.SectionStat
import com.rietakamine.ballpensaexam.domain.model.formatPoints
import java.util.Locale

object ItemAnalysisCsv {

    /**
     * UTF-8 with a BOM (so Excel opens it correctly) and CRLF line breaks, like the results export.
     * [sections] should already be limited to the sections being exported.
     */
    fun build(
        examName: String,
        sections: List<SectionStat>,
        allSections: Boolean,
        overall: ScoreStats,
        keySets: List<KeySetAnalysis>,
        choices: Int,
    ): String {
        val rows = mutableListOf<List<String>>()

        rows += listOf("Exam", examName)
        rows += listOf("Sections", if (allSections) "All sections" else sections.joinToString("; ") { it.name })
        rows += listOf("Learners", overall.examinees.toString())
        rows += listOf("Mean Percentage Score (%)", overall.meanPercentage.f2())
        rows += listOf("Mean score", "${overall.meanScore.formatPoints()} / ${overall.meanMaxScore.formatPoints()}")
        rows += listOf("Highest (%)", overall.highestPercent.f1())
        rows += listOf("Lowest (%)", overall.lowestPercent.f1())
        rows += listOf("Median (%)", overall.medianPercent.f1())
        rows += listOf("Std dev (%)", overall.stdDevPercent.f1())

        if (sections.size > 1) {
            rows += emptyList<String>()
            rows += listOf("Section", "Learners", "Mean Percentage Score (%)")
            sections.forEach { rows += listOf(it.name, it.examinees.toString(), it.meanPercentage.f2()) }
        }

        keySets.forEach { set ->
            rows += emptyList<String>()
            rows += listOf("Key set", set.name, "Learners", set.examinees.toString())
            rows += listOf("Item", "Key") + List(choices) { ('A' + it).toString() } +
                listOf("Blank", "Multiple", "Correct", "Percent right", "Discrimination", "Difficulty")
            set.items.forEach { item ->
                rows += listOf(item.question.toString(), item.keyLabel) +
                    List(choices) { item.choiceCounts.getOrElse(it) { 0 }.toString() } +
                    listOf(
                        item.blank.toString(),
                        item.multiple.toString(),
                        item.correct.toString(),
                        item.percentCorrect.f1(),
                        item.discrimination?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                        item.difficulty.label,
                    )
            }
        }

        return "\uFEFF" + rows.joinToString("\r\n") { cells -> cells.joinToString(",") { field(it) } } + "\r\n"
    }

    private fun Double.f1() = String.format(Locale.US, "%.1f", this)
    private fun Double.f2() = String.format(Locale.US, "%.2f", this)

    private fun field(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else value
}
