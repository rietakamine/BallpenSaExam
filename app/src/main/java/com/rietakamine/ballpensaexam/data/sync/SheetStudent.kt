package com.rietakamine.ballpensaexam.data.sync

/** One student as it appears in a Google Sheet row. */
data class SheetStudent(
    val studentId: String,
    val name: String,
    val email: String,
    val sections: Set<String>,
) {
    /** Changes when anything a person can edit changes. Section order and letter case don't count. */
    fun fingerprint(): String = Hashing.sha256(
        listOf(
            name.trim(),
            email.trim().lowercase(),
            sections.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.sorted().joinToString("|"),
        ).joinToString("\u0001")
    )
}
