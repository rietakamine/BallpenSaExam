package com.rietakamine.ballpensaexam.data.export

import com.rietakamine.ballpensaexam.data.local.relation.StudentWithSection

object StudentsCsv {

    /**
     * Same columns the importer reads (StudentID, Name, Email, Section), so an export can be imported again.
     * Several sections go in one cell separated by "; ". UTF-8 with a BOM and CRLF, like the other exports.
     */
    fun build(rows: List<StudentWithSection>): String {
        val header = listOf("StudentID", "Name", "Email", "Section")
        val body = rows
            .sortedBy { it.student.name.lowercase() }
            .map { listOf(it.student.studentId, it.student.name, it.student.email, it.sectionNames.joinToString("; ")) }
        return "\uFEFF" + (listOf(header) + body).joinToString("\r\n") { cells ->
            cells.joinToString(",") { field(it) }
        } + "\r\n"
    }

    private fun field(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else value
}
