package com.rietakamine.ballpensaexam.data.csv

import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import java.io.InputStream

data class ParsedStudent(
    val studentId: String,
    val name: String,
    val email: String,
    val sectionName: String?,
)

data class CsvImportResult(
    val students: List<ParsedStudent>,
    val skippedRows: Int,
    /** Set when the file is unusable, e.g. a required column is missing. */
    val error: String? = null,
)

/** Headers (case-insensitive): StudentID / RollID / ID, Name, Email, and optionally Section. */
object StudentCsvImporter {
    private val idHeaders = setOf("studentid", "rollid", "rollno", "id")
    private val sectionHeaders = setOf("section", "class", "classsection", "group")

    fun parse(input: InputStream): CsvImportResult {
        val rows = csvReader().readAllWithHeader(input)
        if (rows.isEmpty()) return CsvImportResult(emptyList(), 0, "The file has no data rows.")

        val normalized = rows.map { row ->
            row.mapKeys { it.key.replace("\uFEFF", "").replace(Regex("[\\s_]"), "").lowercase() }
        }
        val headers = normalized.first().keys
        val idKey = headers.firstOrNull { it in idHeaders }
            ?: return CsvImportResult(emptyList(), 0, "Missing a StudentID / RollID column.")
        if ("name" !in headers) return CsvImportResult(emptyList(), 0, "Missing a Name column.")
        if ("email" !in headers) return CsvImportResult(emptyList(), 0, "Missing an Email column.")
        val sectionKey = headers.firstOrNull { it in sectionHeaders }

        var skipped = 0
        val students = normalized.mapNotNull { row ->
            val id = row[idKey]?.trim().orEmpty()
            val name = row["name"]?.trim().orEmpty()
            if (id.isEmpty() || name.isEmpty()) {
                skipped++
                null
            } else {
                ParsedStudent(
                    studentId = id,
                    name = name,
                    email = row["email"]?.trim().orEmpty(),
                    sectionName = sectionKey?.let { row[it]?.trim() }?.takeIf { it.isNotEmpty() },
                )
            }
        }
        return CsvImportResult(students, skipped)
    }
}