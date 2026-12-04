package com.rietakamine.ballpensaexam.data.export

import com.rietakamine.ballpensaexam.data.local.relation.StudentWithSection
import com.rietakamine.ballpensaexam.data.xlsx.SheetTable
import java.io.ByteArrayOutputStream

object StudentsXlsx {
    private const val NO_SECTION = "No section"
    private val header = listOf("StudentID", "Name", "Email", "Section")

    /**
     * One tab per section, with the same columns the importer reads, so the file can be imported again.
     * A student in several sections appears on each of those tabs, and the Section column on every row lists
     * all of their sections ("; " separated). Students with no section go on a "No section" tab. When nothing
     * has a section there is a single "Students" tab.
     */
    fun build(rows: List<StudentWithSection>): ByteArray {
        val sorted = rows.sortedBy { it.student.name.lowercase() }
        fun row(s: StudentWithSection) = listOf(s.student.studentId, s.student.name, s.student.email, s.sectionNames.joinToString("; "))

        val bySection = sortedMapOf<String, MutableList<StudentWithSection>>(compareBy { it.lowercase() })
        val loose = ArrayList<StudentWithSection>()
        for (s in sorted) {
            if (s.sectionNames.isEmpty()) loose += s
            else s.sectionNames.forEach { bySection.getOrPut(it) { ArrayList() } += s }
        }

        val tabs = ArrayList<Pair<String, List<StudentWithSection>>>()
        bySection.forEach { (name, list) -> tabs += name to list }
        if (loose.isNotEmpty()) tabs += (if (tabs.isEmpty()) "Students" else NO_SECTION) to loose
        if (tabs.isEmpty()) tabs += "Students" to emptyList()

        val used = HashSet<String>()
        val sheets = tabs.map { (name, list) ->
            SheetTable(uniqueTabName(name, used), listOf(header) + list.map(::row))
        }
        return ByteArrayOutputStream().also { com.rietakamine.ballpensaexam.data.xlsx.XlsxWriter.write(it, sheets) }.toByteArray()
    }

    /** Excel tab names: at most 31 characters, none of []:*?/\ , unique ignoring case, not blank. */
    private fun uniqueTabName(raw: String, used: MutableSet<String>): String {
        val base = raw.map { if (it in "[]:*?/\\") ' ' else it }.joinToString("").trim().trim('\'').ifEmpty { "Sheet" }.take(31)
        var candidate = base
        var n = 2
        while (!used.add(candidate.lowercase())) {
            val suffix = " ($n)"
            candidate = base.take(31 - suffix.length) + suffix
            n++
        }
        return candidate
    }
}
