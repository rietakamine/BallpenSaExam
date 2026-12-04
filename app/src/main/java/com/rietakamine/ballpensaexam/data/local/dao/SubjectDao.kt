package com.rietakamine.ballpensaexam.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.rietakamine.ballpensaexam.data.local.entity.SubjectEntity
import com.rietakamine.ballpensaexam.data.local.relation.SubjectWithStats
import kotlinx.coroutines.flow.Flow

@Dao
interface SubjectDao {
    @Insert suspend fun insert(subject: SubjectEntity): Long
    @Update suspend fun update(subject: SubjectEntity)
    @Delete suspend fun delete(subject: SubjectEntity)

    @Query("SELECT * FROM subjects WHERE id = :id")
    suspend fun getById(id: Long): SubjectEntity?

    @Query("SELECT * FROM subjects WHERE id = :id")
    fun observeById(id: Long): Flow<SubjectEntity?>

    @Query("SELECT * FROM subjects WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): SubjectEntity?

    @Query("SELECT * FROM subjects ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<SubjectEntity>>

    @Query(
        """
        SELECT s.*,
          (SELECT COUNT(*) FROM exams e WHERE e.subjectId = s.id) AS examCount,
          (SELECT COUNT(*) FROM scans sc JOIN exams e ON sc.examId = e.id
             WHERE e.subjectId = s.id AND sc.status = 'STAGED') AS stagedCount
        FROM subjects s
        """
    )
    fun observeWithStats(): Flow<List<SubjectWithStats>>
}
