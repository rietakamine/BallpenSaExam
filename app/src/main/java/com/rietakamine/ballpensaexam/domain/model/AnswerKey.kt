package com.rietakamine.ballpensaexam.domain.model

/** What one question is worth in each outcome. */
data class QuestionPoints(
    val correct: Double = DEFAULT_CORRECT,
    /** A single mark that is not an accepted answer. Negative = penalty. */
    val other: Double = 0.0,
    /** Added for any single mark, right or wrong. */
    val attempt: Double = 0.0,
) {
    companion object {
        const val DEFAULT_CORRECT = 1.0
    }
}

/**
 * One key set. Each question stores a bitmask of accepted choices (bit 0 = A, 0 = not set)
 * and optional points. Point lists use null for "use the default"; index 0 = question 1.
 */
class AnswerKey(
    val masks: List<Int>,
    val points: List<Double?> = emptyList(),
    val otherPoints: List<Double?> = emptyList(),
    val attemptPoints: List<Double?> = emptyList(),
) {
    val size: Int get() = masks.size
    val isComplete: Boolean get() = masks.isNotEmpty() && masks.all { it != 0 }

    /** [question] is 0-based. A blank or multiple mark (negative) is never accepted. */
    fun accepts(question: Int, given: Int): Boolean =
        given >= 0 && question in masks.indices && ((masks[question] shr given) and 1) == 1

    fun choices(question: Int): List<Int> =
        if (question !in masks.indices) emptyList()
        else (0 until MAX_CHOICES).filter { ((masks[question] shr it) and 1) == 1 }

    /** "B", or "A/B" when two answers are accepted. */
    fun label(question: Int): String = choices(question).joinToString("/") { ('A' + it).toString() }

    fun pointsFor(question: Int) = QuestionPoints(
        correct = points.getOrNull(question) ?: QuestionPoints.DEFAULT_CORRECT,
        other = otherPoints.getOrNull(question) ?: 0.0,
        attempt = attemptPoints.getOrNull(question) ?: 0.0,
    )

    companion object {
        const val MAX_CHOICES = 8
        fun single(choice: Int): Int = 1 shl choice
        fun mask(vararg choices: Int): Int = choices.fold(0) { m, c -> m or (1 shl c) }
    }
}