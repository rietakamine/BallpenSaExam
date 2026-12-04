package com.rietakamine.ballpensaexam.data.local.relation

import androidx.room.Embedded
import com.rietakamine.ballpensaexam.data.local.entity.ClassSectionEntity

data class SectionWithCount(
    @Embedded val section: ClassSectionEntity,
    val studentCount: Int,
)