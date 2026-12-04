package com.rietakamine.ballpensaexam.omr.template

/**
 * Bubbles to print filled in, so a blank sheet becomes an answer key sheet.
 *
 * @param masks        per question (index 0 = question 1), bit 0 = A. 0 = leave blank.
 * @param versionIndex key-version bubble to fill (0 = A), or null for none.
 */
class KeyShading(val masks: List<Int>, val versionIndex: Int? = null) {
    fun isMarked(question: Int, choice: Int): Boolean =
        masks.getOrElse(question) { 0 } and (1 shl choice) != 0
}
