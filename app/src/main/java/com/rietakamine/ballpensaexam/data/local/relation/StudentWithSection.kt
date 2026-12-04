package com.rietakamine.ballpensaexam.data.local.relation

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation
import com.rietakamine.ballpensaexam.data.local.entity.ClassSectionEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentSectionEntity

/** A student with every section they belong to (empty = no section). */
data class StudentWithSection(
    @Embedded val student: StudentEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = StudentSectionEntity::class,
            parentColumn = "studentRowId",
            entityColumn = "sectionId",
        ),
    )
    val sections: List<ClassSectionEntity>,
) {
    /** Section names, A to Z. */
    val sectionNames: List<String> get() = sections.map { it.name }.sortedBy { it.lowercase() }
}
