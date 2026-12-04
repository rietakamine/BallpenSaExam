package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** Links a student (by row id) to a class section. Deleting either side removes the link only. */
@Entity(
    tableName = "student_sections",
    primaryKeys = ["studentRowId", "sectionId"],
    foreignKeys = [
        ForeignKey(StudentEntity::class, parentColumns = ["id"], childColumns = ["studentRowId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ClassSectionEntity::class, parentColumns = ["id"], childColumns = ["sectionId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("sectionId")],
)
data class StudentSectionEntity(
    val studentRowId: Long,
    val sectionId: Long,
)
