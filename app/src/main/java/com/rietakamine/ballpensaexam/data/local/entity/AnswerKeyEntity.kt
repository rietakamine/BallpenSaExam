package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey

@Entity(
    tableName = "answer_keys",
    primaryKeys = ["keySetId", "questionNumber"],
    foreignKeys = [
        ForeignKey(KeySetEntity::class, parentColumns = ["id"], childColumns = ["keySetId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class AnswerKeyEntity(
    val keySetId: Long,
    val questionNumber: Int,
    /** Bitmask of accepted choices (bit 0 = A). 0 = answer not set (a row can exist for points only). */
    val correctMask: Int,
    /** Points for a correct answer. Null = 1. */
    val points: Double? = null,
    /** Points for a different single answer ("other answer"). Null = 0. */
    val otherPoints: Double? = null,
    /** Bonus for marking any single answer. Null = 0. */
    val attemptPoints: Double? = null,
)