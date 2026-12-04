package com.rietakamine.ballpensaexam.domain

import com.rietakamine.ballpensaexam.domain.key.KeyFormat
import com.rietakamine.ballpensaexam.domain.key.KeyParser
import org.junit.Assert.*
import org.junit.Test

class KeyParsingTest {
    @Test fun `compact string`() {
        val p = KeyParser.parse("ABCDADADEDDAD", questionCount = 13, choiceCount = 5)
        assertTrue(p.isValid)
        assertEquals(KeyFormat.COMPACT, p.format)
        assertEquals(1, p.masks[0])   // A
        assertEquals(16, p.masks[8])  // E
    }

    @Test fun `delimited tokens, with a two-answer item`() {
        val p = KeyParser.parse("A, B, AB, D", 4, 4)
        assertTrue(p.isValid)
        assertEquals(KeyFormat.PER_ITEM, p.format)
        assertEquals(listOf(1, 2, 3, 8), p.masks)
    }

    @Test fun `numbered lines in mixed styles`() {
        val p = KeyParser.parse("1. A\n2-B\n3) C", 3, 4)
        assertTrue(p.isValid)
        assertEquals(KeyFormat.NUMBERED, p.format)
        assertEquals(listOf(1, 2, 4), p.masks)
    }

    @Test fun `length mismatch is reported`() {
        val p = KeyParser.parse("ABC", 4, 4)
        assertFalse(p.isValid)
        assertTrue(p.problems.any { it.message.contains("3 answers") })
    }

    @Test fun `a letter beyond the sheet's choices is reported`() {
        val p = KeyParser.parse("ABCE", 4, 4)
        assertFalse(p.isValid)
        assertEquals(4, p.problems.first { it.question != null }.question)
    }

    @Test fun `missing and duplicate numbers are reported`() {
        val p = KeyParser.parse("1.A 1.B 3.C", 3, 4)
        assertFalse(p.isValid)
        assertTrue(p.problems.any { it.message.contains("more than once") })
        assertTrue(p.problems.any { it.message.contains("Missing") })
    }

    @Test fun `question sets parse and format`() {
        assertEquals(listOf(1, 2, 3, 5), QuestionSet.parse("1-3, 5", 10).getOrThrow())
        assertEquals("1-3, 5, 7-8", QuestionSet.format(listOf(1, 2, 3, 5, 7, 8)))
        assertTrue(QuestionSet.parse("0-3", 10).isFailure)
        assertTrue(QuestionSet.parse("5-3", 10).isFailure)
    }
    @Test fun `numbered entries can carry points`() {
        val p = KeyParser.parse("1.A 2pts 2.B 1.5 pts 3.C", 3, 4)
        assertTrue(p.isValid)
        assertEquals(listOf(1, 2, 4), p.masks)
        assertEquals(listOf(2.0, 1.5, null), p.points)
    }

    @Test fun `formatted text with points parses back to the same key`() {
        val text = KeyParser.format(listOf(1, 2), listOf(2.0, null))
        assertEquals("1. A 2pts\n2. B", text)
        val p = KeyParser.parse(text, 2, 4)
        assertEquals(listOf(1, 2), p.masks)
        assertEquals(listOf(2.0, null), p.points)
    }
}