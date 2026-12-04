package com.rietakamine.ballpensaexam.data.sync

/** Turns a pasted Google Sheets link into a URL that downloads the sheet as CSV. */
object SheetsLink {
    private val publishedRegex = Regex("""/spreadsheets/d/e/([a-zA-Z0-9_-]+)""")
    private val idRegex = Regex("""/spreadsheets/d/([a-zA-Z0-9_-]+)""")
    private val gidRegex = Regex("""[#&?]gid=(\d+)""")

    /**
     * Handles normal share links (".../d/<id>/edit?gid=123") and "Publish to web" links (".../d/e/<key>/pub...").
     * The gid picks the tab; without one, Google returns the first tab. Null if it isn't a Sheets link.
     */
    fun toCsvUrl(link: String): String? {
        val l = link.trim()
        if (!l.startsWith("https://docs.google.com/spreadsheets/", ignoreCase = true)) return null
        val gid = gidRegex.find(l)?.groupValues?.get(1)
        val gidPart = gid?.let { "&gid=$it" }.orEmpty()

        // Check this first: the plain regex would read the "e" in /d/e/ as the sheet ID.
        publishedRegex.find(l)?.let {
            return "https://docs.google.com/spreadsheets/d/e/${it.groupValues[1]}/pub?output=csv$gidPart"
        }
        val id = idRegex.find(l)?.groupValues?.get(1) ?: return null
        return "https://docs.google.com/spreadsheets/d/$id/export?format=csv$gidPart"
    }
}
