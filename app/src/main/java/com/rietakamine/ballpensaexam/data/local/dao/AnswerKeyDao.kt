package com.rietakamine.ballpensaexam.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.rietakamine.ballpensaexam.data.local.entity.AnswerKeyEntity

@Dao
interface AnswerKeyDao {
    @Upsert suspend fun upsertAll(rows: List<AnswerKeyEntity>)

    @Query("DELETE FROM answer_keys WHERE keySetId = :keySetId")
    suspend fun deleteForKeySet(keySetId: Long)

    @Query("SELECT * FROM answer_keys WHERE keySetId = :keySetId ORDER BY questionNumber")
    suspend fun getForKeySet(keySetId: Long): List<AnswerKeyEntity>

    @Query("SELECT * FROM answer_keys WHERE keySetId IN (SELECT id FROM key_sets WHERE examId = :examId)")
    suspend fun getForExam(examId: Long): List<AnswerKeyEntity>
}