package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Which sections a student belongs to lives in [StudentSectionEntity]; a student can have several. */
@Entity(
    tableName = "students",
    indices = [Index(value = ["studentId"], unique = true)],
)
data class StudentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** String on purpose: keeps leading zeros ("00123"). Matches the bubbled ID. */
    val studentId: String,
    val name: String,
    val email: String,
)
