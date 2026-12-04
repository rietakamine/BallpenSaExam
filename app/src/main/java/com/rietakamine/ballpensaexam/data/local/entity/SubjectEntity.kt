package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A subject ("Mathematics", "Science 10"): a named group that exams are created inside. */
@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)
