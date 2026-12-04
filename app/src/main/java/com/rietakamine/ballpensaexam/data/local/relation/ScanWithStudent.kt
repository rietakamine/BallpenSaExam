package com.rietakamine.ballpensaexam.data.local.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.rietakamine.ballpensaexam.data.local.entity.ScanEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentEntity

data class ScanWithStudent(
    @Embedded val scan: ScanEntity,
    /** Null when the ID isn't in the roster. */
    @Relation(parentColumn = "studentId", entityColumn = "studentId")
    val student: StudentEntity?,
) {
    /** Unknown ID or detector flagged it: the person should look before verifying. */
    val needsReview: Boolean
        get() = scan.needsAttention || student == null
}