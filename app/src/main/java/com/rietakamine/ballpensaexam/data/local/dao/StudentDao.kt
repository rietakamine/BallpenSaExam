package com.rietakamine.ballpensaexam.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.rietakamine.ballpensaexam.data.local.entity.StudentEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentSectionEntity
import com.rietakamine.ballpensaexam.data.local.relation.StudentWithSection
import kotlinx.coroutines.flow.Flow

@Dao
interface StudentDao {
    /** Same studentId (or same row id) is replaced. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(students: List<StudentEntity>)

    @Insert suspend fun insert(student: StudentEntity): Long
    @Update suspend fun update(student: StudentEntity)
    @Delete suspend fun delete(student: StudentEntity)

    @Query("SELECT * FROM students ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<StudentEntity>

    @Transaction
    @Query("SELECT * FROM students ORDER BY name COLLATE NOCASE")
    fun observeWithSection(): Flow<List<StudentWithSection>>

    @Query("SELECT * FROM students WHERE studentId = :studentId LIMIT 1")
    suspend fun findByStudentId(studentId: String): StudentEntity?

    @Query("DELETE FROM students")
    suspend fun deleteAll()

    // ---- section links ----

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLinks(links: List<StudentSectionEntity>)

    @Query("DELETE FROM student_sections WHERE studentRowId = :studentRowId")
    suspend fun clearLinks(studentRowId: Long)

    @Query("SELECT * FROM student_sections")
    suspend fun getAllLinks(): List<StudentSectionEntity>
}