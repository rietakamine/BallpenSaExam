package com.rietakamine.ballpensaexam.domain

import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.domain.model.ScoringRules
import com.rietakamine.ballpensaexam.domain.scoring.ScoreCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoringTest {
    // Key: Q1=A, Q2=B, Q3=C, Q4=D
    private val key = AnswerKey(listOf(1, 2, 4, 8))

    private fun report(answers: List<Int>, k: AnswerKey = key, rules: ScoringRules = ScoringRules()) =
        ScoreCalculator.report(answers, k, rules).overall

    @Test fun `default is one point per correct answer`() {
        val line = report(listOf(0, 1, 2, 3))
        assertEquals(4.0, line.points, 0.0)
        assertEquals(4.0, line.maxPoints, 0.0)
    }

    @Test fun `counts always add up to the total`() {
        // A correct, A wrong (key B), multiple marks, blank
        val t = report(listOf(0, 0, AnswerMark.MULTIPLE, AnswerMark.BLANK)).tally
        assertEquals(1, t.correct)
        assertEquals(1, t.wrong)
        assertEquals(1, t.invalid)
        assertEquals(1, t.unattempted)
        assertEquals(2, t.incorrect)
        assertEquals(3, t.attempted)
        assertEquals(2, t.answered)
        assertEquals(t.total, t.correct + t.incorrect + t.unattempted)
    }

    @Test fun `negative other-answer points penalise wrong and multiple marks, not blanks`() {
        val k = AnswerKey(key.masks, otherPoints = List(4) { -0.25 })
        val line = report(listOf(0, 0, AnswerMark.MULTIPLE, AnswerMark.BLANK), k)
        assertEquals(0.5, line.points, 0.0) // 1 - 0.25 - 0.25
    }

    @Test fun `positive other-answer points give partial credit, but multiple marks earn nothing`() {
        val k = AnswerKey(listOf(1, 1), otherPoints = listOf(0.5, 0.5))
        assertEquals(0.5, report(listOf(1, AnswerMark.MULTIPLE), k).points, 0.0)
    }

    @Test fun `attempted points are added for any single mark, right or wrong, never for blanks`() {
        val k = AnswerKey(listOf(1, 2, 4), attemptPoints = listOf(0.5, 0.5, 0.5))
        // Q1 correct (1 + 0.5), Q2 wrong (0 + 0.5), Q3 blank (0)
        val line = report(listOf(0, 0, AnswerMark.BLANK), k)
        assertEquals(2.0, line.points, 0.0)
        assertEquals(4.5, line.maxPoints, 0.0) // (1 + 0.5) * 3
    }

    @Test fun `custom correct points change the score and the maximum`() {
        val k = AnswerKey(key.masks, points = listOf(2.0, null, 0.5, null))
        val line = report(listOf(0, 1, 0, AnswerMark.BLANK), k) // Q1 2 + Q2 1 + Q3 wrong + Q4 blank
        assertEquals(3.0, line.points, 0.0)
        assertEquals(4.5, line.maxPoints, 0.0) // 2 + 1 + 0.5 + 1
    }

    @Test fun `floor at zero only when enabled`() {
        val k = AnswerKey(key.masks, otherPoints = List(4) { -1.0 })
        val allWrong = listOf(1, 0, 0, 0)
        assertEquals(-4.0, report(allWrong, k).points, 0.0)
        assertEquals(0.0, report(allWrong, k, ScoringRules(floorAtZero = true)).points, 0.0)
    }

    @Test fun `scores round half up to two decimals`() {
        val rules = ScoringRules()
        assertEquals(0.13, rules.finish(0.125), 0.0)
        assertEquals(-0.13, rules.finish(-0.125), 0.0)
        assertEquals(0.0, rules.finish(-0.0), 0.0)
    }

    @Test fun `a key can accept two answers`() {
        val twoWays = AnswerKey(listOf(AnswerKey.mask(0, 1)))
        assertEquals(1, report(listOf(1), twoWays).tally.correct)
        assertEquals(1, report(listOf(2), twoWays).tally.wrong)
    }
}