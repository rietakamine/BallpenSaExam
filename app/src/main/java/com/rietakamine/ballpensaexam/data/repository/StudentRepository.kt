package com.rietakamine.ballpensaexam.data.repository

import android.content.ContentResolver
import android.net.Uri
import android.util.Patterns
import com.rietakamine.ballpensaexam.data.importer.StudentImportResult
import com.rietakamine.ballpensaexam.data.importer.StudentImporter
import com.rietakamine.ballpensaexam.data.local.dao.ClassSectionDao
import com.rietakamine.ballpensaexam.data.local.dao.StudentDao
import com.rietakamine.ballpensaexam.data.local.entity.ClassSectionEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentSectionEntity
import com.rietakamine.ballpensaexam.data.export.StudentsCsv
import com.rietakamine.ballpensaexam.data.export.StudentsXlsx
import com.rietakamine.ballpensaexam.data.local.relation.SectionWithCount
import com.rietakamine.ballpensaexam.data.local.relation.StudentWithSection
import com.rietakamine.ballpensaexam.data.sync.SheetStudent
import com.rietakamine.ballpensaexam.data.sync.SheetsLink
import com.rietakamine.ballpensaexam.data.xlsx.XlsxReader
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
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

    /** Student row id -> ids of every section they are in. Students with none are absent. */
    suspend fun sectionLinks(): Map<Long, Set<Long>> =
        students.getAllLinks().groupBy({ it.studentRowId }, { it.sectionId }).mapValues { it.value.toSet() }

    /** Student row id -> section names, A to Z. */
    suspend fun sectionsByStudent(): Map<Long, List<String>> {
        val names = sectionNames()
        return sectionLinks().mapValues { (_, ids) -> ids.mapNotNull { names[it] }.sortedBy { it.lowercase() } }
    }

    /** Removes students only. Sections stay. */
    suspend fun clear() = students.deleteAll()

    // ---- students ----

    suspend fun addStudent(studentId: String, name: String, email: String, sectionIds: Set<Long>): String? {
        val id = studentId.trim()
        validateStudent(id, name.trim(), email.trim())?.let { return it }
        students.findByStudentId(id)?.let { return "ID $id is already used by ${it.name}." }
        val rowId = students.insert(StudentEntity(studentId = id, name = name.trim(), email = email.trim()))
        setSections(rowId, sectionIds)
        return null
    }

    /** Replaces the student's sections with [sectionIds]. */
    private suspend fun setSections(studentRowId: Long, sectionIds: Set<Long>) {
        students.clearLinks(studentRowId)
        if (sectionIds.isNotEmpty()) students.insertLinks(sectionIds.map { StudentSectionEntity(studentRowId, it) })
    }

    /** The ID can't change: scans are matched to students by it. */
    suspend fun updateStudent(old: StudentEntity, name: String, email: String, sectionIds: Set<Long>): String? {
        validateStudent(old.studentId, name.trim(), email.trim())?.let { return it }
        students.update(old.copy(name = name.trim(), email = email.trim()))
        setSections(old.id, sectionIds)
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

    /** Its students are kept; they just leave this section ("No section" if it was their only one). */
    suspend fun deleteSection(section: ClassSectionEntity) = sections.delete(section)

    // ---- import / export ----

    /** Writes [rows] to [uri] as CSV, in the same format the importer reads. Returns how many were written. */
    suspend fun exportCsv(uri: Uri, rows: List<StudentWithSection>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val out = resolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file.")
            out.use { it.write(StudentsCsv.build(rows).toByteArray(Charsets.UTF_8)) }
            rows.size
        }
    }

    /** Writes [rows] to [uri] as an Excel workbook with one tab per section. Returns how many students were written. */
    suspend fun exportXlsx(uri: Uri, rows: List<StudentWithSection>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = StudentsXlsx.build(rows)
            val out = resolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file.")
            out.use { it.write(bytes) }
            rows.size
        }
    }

    /**
     * Adds or updates students by ID from an Excel workbook (every tab) or a CSV file. Sections are created as
     * needed: a Section column may list several separated by ";", and when there are several tabs, a tab with no
     * Section column counts as a section named after the tab (a lone tab or a default name like "Sheet1" doesn't). A student with sections in the file gets exactly those; with none, they keep
     * the sections they already have.
     */
    suspend fun importFile(uri: Uri): StudentImportResult = withContext(Dispatchers.IO) {
        val bytes = try {
            resolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (e: IOException) {
            null
        } ?: return@withContext StudentImportResult(emptyList(), 0, "Couldn't open the file.")
        applyImport(StudentImporter.parse(bytes))
    }

    /**
     * Downloads the Google Sheet at [link] as an .xlsx (all tabs) and applies it exactly like [importFile]:
     * students are added or updated by ID, and nobody is removed. The sheet must be shared as "Anyone with the link".
     */
    suspend fun syncFromSheet(link: String): StudentImportResult = withContext(Dispatchers.IO) {
        val url = SheetsLink.toXlsxUrl(link)
            ?: return@withContext StudentImportResult(emptyList(), 0, "That doesn't look like a Google Sheets link.")
        val bytes = try {
            download(url)
        } catch (e: UnknownHostException) {
            return@withContext StudentImportResult(emptyList(), 0, "No internet connection.")
        } catch (e: IOException) {
            return@withContext StudentImportResult(emptyList(), 0, e.message ?: "Couldn't reach Google Sheets.")
        }
        applyImport(StudentImporter.parse(bytes))
    }

    private fun download(url: String): ByteArray {
        val notShared = "Can't read the sheet. In Google Sheets, tap Share and set General access to \"Anyone with the link\" (Viewer)."
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.instanceFollowRedirects = true
            val code = conn.responseCode
            if (code == 404) throw IOException("Sheet not found. Check the link.")
            if (code in 400..499) throw IOException(notShared)
            if (code !in 200..299) throw IOException("Google returned an error (HTTP $code). Try again later.")
            // A private sheet redirects to a sign-in page instead of failing.
            if (conn.contentType?.startsWith("text/html", ignoreCase = true) == true) throw IOException(notShared)
            val bytes = conn.inputStream.use { it.readBytes() }
            if (!XlsxReader.looksLikeXlsx(bytes)) throw IOException(notShared)
            return bytes
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Applies students that came from a Google Sheet through the account sync: added or updated by ID, and each one
     * gets exactly the sections listed in the sheet (none = no section). Nobody is removed.
     */
    suspend fun upsertFromSheet(rows: List<SheetStudent>) {
        val existing = students.getAll().associateBy { it.studentId }
        val sectionIds = sections.getAll().associate { it.name.lowercase() to it.id }.toMutableMap()
        for (p in rows) {
            val old = existing[p.studentId]
            val rowId = if (old != null) {
                students.update(old.copy(name = p.name, email = p.email))
                old.id
            } else {
                students.insert(StudentEntity(studentId = p.studentId, name = p.name, email = p.email))
            }
            val ids = p.sections.map { it.trim() }.filter { it.isNotEmpty() }.map { name ->
                sectionIds.getOrPut(name.lowercase()) { sections.insert(ClassSectionEntity(name = name)) }
            }.toSet()
            setSections(rowId, ids)
        }
    }

    private suspend fun applyImport(result: StudentImportResult): StudentImportResult {
        if (result.error != null) return result

        val existing = students.getAll().associateBy { it.studentId }
        val sectionIds = sections.getAll().associate { it.name.lowercase() to it.id }.toMutableMap()

        // Updated in place (not REPLACE) so existing students keep their row id and section links.
        for (p in result.students) {
            val old = existing[p.studentId]
            val rowId = if (old != null) {
                students.update(old.copy(name = p.name, email = p.email))
                old.id
            } else {
                students.insert(StudentEntity(studentId = p.studentId, name = p.name, email = p.email))
            }
            if (p.sectionNames.isNotEmpty()) {
                val ids = p.sectionNames.map { name ->
                    sectionIds.getOrPut(name.lowercase()) { sections.insert(ClassSectionEntity(name = name)) }
                }.toSet()
                setSections(rowId, ids)
            }
        }
        return result
    }
}