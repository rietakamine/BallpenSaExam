package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.rietakamine.ballpensaexam.domain.model.ScoringRules
import com.rietakamine.ballpensaexam.domain.model.TemplateType

@Entity(tableName = "exams")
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
)

fun ExamEntity.scoringRules() = ScoringRules(floorAtZero)