package com.rietakamine.ballpensaexam.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.rietakamine.ballpensaexam.data.local.entity.KeySetEntity
import com.rietakamine.ballpensaexam.data.local.relation.KeySetWithCount
import kotlinx.coroutines.flow.Flow

@Dao
interface KeySetDao {
    @Insert suspend fun insert(set: KeySetEntity): Long
    @Update suspend fun update(set: KeySetEntity)
    @Delete suspend fun delete(set: KeySetEntity)

    @Query("SELECT * FROM key_sets WHERE examId = :examId ORDER BY position, id")
    suspend fun getForExam(examId: Long): List<KeySetEntity>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM key_sets WHERE examId = :examId")
    suspend fun nextPosition(examId: Long): Int

    @Query(
        """
        SELECT k.*,
          (SELECT COUNT(*) FROM answer_keys a WHERE a.keySetId = k.id AND a.correctMask != 0) AS answeredCount
        FROM key_sets k
        WHERE k.examId = :examId
        ORDER BY k.position, k.id
        """
    )
    fun observeWithCount(examId: Long): Flow<List<KeySetWithCount>>
}