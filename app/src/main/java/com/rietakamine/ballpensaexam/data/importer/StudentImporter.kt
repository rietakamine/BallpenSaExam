package com.rietakamine.ballpensaexam.data.importer

import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import com.rietakamine.ballpensaexam.data.xlsx.SheetTable
import com.rietakamine.ballpensaexam.data.xlsx.XlsxReader

data class ParsedStudent(
    val studentId: String,
    val name: String,
    val email: String,
    /** Empty when there is no section information for this student. */
    val sectionNames: List<String>,
)

/** What happened to one tab (or the single table of a CSV file). [problem] is set when the tab was skipped. */
data class TabReport(val name: String, val students: Int, val skippedRows: Int, val problem: String?)

data class StudentImportResult(
    val students: List<ParsedStudent>,
    val skippedRows: Int,
    /** Set when nothing is usable, e.g. no tab has the required columns. */
    val error: String? = null,
    val tabs: List<TabReport> = emptyList(),
)

/**
 * Reads students from an Excel workbook (.xlsx), a Google Sheet exported as .xlsx, or a CSV file.
 *
 * Headers (case-insensitive): StudentID / RollID / ID, Name, Email, and optionally Section.
 * A student in several sections lists them in one cell separated by ";" or "|" (e.g. "Newton; Einstein").
 *
 * Workbooks can have several tabs; every visible tab that has the required headers is read:
 * - A tab with a Section column uses it.
 * - When the workbook has several usable tabs, a tab without a Section column counts as a section named after the
 *   tab, so "Newton" and "Einstein" tabs just work. A single tab, or a default name like "Sheet1", gives no section.
 * - A student on several tabs gets all of those sections.
 * - Tabs without the required headers (notes, instructions) are skipped and reported.
 */
object StudentImporter {
    private val idHeaders = setOf("studentid", "rollid", "rollno", "id")
    private val sectionHeaders = setOf("section", "class", "classsection", "group")

    /** Picks the format from the content, not the file name. */
    fun parse(bytes: ByteArray): StudentImportResult = when {
        XlsxReader.looksLikeXlsx(bytes) -> {
            val tabs = try {
                XlsxReader.read(bytes.inputStream())
            } catch (e: Exception) {
                return failed("Couldn't read the Excel file. Is it a valid .xlsx workbook?")
            }
            fromTabs(tabs)
        }
        // The old binary Excel format: D0 CF 11 E0.
        bytes.size > 4 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() ->
            failed("Old .xls files aren't supported. In Excel use Save As and pick Excel Workbook (.xlsx).")
        else -> fromCsv(bytes)
    }

    private fun failed(message: String) = StudentImportResult(emptyList(), 0, message)

    private fun fromCsv(bytes: ByteArray): StudentImportResult {
        val rows = try {
            csvReader().readAll(bytes.inputStream())
        } catch (e: Exception) {
            return failed("Couldn't read the file as a table.")
        }
        val t = parseTable(rows, defaultSection = null)
        if (t.problem != null) return failed(t.problem)
        return StudentImportResult(t.students, t.skippedRows, tabs = listOf(TabReport("CSV", t.students.size, t.skippedRows, null)))
    }

    fun fromTabs(tabs: List<SheetTable>): StudentImportResult {
        if (tabs.isEmpty()) return failed("The workbook has no visible tabs.")
        val reports = ArrayList<TabReport>()
        val merged = LinkedHashMap<String, ParsedStudent>()
        var skipped = 0
        // Tab names only mean something when the workbook splits students across several tabs. A lone tab
        // ("Sheet1" in an old roster sheet) must not replace the sections students already have.
        val usableTabs = tabs.count { parseTable(it.rows, defaultSection = null).problem == null }
        for (tab in tabs) {
            val tabSection = tab.name.trim().takeIf { usableTabs > 1 && !isGenericTabName(it) }
            val t = parseTable(tab.rows, defaultSection = tabSection)
            reports += TabReport(tab.name, t.students.size, t.skippedRows, t.problem)
            if (t.problem != null) continue
            skipped += t.skippedRows
            for (s in t.students) {
                val old = merged[s.studentId]
                merged[s.studentId] = if (old == null) s else ParsedStudent(
                    studentId = s.studentId,
                    name = old.name,
                    email = old.email.ifBlank { s.email },
                    sectionNames = (old.sectionNames + s.sectionNames).distinctBy { it.lowercase() },
                )
            }
        }
        if (reports.all { it.problem != null }) {
            val why = if (reports.size == 1) reports.first().problem!!
            else "None of the ${reports.size} tabs has the columns StudentID, Name and Email."
            return StudentImportResult(emptyList(), 0, why, reports)
        }
        return StudentImportResult(merged.values.toList(), skipped, tabs = reports)
    }

    /** Default names from Excel / Google Sheets and from our own export; never real section names. */
    private val genericTabName = Regex("""(?i)(sheet|table|page|tab)\s*\d*|students?|roster|data|no section""")

    private fun isGenericTabName(name: String) = name.isEmpty() || genericTabName.matches(name)

    private class Table(val students: List<ParsedStudent>, val skippedRows: Int, val problem: String? = null)

    private fun problem(text: String) = Table(emptyList(), 0, text)

    /** [defaultSection] is used for every student when the table has no Section column. */
    private fun parseTable(rows: List<List<String>>, defaultSection: String?): Table {
        val headerAt = rows.indexOfFirst { r -> r.any { it.isNotBlank() } }
        if (headerAt < 0) return problem("The tab is empty.")
        val headers = rows[headerAt].map { it.replace("﻿", "").replace(Regex("[\\s_]"), "").lowercase() }
        val idCol = headers.indexOfFirst { it in idHeaders }
        if (idCol < 0) return problem("Missing a StudentID / RollID column.")
        val nameCol = headers.indexOf("name")
        if (nameCol < 0) return problem("Missing a Name column.")
        val emailCol = headers.indexOf("email")
        if (emailCol < 0) return problem("Missing an Email column.")
        val sectionCol = headers.indexOfFirst { it in sectionHeaders }
        val body = rows.drop(headerAt + 1).filter { r -> r.any { it.isNotBlank() } }
        if (body.isEmpty()) return problem("The tab has no data rows.")

        fun List<String>.cell(i: Int) = getOrNull(i)?.trim().orEmpty()

        var skipped = 0
        val students = body.mapNotNull { row ->
            val id = row.cell(idCol)
            val name = row.cell(nameCol)
            if (id.isEmpty() || name.isEmpty()) {
                skipped++
                null
            } else {
                val sections = if (sectionCol >= 0) row.cell(sectionCol).split(';', '|') else listOfNotNull(defaultSection)
                ParsedStudent(
                    studentId = id,
                    name = name,
                    email = row.cell(emailCol),
                    sectionNames = sections.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() },
                )
            }
        }
        return Table(students, skipped)
    }
}
