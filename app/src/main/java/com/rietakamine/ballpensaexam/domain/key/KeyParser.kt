package com.rietakamine.ballpensaexam.domain.key

import com.rietakamine.ballpensaexam.domain.QuestionSet
import com.rietakamine.ballpensaexam.domain.model.formatPoints

enum class KeyFormat { NUMBERED, PER_ITEM, COMPACT, EMPTY }

data class KeyProblem(val question: Int?, val message: String)

/** [masks] always has one entry per question (0 = missing/unreadable). */
class ParsedKey(
    val masks: List<Int>,
    val problems: List<KeyProblem>,
    val format: KeyFormat,
    /** Only filled for numbered input like "1.A 2pts". */
    val points: List<Double?> = emptyList(),
) {
    val isValid: Boolean get() = problems.isEmpty() && masks.isNotEmpty() && masks.all { it != 0 }
}

/**
 * Accepted input:
 *   ABCDADADEDDAD        one letter per question
 *   A B C D / A,B,C,D    one token per question; "AB" or "A/B" = either accepted
 *   1. A  1-A  1) A  1:A  2=B     numbered, in any order, one or many per line
 *   1.A 2pts  2.B 1.5 pts         numbered with optional points
 */
object KeyParser {
    private val ENTRY = Regex(
        """(\d{1,3})\s*[.):=\-–]?\s*([A-Z]+(?:\s*[/|]\s*[A-Z]+)*)(?:\s*[,;]?\s*(\d+(?:[.,]\d+)?)\s*(?:PTS?|POINTS?)\b)?"""
    )
    private val SEPARATORS = Regex("""[\s,;]+""")
    private val LEFTOVER = Regex("""[\s,;.\-–:)=]+""")

    fun parse(raw: String, questionCount: Int, choiceCount: Int): ParsedKey {
        val text = raw.replace("\uFEFF", "").trim().uppercase()
        if (text.isEmpty()) {
            return ParsedKey(List(questionCount) { 0 }, listOf(KeyProblem(null, "Nothing to import.")), KeyFormat.EMPTY)
        }
        return if (ENTRY.containsMatchIn(text)) numbered(text, questionCount, choiceCount)
        else sequence(text, questionCount, choiceCount)
    }

    /**
     * Key as text you can copy: "ABCD…" or space-separated when some questions accept two,
     * or numbered lines ("1. A 2pts") when any question has custom points.
     */
    fun format(masks: List<Int>, points: List<Double?> = emptyList()): String {
        val labels = masks.map { m ->
            (0 until 8).filter { ((m shr it) and 1) == 1 }.joinToString("") { ('A' + it).toString() }.ifEmpty { "?" }
        }
        if (points.any { it != null }) {
            return labels.indices.joinToString("\n") { i ->
                "${i + 1}. ${labels[i]}" + (points.getOrNull(i)?.let { " ${it.formatPoints()}pts" } ?: "")
            }
        }
        return if (labels.all { it.length == 1 }) labels.joinToString("") else labels.joinToString(" ")
    }

    private fun numbered(text: String, n: Int, choices: Int): ParsedKey {
        val problems = mutableListOf<KeyProblem>()
        val masks = IntArray(n)
        val points = arrayOfNulls<Double>(n)
        val seen = mutableSetOf<Int>()

        for (m in ENTRY.findAll(text)) {
            val q = m.groupValues[1].toInt()
            when {
                q !in 1..n -> problems += KeyProblem(q, "Q$q is outside 1-$n.")
                !seen.add(q) -> problems += KeyProblem(q, "Q$q appears more than once.")
                else -> {
                    masks[q - 1] = maskOf(q, m.groupValues[2].filter { it in 'A'..'Z' }, choices, problems)
                    m.groupValues[3].takeIf { it.isNotEmpty() }
                        ?.replace(',', '.')?.toDoubleOrNull()
                        ?.let { points[q - 1] = it }
                }
            }
        }

        val leftover = ENTRY.replace(text, " ").replace(LEFTOVER, "")
        if (leftover.isNotEmpty()) problems += KeyProblem(null, "Couldn't read: \"${leftover.take(20)}\".")

        val missing = (1..n).filter { it !in seen }
        if (missing.isNotEmpty()) {
            problems += KeyProblem(null, "Missing answers for questions ${QuestionSet.format(missing)}.")
        }
        return ParsedKey(masks.toList(), problems, KeyFormat.NUMBERED, points.toList())
    }

    private fun sequence(text: String, n: Int, choices: Int): ParsedKey {
        val problems = mutableListOf<KeyProblem>()

        val bad = text.filter { !it.isWhitespace() && it !in 'A'..'Z' && it !in ",;/|" }.toSet()
        if (bad.isNotEmpty()) problems += KeyProblem(null, "Unexpected characters: ${bad.joinToString(" ")}")

        val tokens = text.split(SEPARATORS).filter { it.isNotEmpty() }
        // One token per question wins when the count fits; otherwise read it as one long string.
        val perItem = tokens.size == n
        val items: List<String> =
            if (perItem) tokens.map { t -> t.filter { it in 'A'..'Z' } }
            else tokens.joinToString("").filter { it in 'A'..'Z' }.map { it.toString() }

        if (items.size != n) {
            problems += KeyProblem(null, "Found ${items.size} answers but this exam has $n questions.")
        }
        val masks = List(n) { i -> items.getOrNull(i)?.let { maskOf(i + 1, it, choices, problems) } ?: 0 }
        val format = if (perItem && tokens.size > 1) KeyFormat.PER_ITEM else KeyFormat.COMPACT
        return ParsedKey(masks, problems, format)
    }

    private fun maskOf(q: Int, letters: String, choices: Int, problems: MutableList<KeyProblem>): Int {
        if (letters.isEmpty()) {
            problems += KeyProblem(q, "Q$q has no answer.")
            return 0
        }
        var mask = 0
        for (ch in letters) {
            val index = ch - 'A'
            if (index >= choices) {
                problems += KeyProblem(q, "Q$q: \"$ch\" isn't a choice on this sheet (A-${'A' + choices - 1}).")
            } else {
                mask = mask or (1 shl index)
            }
        }
        return mask
    }
}