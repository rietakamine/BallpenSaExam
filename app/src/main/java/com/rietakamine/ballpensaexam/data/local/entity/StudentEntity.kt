package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "students",
    foreignKeys = [
        // Deleting a section keeps its students; they just become unassigned.
        ForeignKey(ClassSectionEntity::class, parentColumns = ["id"], childColumns = ["sectionId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index(value = ["studentId"], unique = true), Index("sectionId")],
)
data class StudentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** String on purpose: keeps leading zeros ("00123"). Matches the bubbled ID. */
    val studentId: String,
    val name: String,
    val email: String,
    val sectionId: Long? = null,
)