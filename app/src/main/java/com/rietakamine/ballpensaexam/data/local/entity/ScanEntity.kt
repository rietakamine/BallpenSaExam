package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.rietakamine.ballpensaexam.domain.model.ScanStatus

@Entity(
    tableName = "scans",
    foreignKeys = [
        ForeignKey(ExamEntity::class, parentColumns = ["id"], childColumns = ["examId"], onDelete = ForeignKey.CASCADE),
        // If a key set is deleted its scans stay, and fall back to the default key on re-grade.
        ForeignKey(KeySetEntity::class, parentColumns = ["id"], childColumns = ["keySetId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("examId"), Index("examId", "studentId"), Index("keySetId")],
)
data class ScanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examId: Long,
    val keySetId: Long? = null,
    /** ID as read from the bubbles. '?' marks an unreadable digit. Null = no ID bubbled. */
    val studentId: String?,
    /** Current answers after any manual fixes. See AnswerMark for negative values. */
    val answers: List<Int>,
    // --- grade snapshot, recomputed whenever answers, key, sections or points change ---
    val score: Double,
    val maxScore: Double,
    val correct: Int = 0,
    val wrong: Int = 0,
    /** Questions with multiple marks. */
    val invalid: Int = 0,
    val unattempted: Int = 0,
    val status: ScanStatus = ScanStatus.STAGED,
    val imagePath: String,
    val needsAttention: Boolean = false,
    val emailedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

val ScanEntity.incorrect: Int get() = wrong + invalid
val ScanEntity.attempted: Int get() = correct + incorrect
val ScanEntity.totalQuestions: Int get() = correct + incorrect + unattempted