package com.rietakamine.ballpensaexam.domain.model

/**
 * An answer is stored as an Int: 0 = A, 1 = B, 2 = C ...
 * Negative values mean "no usable answer".
 */
object AnswerMark {
    const val BLANK = -1
    const val MULTIPLE = -2
}