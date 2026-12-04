package com.rietakamine.ballpensaexam.data.sync

/** Turns a pasted Google Sheets link into a URL that downloads the whole spreadsheet (every tab) as .xlsx. */
object SheetsLink {
    private val publishedRegex = Regex("""/spreadsheets/d/e/([a-zA-Z0-9_-]+)""")
    private val idRegex = Regex("""/spreadsheets/d/([a-zA-Z0-9_-]+)""")

    /**
     * Handles normal share links (".../d/<id>/edit?gid=123") and "Publish to web" links (".../d/e/<key>/pub...").
     * Any gid in the link is ignored: the export always holds all tabs. Null if it isn't a Sheets link.
     */
    fun toXlsxUrl(link: String): String? {
        val l = link.trim()
        if (!l.startsWith("https://docs.google.com/spreadsheets/", ignoreCase = true)) return null

        // Check this first: the plain regex would read the "e" in /d/e/ as the sheet ID.
        publishedRegex.find(l)?.let {
            return "https://docs.google.com/spreadsheets/d/e/${it.groupValues[1]}/pub?output=xlsx"
        }
        val id = idRegex.find(l)?.groupValues?.get(1) ?: return null
        return "https://docs.google.com/spreadsheets/d/$id/export?format=xlsx"
    }
}
