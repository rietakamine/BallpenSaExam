package com.rietakamine.ballpensaexam.data.xlsx

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a plain .xlsx with one tab per [SheetTable]. Every cell is text (so IDs keep their leading zeros).
 * Tab names must already be valid: 1-31 characters, none of []:*?/\ and unique ignoring case.
 */
object XlsxWriter {
    fun write(out: OutputStream, sheets: List<SheetTable>) {
        require(sheets.isNotEmpty()) { "A workbook needs at least one tab." }
        ZipOutputStream(out).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            val xml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"

            put(
                "[Content_Types].xml",
                xml + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                    "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                    "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                    "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                    sheets.indices.joinToString("") {
                        "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                    } + "</Types>",
            )
            put(
                "_rels/.rels",
                xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
                    "</Relationships>",
            )
            put(
                "xl/workbook.xml",
                xml + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
                    "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>" +
                    sheets.mapIndexed { i, s -> "<sheet name=\"${esc(s.name)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") +
                    "</sheets></workbook>",
            )
            put(
                "xl/_rels/workbook.xml.rels",
                xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    sheets.indices.joinToString("") {
                        "<Relationship Id=\"rId${it + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>"
                    } + "</Relationships>",
            )
            sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(xml, s)) }
        }
    }

    private fun sheetXml(header: String, sheet: SheetTable): String {
        val sb = StringBuilder(header)
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        val columns = sheet.rows.maxOfOrNull { it.size } ?: 0
        if (columns > 0) {
            sb.append("<cols>")
            for (c in 0 until columns) {
                val longest = sheet.rows.maxOf { it.getOrNull(c)?.length ?: 0 }
                sb.append("<col min=\"${c + 1}\" max=\"${c + 1}\" width=\"${(longest + 2).coerceIn(10, 50)}\" customWidth=\"1\"/>")
            }
            sb.append("</cols>")
        }
        sb.append("<sheetData>")
        sheet.rows.forEachIndexed { r, cells ->
            sb.append("<row r=\"${r + 1}\">")
            cells.forEachIndexed { c, text ->
                if (text.isNotEmpty()) {
                    sb.append("<c r=\"${columnName(c)}${r + 1}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(esc(text)).append("</t></is></c>")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    /** 0 -> "A", 25 -> "Z", 26 -> "AA". */
    private fun columnName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) { n--; sb.append('A' + n % 26); n /= 26 }
        return sb.reverse().toString()
    }

    /** Escapes XML and drops the control characters XML 1.0 can't hold. */
    private fun esc(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r' -> {}
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
