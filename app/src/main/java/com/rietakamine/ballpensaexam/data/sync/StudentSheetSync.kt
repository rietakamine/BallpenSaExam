package com.rietakamine.ballpensaexam.data.sync

import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import com.github.doyaaaaaken.kotlincsv.dsl.csvWriter
import com.rietakamine.ballpensaexam.data.export.StudentsCsv
import com.rietakamine.ballpensaexam.data.importer.StudentImporter
import com.rietakamine.ballpensaexam.data.repository.StudentRepository
import java.io.IOException
import kotlinx.coroutines.flow.first

/**
 * Two-way sync between the student list and one tab ("Students") of a Google Sheet.
 *
 * Compared with what both sides held after the last sync: a change made only in the sheet comes into the app,
 * a change made in the app (or in both) goes to the sheet, so the app wins a clash. Students are never removed
 * from the app by a sync. The tab is rewritten as a whole, so extra columns added by hand in it are not kept.
 * Reading and writing use the same CSV layout as the app's own CSV export/import, so headers always match.
 */
class StudentSheetSync(
    private val students: StudentRepository,
    private val api: GoogleSheetsApi,
    private val baseline: BaselineStore,
) {
    data class Report(val fromSheet: Int, val toSheet: Int, val removedFromSheet: Int, val total: Int)

    companion object {
        const val TAB = "Students"
    }

    private suspend fun appStudents(): Map<String, SheetStudent> =
        students.observeStudents().first().associate {
            it.student.studentId to SheetStudent(it.student.studentId, it.student.name, it.student.email, it.sectionNames.toSet())
        }

    /** Changes when the student list changes. Used to skip auto-syncs when nothing is new. */
    suspend fun localFingerprint(): String =
        Hashing.sha256(appStudents().map { (id, s) -> id + s.fingerprint() }.sorted().joinToString(","))

    suspend fun sync(token: String, sheetId: String): Report {
        val tabs = api.meta(token, sheetId).tabs
        // A sheet with no "Students" tab (e.g. your existing roster) is read from its first tab; the app's own tab is added.
        val readTab = if (TAB in tabs) TAB else tabs.firstOrNull()
        val sheetRows = if (readTab != null) api.readTab(token, sheetId, readTab) else emptyList()
        val sheet = parse(sheetRows)

        val app = appStudents()
        val scope = "students:$sheetId"
        val base = baseline.load(scope)

        val pull = mutableListOf<SheetStudent>()
        var toSheet = 0
        var removed = 0
        for (id in app.keys + sheet.keys) {
            when (decideSync(app[id]?.fingerprint(), sheet[id]?.fingerprint(), base[id])) {
                SyncAction.PULL -> pull += sheet.getValue(id)
                SyncAction.PUSH -> toSheet++
                SyncAction.DELETE_REMOTE -> removed++
                SyncAction.NONE -> Unit
            }
        }
        if (pull.isNotEmpty()) students.upsertFromSheet(pull)

        // Everything the app now has goes to the sheet (a student the app deleted is simply not written).
        val finalList = students.observeStudents().first()
        val output = toRows(StudentsCsv.build(finalList))
        val unchanged = readTab == TAB && normalize(sheetRows) == normalize(output)
        if (!unchanged) {
            if (TAB !in tabs) api.addTab(token, sheetId, TAB)
            api.replaceTab(token, sheetId, TAB, output)
        }

        baseline.save(scope, appStudents().mapValues { it.value.fingerprint() })
        return Report(fromSheet = pull.size, toSheet = toSheet, removedFromSheet = removed, total = finalList.size)
    }

    /** Sheet rows -> students, through the app's own importer so header names and rules match an imported file. */
    private suspend fun parse(rows: List<List<String>>): Map<String, SheetStudent> {
        if (rows.size < 2) return emptyMap() // nothing but (maybe) a header
        val bytes = csvWriter().writeAllAsString(rows).toByteArray(Charsets.UTF_8)
        val result = StudentImporter.parse(bytes)
        result.error?.let { throw IOException("Couldn't read the sheet: $it") }
        return result.students.associate { p ->
            p.studentId to SheetStudent(p.studentId, p.name, p.email, p.sectionNames.toSet())
        }
    }

    private fun toRows(csv: String): List<List<String>> {
        val text = csv.removePrefix("﻿")
        return if (text.isBlank()) emptyList() else csvReader().readAll(text)
    }

    /** Google leaves trailing empty cells and rows out, so compare without them. */
    private fun normalize(rows: List<List<String>>): List<List<String>> =
        rows.map { r -> r.map { it.trim() }.dropLastWhile { it.isEmpty() } }.dropLastWhile { it.isEmpty() }
}
