package com.rietakamine.ballpensaexam.data.repository

import android.content.ContentResolver
import android.net.Uri
import android.util.Patterns
import com.rietakamine.ballpensaexam.data.csv.CsvImportResult
import com.rietakamine.ballpensaexam.data.csv.StudentCsvImporter
import com.rietakamine.ballpensaexam.data.local.dao.ClassSectionDao
import com.rietakamine.ballpensaexam.data.local.dao.StudentDao
import com.rietakamine.ballpensaexam.data.local.entity.ClassSectionEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentEntity
import com.rietakamine.ballpensaexam.data.local.relation.SectionWithCount
import com.rietakamine.ballpensaexam.data.local.relation.StudentWithSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Students and their class sections. Functions that return String? return an error message. */
class StudentRepository(
    private val students: StudentDao,
    private val sections: ClassSectionDao,
    private val resolver: ContentResolver,
) {
    fun observeStudents(): Flow<List<StudentWithSection>> = students.observeWithSection()
    fun observeSections(): Flow<List<SectionWithCount>> = sections.observeWithCount()
    suspend fun findByStudentId(id: String): StudentEntity? = students.findByStudentId(id)
    suspend fun sectionNames(): Map<Long, String> = sections.getAll().associate { it.id to it.name }

    /** Removes students only. Sections stay. */
    suspend fun clear() = students.deleteAll()

    // ---- students ----

    suspend fun addStudent(studentId: String, name: String, email: String, sectionId: Long?): String? {
        val id = studentId.trim()
        validateStudent(id, name.trim(), email.trim())?.let { return it }
        students.findByStudentId(id)?.let { return "ID $id is already used by ${it.name}." }
        students.insert(StudentEntity(studentId = id, name = name.trim(), email = email.trim(), sectionId = sectionId))
        return null
    }

    /** The ID can't change: scans are matched to students by it. */
    suspend fun updateStudent(old: StudentEntity, name: String, email: String, sectionId: Long?): String? {
        validateStudent(old.studentId, name.trim(), email.trim())?.let { return it }
        students.update(old.copy(name = name.trim(), email = email.trim(), sectionId = sectionId))
        return null
    }

    suspend fun deleteStudent(student: StudentEntity) = students.delete(student)

    private fun validateStudent(id: String, name: String, email: String): String? = when {
        id.isEmpty() -> "Enter the student ID."
        !id.all { it.isLetterOrDigit() } -> "The ID can only have letters and digits."
        name.isEmpty() -> "Enter the student's name."
        email.isNotEmpty() && !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> "That email address doesn't look right."
        else -> null
    }

    // ---- sections ----

    private fun validateSectionName(name: String): String? = when {
        name.isEmpty() -> "Enter a section name."
        name.length > 40 -> "Keep the section name under 40 characters."
        else -> null
    }

    suspend fun addSection(name: String): String? {
        val n = name.trim()
        validateSectionName(n)?.let { return it }
        if (sections.findByName(n) != null) return "\"$n\" already exists."
        sections.insert(ClassSectionEntity(name = n))
        return null
    }

    suspend fun findOrCreateSection(name: String): Result<Long> {
        val n = name.trim()
        validateSectionName(n)?.let { return Result.failure(IllegalArgumentException(it)) }
        return Result.success(sections.findByName(n)?.id ?: sections.insert(ClassSectionEntity(name = n)))
    }

    suspend fun renameSection(section: ClassSectionEntity, name: String): String? {
        val n = name.trim()
        validateSectionName(n)?.let { return it }
        val clash = sections.findByName(n)
        if (clash != null && clash.id != section.id) return "\"$n\" already exists."
        sections.update(section.copy(name = n))
        return null
    }

    /** Its students are kept and become unassigned. */
    suspend fun deleteSection(section: ClassSectionEntity) = sections.delete(section)

    // ---- CSV ----

    /**
     * Adds or updates students by ID. A Section column creates sections as needed; without one
     * (or with a blank cell) a student keeps the section they already have.
     */
    suspend fun importCsv(uri: Uri): CsvImportResult = withContext(Dispatchers.IO) {
        val stream = resolver.openInputStream(uri)
            ?: return@withContext CsvImportResult(emptyList(), 0, "Couldn't open the file.")
        val result = stream.use { StudentCsvImporter.parse(it) }
        if (result.error != null) return@withContext result

        val existing = students.getAll().associateBy { it.studentId }
        val sectionIds = sections.getAll().associate { it.name.lowercase() to it.id }.toMutableMap()

        val merged = result.students.map { p ->
            val sectionId = p.sectionName?.let { name ->
                sectionIds.getOrPut(name.lowercase()) { sections.insert(ClassSectionEntity(name = name)) }
            }
            val old = existing[p.studentId]
            StudentEntity(
                id = old?.id ?: 0,
                studentId = p.studentId,
                name = p.name,
                email = p.email,
                sectionId = sectionId ?: old?.sectionId,
            )
        }
        students.upsertAll(merged)
        result
    }
}