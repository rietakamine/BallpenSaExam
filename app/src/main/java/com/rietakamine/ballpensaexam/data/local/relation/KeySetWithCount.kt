package com.rietakamine.ballpensaexam.data.local.relation

import androidx.room.Embedded
import com.rietakamine.ballpensaexam.data.local.entity.KeySetEntity

data class KeySetWithCount(
    @Embedded val keySet: KeySetEntity,
    /** How many questions have an answer set. */
    val answeredCount: Int,
)