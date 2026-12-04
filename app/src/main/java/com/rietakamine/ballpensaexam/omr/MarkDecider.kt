package com.rietakamine.ballpensaexam.omr

import com.rietakamine.ballpensaexam.domain.model.AnswerMark

object MarkDecider {
    /**
     * @return index of the marked bubble, or AnswerMark.BLANK / AnswerMark.MULTIPLE.
     */
    fun decide(fills: List<Double>, markMinFill: Double, dominanceGap: Double): Int {
        val marked = fills.withIndex()
            .filter { it.value >= markMinFill }
            .sortedByDescending { it.value }
        return when {
            marked.isEmpty() -> AnswerMark.BLANK
            marked.size == 1 -> marked[0].index
            marked[0].value - marked[1].value >= dominanceGap -> marked[0].index
            else -> AnswerMark.MULTIPLE
        }
    }
}