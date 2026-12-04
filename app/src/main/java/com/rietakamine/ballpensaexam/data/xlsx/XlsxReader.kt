package com.rietakamine.ballpensaexam.data.xlsx

import android.util.Xml
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.math.BigDecimal
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser

/**
 * Reads the visible tabs of an .xlsx workbook as plain text, in tab order. No library needed: an .xlsx is a zip
 * of XML files. Every cell comes back as text; numbers are written without exponent or trailing ".0" so a
 * numeric ID cell like 2023001 reads as "2023001". Dates and formulas give whatever value Excel stored.
 */
object XlsxReader {
    private const val MAX_ENTRY_BYTES = 64L * 1024 * 1024

    /** .xlsx files are zips and start with "PK". */
    fun looksLikeXlsx(bytes: ByteArray): Boolean =
        bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    fun read(input: InputStream): List<SheetTable> {
        val parts = HashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val n = entry.name
                // Only the XML parts we need. Skips images and other bulky parts.
                if (entry.isDirectory || !(n.startsWith("xl/") && (n.endsWith(".xml") || n.endsWith(".rels")))) continue
                parts[n] = zip.readCapped()
            }
        }
        val workbook = parts["xl/workbook.xml"] ?: error("Not an Excel workbook.")
        val rels = parts["xl/_rels/workbook.xml.rels"]?.let(::parseRelationships).orEmpty()
        val shared = parts["xl/sharedStrings.xml"]?.let(::parseSharedStrings).orEmpty()

        return parseWorkbookSheets(workbook).mapNotNull { sheet ->
            if (sheet.hidden) return@mapNotNull null
            val target = rels[sheet.relId] ?: return@mapNotNull null
            val path = if (target.startsWith("/")) target.removePrefix("/") else "xl/$target"
            val xml = parts[path] ?: return@mapNotNull null
            SheetTable(sheet.name, parseSheet(xml, shared))
        }
    }

    private fun ZipInputStream.readCapped(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = read(buf)
            if (n < 0) break
            total += n
            if (total > MAX_ENTRY_BYTES) error("The workbook is too large.")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun parser(bytes: ByteArray): XmlPullParser =
        Xml.newPullParser().apply { setInput(ByteArrayInputStream(bytes), null) }

    private fun XmlPullParser.local(): String = name.substringAfter(':')

    /** Attribute by name without its namespace prefix (so "r:id" is found as "id"). */
    private fun XmlPullParser.attr(local: String): String? {
        for (i in 0 until attributeCount) if (getAttributeName(i).substringAfter(':') == local) return getAttributeValue(i)
        return null
    }

    private class SheetRef(val name: String, val relId: String, val hidden: Boolean)

    private fun parseWorkbookSheets(bytes: ByteArray): List<SheetRef> {
        val p = parser(bytes)
        val out = ArrayList<SheetRef>()
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && p.local() == "sheet") {
                val name = p.attr("name") ?: continue
                val relId = p.attr("id") ?: continue
                out += SheetRef(name, relId, hidden = p.attr("state").let { it == "hidden" || it == "veryHidden" })
            }
        }
        return out
    }

    private fun parseRelationships(bytes: ByteArray): Map<String, String> {
        val p = parser(bytes)
        val out = HashMap<String, String>()
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && p.local() == "Relationship") {
                val id = p.attr("Id") ?: continue
                val target = p.attr("Target") ?: continue
                out[id] = target
            }
        }
        return out
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val p = parser(bytes)
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var phonetic = 0
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.local()) {
                    "si" -> sb.setLength(0)
                    "rPh" -> phonetic++
                    "t" -> { val text = p.nextText(); if (phonetic == 0) sb.append(text) }
                }
                XmlPullParser.END_TAG -> when (p.local()) {
                    "rPh" -> phonetic--
                    "si" -> out += sb.toString()
                }
            }
        }
        return out
    }

    private fun parseSheet(bytes: ByteArray, shared: List<String>): List<List<String>> {
        val p = parser(bytes)
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        var nextCol = 0
        var col = 0
        var type: String? = null
        var value = StringBuilder()
        var phonetic = 0
        var inCell = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.local()) {
                    "row" -> { row = ArrayList(); nextCol = 0 }
                    "c" -> {
                        inCell = true
                        col = p.attr("r")?.let(::columnIndex) ?: nextCol
                        type = p.attr("t")
                        value = StringBuilder()
                    }
                    "v" -> if (inCell) { val text = p.nextText(); if (type != "inlineStr") value.append(text) }
                    "rPh" -> phonetic++
                    "t" -> if (inCell && type == "inlineStr") { val text = p.nextText(); if (phonetic == 0) value.append(text) }
                }
                XmlPullParser.END_TAG -> when (p.local()) {
                    "rPh" -> phonetic--
                    "c" -> {
                        inCell = false
                        while (row.size < col) row += ""
                        row += cellText(type, value.toString(), shared)
                        nextCol = col + 1
                    }
                    "row" -> rows += row
                }
            }
        }
        return rows
    }

    private fun cellText(type: String?, raw: String, shared: List<String>): String = when (type) {
        "s" -> raw.trim().toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
        "inlineStr", "str" -> raw
        "b" -> if (raw.trim() == "1") "TRUE" else "FALSE"
        "e" -> ""
        else -> plainNumber(raw)
    }

    /** "2.023001E6" -> "2023001", "12.0" -> "12". Anything that isn't a number is returned as is. */
    private fun plainNumber(raw: String): String {
        val v = raw.trim()
        if (v.isEmpty()) return ""
        val d = v.toBigDecimalOrNull() ?: return raw
        return if (d.compareTo(BigDecimal.ZERO) == 0) "0" else d.stripTrailingZeros().toPlainString()
    }

    /** "A" -> 0, "B" -> 1, "AA" -> 26. Ignores the row digits ("C12" -> 2). */
    private fun columnIndex(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else if (ch in 'a'..'z') n = n * 26 + (ch - 'a' + 1) else break
        }
        return n - 1
    }
}
