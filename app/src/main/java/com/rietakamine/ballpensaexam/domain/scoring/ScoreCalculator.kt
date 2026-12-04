package com.rietakamine.ballpensaexam.domain.scoring

import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.domain.model.ScoringRules

enum class Outcome { CORRECT, WRONG, INVALID, UNATTEMPTED }

data class Tally(
    val total: Int = 0,
    val correct: Int = 0,
    val wrong: Int = 0,
    /** Multiple marks on one question. */
    val invalid: Int = 0,
    val unattempted: Int = 0,
) {
    /** correct + incorrect + unattempted == total, always. */
    val incorrect: Int get() = wrong + invalid
    /** Questions with any mark at all. */
    val attempted: Int get() = correct + incorrect
    /** Questions with exactly one mark. */
    val answered: Int get() = correct + wrong
}

data class ScoreLine(val name: String, val tally: Tally, val points: Double, val maxPoints: Double)

data class ScoreReport(val overall: ScoreLine)

object ScoreCalculator {

    fun classify(given: Int, key: AnswerKey, question: Int): Outcome = when {
        given == AnswerMark.MULTIPLE -> Outcome.INVALID
        given < 0 -> Outcome.UNATTEMPTED
        key.accepts(question, given) -> Outcome.CORRECT
        else -> Outcome.WRONG
    }

    /**
     * Per question:
     *   correct      -> correct + attempt
     *   other answer -> other   + attempt
     *   multiple     -> min(other, 0)   (never earns credit, still takes a penalty)
     *   blank        -> 0
     * The maximum assumes the best outcome on every question.
     */
    fun report(answers: List<Int>, key: AnswerKey, rules: ScoringRules): ScoreReport {
        var raw = 0.0
        var max = 0.0
        var correct = 0
        var wrong = 0
        var invalid = 0
        var blank = 0

        for (q in 0 until key.size) {
            val p = key.pointsFor(q)
            max += maxOf(p.correct, p.other, 0.0) + p.attempt
            when (classify(answers.getOrElse(q) { AnswerMark.BLANK }, key, q)) {
                Outcome.CORRECT -> { correct++; raw += p.correct + p.attempt }
                Outcome.WRONG -> { wrong++; raw += p.other + p.attempt }
                Outcome.INVALID -> { invalid++; raw += minOf(p.other, 0.0) }
                Outcome.UNATTEMPTED -> blank++
            }
        }
        val tally = Tally(key.size, correct, wrong, invalid, blank)
        return ScoreReport(ScoreLine("Total", tally, rules.finish(raw), rules.finish(max)))
    }
}