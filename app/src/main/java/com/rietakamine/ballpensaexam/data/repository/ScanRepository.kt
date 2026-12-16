package com.rietakamine.ballpensaexam.data.repository

import android.graphics.Bitmap
import com.rietakamine.ballpensaexam.data.local.ScanImageStore
import com.rietakamine.ballpensaexam.data.local.dao.ScanDao
import com.rietakamine.ballpensaexam.data.local.entity.ScanEntity
import com.rietakamine.ballpensaexam.data.local.relation.ScanWithStudent
import com.rietakamine.ballpensaexam.domain.model.ScanStatus
import com.rietakamine.ballpensaexam.domain.scoring.GradingSetup
import kotlinx.coroutines.flow.Flow

class ScanRepository(
    private val dao: ScanDao,
    private val images: ScanImageStore,
) {
    fun observeStaged(examId: Long): Flow<List<ScanWithStudent>> =
        dao.observeWithStudent(examId, ScanStatus.STAGED)

    fun observeVerified(examId: Long): Flow<List<ScanWithStudent>> =
        dao.observeWithStudent(examId, ScanStatus.VERIFIED)

    fun observeStagedCount(examId: Long): Flow<Int> = dao.observeCount(examId, ScanStatus.STAGED)
    fun observeVerifiedCount(examId: Long): Flow<Int> = dao.observeCount(examId, ScanStatus.VERIFIED)
    fun observeMeanPercentage(examId: Long): Flow<Double?> = dao.observeMeanPercentage(examId)

    fun observeScan(id: Long): Flow<ScanEntity?> = dao.observeById(id)
    suspend fun getScan(id: Long): ScanEntity? = dao.getById(id)

    /** Saves the flattened image and puts the graded sheet in the review queue. */
    suspend fun stage(
        setup: GradingSetup,
        examId: Long,
        studentId: String?,
        answers: List<Int>,
        keySetId: Long,
        image: Bitmap,
        needsAttention: Boolean,
    ): ScanEntity {
        val duplicate = studentId != null && dao.countForStudent(examId, studentId) > 0
        val scan = ScanEntity(
            examId = examId,
            keySetId = keySetId,
            studentId = studentId,
            answers = answers,
            score = 0.0,
            maxScore = 0.0,
            imagePath = images.save(image, examId),
            needsAttention = needsAttention || duplicate,
        ).graded(setup)
        return scan.copy(id = dao.insert(scan))
    }

    suspend fun correctAnswer(scan: ScanEntity, question: Int, choice: Int, setup: GradingSetup) {
        val updated = scan.answers.toMutableList().also { it[question - 1] = choice }
        dao.update(scan.copy(answers = updated).graded(setup))
    }

    suspend fun changeKeySet(scan: ScanEntity, keySetId: Long, setup: GradingSetup) =
        dao.update(scan.graded(setup, keySetId))

    suspend fun regradeAll(examId: Long, setup: GradingSetup) =
        dao.updateAll(dao.getAllForExam(examId).map { it.graded(setup) })

    suspend fun correctStudentId(scan: ScanEntity, studentId: String?) =
        dao.update(scan.copy(studentId = studentId?.ifBlank { null }))

    suspend fun markChecked(scan: ScanEntity) = dao.update(scan.copy(needsAttention = false))

    suspend fun discard(scan: ScanEntity) {
        dao.delete(scan)
        images.delete(scan.imagePath)
    }

    suspend fun discardAllStaged(examId: Long) {
        dao.stagedImagePaths(examId).forEach(images::delete)
        dao.discardAllStaged(examId)
    }

    /** Call before deleting an exam: the DB cascade removes rows, not files. */
    suspend fun deleteImagesForExam(examId: Long) {
        dao.imagePathsForExam(examId).forEach(images::delete)
    }

    suspend fun verifyAll(examId: Long) = dao.verifyAllStaged(examId)
    /** Puts a verified scan back in the review queue. Image, answers and score are untouched. */
    suspend fun reviewAgain(id: Long) = dao.markStaged(id)

    suspend fun markEmailed(id: Long) = dao.markEmailed(id, System.currentTimeMillis())
}

/** Recomputes the stored grade snapshot. An unknown or null key set falls back to the default. */
internal fun ScanEntity.graded(setup: GradingSetup, keySetId: Long? = this.keySetId): ScanEntity {
    val id = keySetId?.takeIf { k -> setup.keySets.any { it.id == k } } ?: setup.defaultKeySetId
    val overall = setup.report(answers, id).overall
    return copy(
        keySetId = id,
        score = overall.points,
        maxScore = overall.maxPoints,
        correct = overall.tally.correct,
        wrong = overall.tally.wrong,
        invalid = overall.tally.invalid,
        unattempted = overall.tally.unattempted,
    )
}