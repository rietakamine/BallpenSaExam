package com.rietakamine.ballpensaexam.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.rietakamine.ballpensaexam.data.local.entity.ScanEntity
import com.rietakamine.ballpensaexam.data.local.relation.ScanWithStudent
import com.rietakamine.ballpensaexam.domain.model.ScanStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanDao {
    @Insert suspend fun insert(scan: ScanEntity): Long
    @Update suspend fun update(scan: ScanEntity)
    @Delete suspend fun delete(scan: ScanEntity)

    @Query("SELECT * FROM scans WHERE id = :id")
    suspend fun getById(id: Long): ScanEntity?

    @Transaction
    @Query("SELECT * FROM scans WHERE examId = :examId AND status = :status ORDER BY createdAt DESC")
    fun observeWithStudent(examId: Long, status: ScanStatus): Flow<List<ScanWithStudent>>

    /** Just the count. Cheaper than loading every scan (answers, students) only to call .size. */
    @Query("SELECT COUNT(*) FROM scans WHERE examId = :examId AND status = :status")
    fun observeCount(examId: Long, status: ScanStatus): Flow<Int>

    /** Mean Percentage Score of the verified scans, same maths as ScoreStatistics.meanPercentage. Null with none. */
    @Query(
        """
        SELECT AVG(CASE WHEN maxScore > 0 THEN score * 100.0 / maxScore ELSE 0.0 END)
        FROM scans WHERE examId = :examId AND status = 'VERIFIED'
        """
    )
    fun observeMeanPercentage(examId: Long): Flow<Double?>

    @Query("SELECT COUNT(*) FROM scans WHERE examId = :examId AND studentId = :studentId")
    suspend fun countForStudent(examId: Long, studentId: String): Int

    @Query("UPDATE scans SET status = 'VERIFIED' WHERE examId = :examId AND status = 'STAGED'")
    suspend fun verifyAllStaged(examId: Long)

    @Query("UPDATE scans SET status = 'STAGED' WHERE id = :id")
    suspend fun markStaged(id: Long)

    @Query("DELETE FROM scans WHERE examId = :examId AND status = 'STAGED'")
    suspend fun discardAllStaged(examId: Long)

    @Query("UPDATE scans SET emailedAt = :time WHERE id = :id")
    suspend fun markEmailed(id: Long, time: Long)

    @Query("SELECT * FROM scans WHERE id = :id")
    fun observeById(id: Long): Flow<ScanEntity?>

    @Query("SELECT imagePath FROM scans WHERE examId = :examId")
    suspend fun imagePathsForExam(examId: Long): List<String>

    @Query("SELECT imagePath FROM scans WHERE examId = :examId AND status = 'STAGED'")
    suspend fun stagedImagePaths(examId: Long): List<String>

    @Query("SELECT * FROM scans WHERE examId = :examId")
    suspend fun getAllForExam(examId: Long): List<ScanEntity>

    @Update
    suspend fun updateAll(scans: List<ScanEntity>)
}