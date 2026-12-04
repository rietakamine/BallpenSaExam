package com.rietakamine.ballpensaexam.domain.analysis

import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.domain.scoring.Outcome
import com.rietakamine.ballpensaexam.domain.scoring.ScoreCalculator
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The few fields analysis needs from a verified scan. Keeps this package free of Room. */
data class AnalysisScan(
    val answers: List<Int>,
    val keySetId: Long?,
    val score: Double,
    val maxScore: Double,
) {
    /** This learner's percentage score. */
    val percent: Double get() = if (maxScore > 0) score * 100 / maxScore else 0.0
}

enum class Difficulty(val label: String) { EASY("Easy"), MODERATE("Moderate"), DIFFICULT("Difficult") }

/** One row of the item analysis table. */
data class ItemStat(
    /** 1-based. */
    val question: Int,
    val keyLabel: String,
    val keyMask: Int,
    /** How many learners picked A, B, C ... (single marks only). */
    val choiceCounts: List<Int>,
    val blank: Int,
    /** Learners with more than one mark on this question. */
    val multiple: Int,
    val correct: Int,
    val total: Int,
    /** Upper group minus lower group (27% each), -1..1. Null when there are too few learners. */
    val discrimination: Double?,
) {
    val percentCorrect: Double get() = if (total > 0) correct * 100.0 / total else 0.0

    val difficulty: Difficulty
        get() = when {
            percentCorrect >= 75 -> Difficulty.EASY
            percentCorrect >= 25 -> Difficulty.MODERATE
            else -> Difficulty.DIFFICULT
        }

    /** True for every accepted answer, so keys with two accepted answers highlight both. */
    fun isKey(choice: Int): Boolean = ((keyMask shr choice) and 1) == 1
}

object ItemAnalyzer {
    private const val MIN_LEARNERS_FOR_DISCRIMINATION = 4
    private const val GROUP_FRACTION = 0.27

    /** [scans] must all be graded with [key]. [choices] is the number of bubbles per question. */
    fun analyze(scans: List<AnalysisScan>, key: AnswerKey, choices: Int): List<ItemStat> {
        if (scans.isEmpty()) return emptyList()

        val group = groupSize(scans.size)
        val ranked = scans.sortedByDescending { it.percent }
        val upper = if (group != null) ranked.take(group) else emptyList()
        val lower = if (group != null) ranked.takeLast(group) else emptyList()

        return List(key.size) { q ->
            val counts = IntArray(choices)
            var blank = 0
            var multiple = 0
            var correct = 0
            for (scan in scans) {
                val given = scan.answers.getOrElse(q) { AnswerMark.BLANK }
                when {
                    given == AnswerMark.MULTIPLE -> multiple++
                    given in 0 until choices -> counts[given]++
                    else -> blank++
                }
                if (isCorrect(given, key, q)) correct++
            }
            val discrimination = group?.let { k ->
                val u = upper.count { isCorrect(it.answers.getOrElse(q) { AnswerMark.BLANK }, key, q) }
                val l = lower.count { isCorrect(it.answers.getOrElse(q) { AnswerMark.BLANK }, key, q) }
                (u - l) / k.toDouble()
            }
            ItemStat(
                question = q + 1,
                keyLabel = key.label(q),
                keyMask = key.masks[q],
                choiceCounts = counts.toList(),
                blank = blank,
                multiple = multiple,
                correct = correct,
                total = scans.size,
                discrimination = discrimination,
            )
        }
    }

    private fun isCorrect(given: Int, key: AnswerKey, q: Int) =
        ScoreCalculator.classify(given, key, q) == Outcome.CORRECT

    private fun groupSize(n: Int): Int? =
        if (n < MIN_LEARNERS_FOR_DISCRIMINATION) null else max(1, (n * GROUP_FRACTION).roundToInt())
}

data class ScoreStats(
    val examinees: Int,
    val meanScore: Double,
    val meanMaxScore: Double,
    /** Mean Percentage Score: the average of every learner's percentage score. */
    val meanPercentage: Double,
    val highestPercent: Double,
    val lowestPercent: Double,
    val medianPercent: Double,
    /** Sample standard deviation of the percentage scores (0 for a single learner). */
    val stdDevPercent: Double,
)

/** Item analysis of one key set. With alternate keys (Set A/B) each set is analysed on its own. */
data class KeySetAnalysis(
    val id: Long,
    val name: String,
    val examinees: Int,
    val items: List<ItemStat>,
)

/** [sectionId] null = learners without a section. */
data class SectionStat(val sectionId: Long?, val name: String, val examinees: Int, val meanPercentage: Double)

object ScoreStatistics {

    fun of(scans: List<AnalysisScan>): ScoreStats? {
        if (scans.isEmpty()) return null
        val percents = scans.map { it.percent }.sorted()
        val n = percents.size
        val mean = percents.average()
        val median = if (n % 2 == 1) percents[n / 2] else (percents[n / 2 - 1] + percents[n / 2]) / 2
        val sd = if (n > 1) sqrt(percents.sumOf { (it - mean) * (it - mean) } / (n - 1)) else 0.0
        return ScoreStats(
            examinees = n,
            meanScore = scans.map { it.score }.average(),
            meanMaxScore = scans.map { it.maxScore }.average(),
            meanPercentage = mean,
            highestPercent = percents.last(),
            lowestPercent = percents.first(),
            medianPercent = median,
            stdDevPercent = sd,
        )
    }

    /** Just the MPS, for places that don't need the rest. Null with no scans. */
    fun meanPercentage(scans: List<AnalysisScan>): Double? =
        if (scans.isEmpty()) null else scans.map { it.percent }.average()
}
