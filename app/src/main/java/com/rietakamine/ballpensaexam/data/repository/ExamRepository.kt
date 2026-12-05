package com.rietakamine.ballpensaexam.data.repository

import androidx.room.withTransaction
import com.rietakamine.ballpensaexam.data.local.AppDatabase
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity
import com.rietakamine.ballpensaexam.data.local.entity.KeySetEntity
import com.rietakamine.ballpensaexam.data.local.entity.keyVersionChoices
import com.rietakamine.ballpensaexam.data.local.relation.ExamListItem
import kotlinx.coroutines.flow.Flow

/** Exams and their one exam-wide scoring option. Keys live in KeyRepository. */
class ExamRepository(private val db: AppDatabase) {
    private val examDao = db.examDao()
    private val keySetDao = db.keySetDao()

    fun observeExams(): Flow<List<ExamListItem>> = examDao.observeListItems()
    /** [UNSORTED_ID] lists exams that are not in any subject. */
    fun observeExamsIn(subjectId: Long): Flow<List<ExamListItem>> =
        if (subjectId == UNSORTED_ID) examDao.observeUnsortedListItems()
        else examDao.observeListItemsInSubject(subjectId)

    fun observeUnsortedCount(): Flow<Int> = examDao.observeUnsortedCount()

    suspend fun moveToSubject(examId: Long, subjectId: Long?) = examDao.updateSubject(examId, subjectId)

    fun observeExam(id: Long): Flow<ExamEntity?> = examDao.observeById(id)
    suspend fun getExam(id: Long): ExamEntity? = examDao.getById(id)
    suspend fun deleteExam(exam: ExamEntity) = examDao.delete(exam)

    /** Every exam starts with one empty key set so there is always a key to edit. */
    suspend fun createExam(exam: ExamEntity): Long = db.withTransaction {
        val id = examDao.insert(exam)
        keySetDao.insert(
            KeySetEntity(
                examId = id,
                name = "Key A",
                versionIndex = if (exam.keyVersionChoices > 0) 0 else null,
                position = 0,
            )
        )
        id
    }

    suspend fun updateFloor(examId: Long, floorAtZero: Boolean) = examDao.updateFloor(examId, floorAtZero)
}

/** Pseudo subject id for exams that have no subject. Real ids start at 1. */
const val UNSORTED_ID = 0L