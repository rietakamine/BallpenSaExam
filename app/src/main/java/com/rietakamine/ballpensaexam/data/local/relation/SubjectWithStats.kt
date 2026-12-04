package com.rietakamine.ballpensaexam.data.local.relation

import androidx.room.Embedded
import com.rietakamine.ballpensaexam.data.local.entity.SubjectEntity

/** For the Home screen: a subject plus how many exams it holds and how many scans await review. */
data class SubjectWithStats(
    @Embedded val subject: SubjectEntity,
    val examCount: Int,
    val stagedCount: Int,
)
