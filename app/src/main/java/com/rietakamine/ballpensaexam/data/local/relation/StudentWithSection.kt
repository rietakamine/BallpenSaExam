package com.rietakamine.ballpensaexam.data.local.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.rietakamine.ballpensaexam.data.local.entity.ClassSectionEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentEntity

data class StudentWithSection(
    @Embedded val student: StudentEntity,
    @Relation(parentColumn = "sectionId", entityColumn = "id")
    val section: ClassSectionEntity?,
)