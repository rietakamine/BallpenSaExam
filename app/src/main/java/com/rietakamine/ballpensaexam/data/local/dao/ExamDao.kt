package com.rietakamine.ballpensaexam.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity
import com.rietakamine.ballpensaexam.data.local.relation.ExamListItem
import kotlinx.coroutines.flow.Flow

@Dao
interface ExamDao {
    @Insert suspend fun insert(exam: ExamEntity): Long
    @Update suspend fun update(exam: ExamEntity)
    @Delete suspend fun delete(exam: ExamEntity)

    @Query("SELECT * FROM exams WHERE id = :id")
    suspend fun getById(id: Long): ExamEntity?

    @Query("SELECT * FROM exams WHERE id = :id")
    fun observeById(id: Long): Flow<ExamEntity?>

    @Query(
        """
        SELECT e.*,
          (SELECT COUNT(*) FROM scans s WHERE s.examId = e.id AND s.status = 'STAGED')   AS stagedCount,
          (SELECT COUNT(*) FROM scans s WHERE s.examId = e.id AND s.status = 'VERIFIED') AS verifiedCount
        FROM exams e
        ORDER BY e.createdAt DESC
        """
    )
    fun observeListItems(): Flow<List<ExamListItem>>

    @Query(
        """
        SELECT e.*,
          (SELECT COUNT(*) FROM scans s WHERE s.examId = e.id AND s.status = 'STAGED')   AS stagedCount,
          (SELECT COUNT(*) FROM scans s WHERE s.examId = e.id AND s.status = 'VERIFIED') AS verifiedCount
        FROM exams e
        WHERE e.subjectId = :subjectId
        ORDER BY e.createdAt DESC
        """
    )
    fun observeListItemsInSubject(subjectId: Long): Flow<List<ExamListItem>>

    /** Exams made before subjects existed, or whose subject was deleted. */
    @Query(
        """
        SELECT e.*,
          (SELECT COUNT(*) FROM scans s WHERE s.examId = e.id AND s.status = 'STAGED')   AS stagedCount,
          (SELECT COUNT(*) FROM scans s WHERE s.examId = e.id AND s.status = 'VERIFIED') AS verifiedCount
        FROM exams e
        WHERE e.subjectId IS NULL
        ORDER BY e.createdAt DESC
        """
    )
    fun observeUnsortedListItems(): Flow<List<ExamListItem>>

    @Query("SELECT COUNT(*) FROM exams WHERE subjectId IS NULL")
    fun observeUnsortedCount(): Flow<Int>

    @Query("UPDATE exams SET subjectId = :subjectId WHERE id = :id")
    suspend fun updateSubject(id: Long, subjectId: Long?)

    @Query("UPDATE exams SET floorAtZero = :floorAtZero WHERE id = :id")
    suspend fun updateFloor(id: Long, floorAtZero: Boolean)
}