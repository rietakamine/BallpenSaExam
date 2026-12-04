package com.rietakamine.ballpensaexam.domain

import java.util.SortedSet

object QuestionSet {
    private val PART = Regex("""(\d{1,3})\s*(?:[-–]\s*(\d{1,3}))?""")

    private fun fail(message: String) = Result.failure<List<Int>>(IllegalArgumentException(message))

    /** "1-10, 15, 20-22" -> sorted, de-duplicated question numbers. */
    fun parse(text: String, max: Int): Result<List<Int>> {
        val parts = text.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return fail("Enter at least one question.")

        val out: SortedSet<Int> = sortedSetOf()
        for (part in parts) {
            val m = PART.matchEntire(part) ?: return fail("Can't read \"$part\". Use numbers like 1-10, 15.")
            val from = m.groupValues[1].toInt()
            val to = m.groupValues[2].ifEmpty { m.groupValues[1] }.toInt()
            if (from > to) return fail("\"$part\" is backwards.")
            if (from < 1 || to > max) return fail("\"$part\" is outside 1-$max.")
            for (n in from..to) out += n
        }
        return Result.success(out.toList())
    }

    /** [1,2,3,5,7,8] -> "1-3, 5, 7-8" */
    fun format(questions: List<Int>): String {
        val s = questions.distinct().sorted()
        if (s.isEmpty()) return ""
        val parts = mutableListOf<String>()
        var start = s[0]
        var prev = s[0]
        fun flush() { parts += if (start == prev) "$start" else "$start-$prev" }
        for (n in s.drop(1)) {
            if (n == prev + 1) prev = n else { flush(); start = n; prev = n }
        }
        flush()
        return parts.joinToString(", ")
    }
}

