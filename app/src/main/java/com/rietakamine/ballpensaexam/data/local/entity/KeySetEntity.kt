package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** One answer key ("Set A", "Version 2"...). Every exam has at least one. */
@Entity(
    tableName = "key_sets",
    foreignKeys = [
        ForeignKey(ExamEntity::class, parentColumns = ["id"], childColumns = ["examId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("examId")],
)
data class KeySetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examId: Long,
    val name: String,
    /** The sheet's "Key Version" bubble this key answers to (0 = A). Null = pick manually. */
    val versionIndex: Int? = null,
    val position: Int = 0,
)