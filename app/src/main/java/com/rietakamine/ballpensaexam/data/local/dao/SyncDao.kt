package com.rietakamine.ballpensaexam.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.rietakamine.ballpensaexam.data.local.entity.AnswerKeyEntity
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity
import com.rietakamine.ballpensaexam.data.local.entity.KeySetEntity
import com.rietakamine.ballpensaexam.data.local.entity.SubjectEntity
import kotlinx.coroutines.flow.Flow

/** Whole-table reads and sync ids, only for cloud sync. */
@Dao
interface SyncDao {
    @Query("SELECT * FROM subjects") suspend fun allSubjects(): List<SubjectEntity>
    @Query("SELECT * FROM exams") suspend fun allExams(): List<ExamEntity>
    @Query("SELECT * FROM key_sets ORDER BY examId, position, id") suspend fun allKeySets(): List<KeySetEntity>
    @Query("SELECT * FROM answer_keys") suspend fun allAnswerKeys(): List<AnswerKeyEntity>

    @Query("UPDATE subjects SET syncId = :syncId WHERE id = :id") suspend fun setSubjectSyncId(id: Long, syncId: String)
    @Query("UPDATE exams SET syncId = :syncId WHERE id = :id") suspend fun setExamSyncId(id: Long, syncId: String)

    /**
     * Emits again after any write to a table that cloud sync cares about (the value itself means nothing).
     * Scans are not in the list, so scanning sheets never triggers a sync.
     */
    @Query(
        """
        SELECT (SELECT COUNT(*) FROM subjects) + (SELECT COUNT(*) FROM exams) + (SELECT COUNT(*) FROM key_sets) +
               (SELECT COUNT(*) FROM answer_keys) + (SELECT COUNT(*) FROM students) +
               (SELECT COUNT(*) FROM student_sections) + (SELECT COUNT(*) FROM class_sections)
        """
    )
    fun observeChangeTick(): Flow<Int>
}
