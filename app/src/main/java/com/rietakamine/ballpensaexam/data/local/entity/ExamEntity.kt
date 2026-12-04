package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.rietakamine.ballpensaexam.domain.model.ScoringRules
import com.rietakamine.ballpensaexam.domain.model.TemplateType

@Entity(
    tableName = "exams",
    foreignKeys = [
        // Deleting a subject keeps its exams; they fall back to "Unsorted".
        ForeignKey(SubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("subjectId")],
)
data class ExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val template: TemplateType,
    val questionCount: Int,
    // Legacy columns: unused since points moved into the answer key.
    // They must stay so the entity matches the existing table.
    val correctPoints: Double = 1.0,
    val incorrectPoints: Double = 0.0,
    val unattemptedPoints: Double = 0.0,
    val floorAtZero: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** Null = not in any subject yet (exams made before subjects existed). */
    val subjectId: Long? = null,
)

fun ExamEntity.scoringRules() = ScoringRules(floorAtZero)