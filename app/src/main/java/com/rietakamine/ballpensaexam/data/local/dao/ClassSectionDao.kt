package com.rietakamine.ballpensaexam.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.rietakamine.ballpensaexam.data.local.entity.ClassSectionEntity
import com.rietakamine.ballpensaexam.data.local.relation.SectionWithCount
import kotlinx.coroutines.flow.Flow

@Dao
interface ClassSectionDao {
    @Insert suspend fun insert(section: ClassSectionEntity): Long
    @Update suspend fun update(section: ClassSectionEntity)
    @Delete suspend fun delete(section: ClassSectionEntity)

    @Query("SELECT * FROM class_sections WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): ClassSectionEntity?

    @Query("SELECT * FROM class_sections ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<ClassSectionEntity>

    @Query(
        """
        SELECT s.*, (SELECT COUNT(*) FROM student_sections t WHERE t.sectionId = s.id) AS studentCount
        FROM class_sections s
        ORDER BY s.name COLLATE NOCASE
        """
    )
    fun observeWithCount(): Flow<List<SectionWithCount>>
}