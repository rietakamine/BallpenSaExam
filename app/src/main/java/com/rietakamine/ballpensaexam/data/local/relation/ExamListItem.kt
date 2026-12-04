package com.rietakamine.ballpensaexam.data.local.relation

import androidx.room.Embedded
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity

/** For the Home screen: exam plus how many scans are waiting / done. */
data class ExamListItem(
    @Embedded val exam: ExamEntity,
    val stagedCount: Int,
    val verifiedCount: Int,
)