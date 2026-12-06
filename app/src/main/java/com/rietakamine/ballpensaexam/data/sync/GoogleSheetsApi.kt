package com.rietakamine.ballpensaexam.data.sync

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class SheetsApiException(val code: Int, message: String) : IOException(message)

/** Plain REST calls to the Google Sheets and Drive APIs with an access token. No Google client library needed. */
class GoogleSheetsApi {
    data class DriveSheet(val id: String, val name: String)
    data class Meta(val title: String, val tabs: List<String>)

    private val sheets = "https://sheets.googleapis.com/v4/spreadsheets"

    /** Your spreadsheets, newest first. Needs the Drive "file names" permission; the caller falls back to a pasted link. */
    suspend fun listSpreadsheets(token: String): List<DriveSheet> = withContext(Dispatchers.IO) {
        val q = "mimeType='application/vnd.google-apps.spreadsheet' and trashed=false"
        val url = "https://www.googleapis.com/drive/v3/files?q=${enc(q)}&orderBy=${enc("modifiedTime desc")}" +
            "&pageSize=100&fields=${enc("files(id,name)")}"
        val files = request("GET", url, token).optJSONArray("files") ?: JSONArray()
        List(files.length()) { i -> files.getJSONObject(i).let { DriveSheet(it.getString("id"), it.optString("name")) } }
    }

    suspend fun meta(token: String, id: String): Meta = withContext(Dispatchers.IO) {
        val url = "$sheets/$id?fields=${enc("properties.title,sheets.properties.title")}"
        val json = request("GET", url, token)
        val tabs = json.optJSONArray("sheets") ?: JSONArray()
        Meta(
            title = json.optJSONObject("properties")?.optString("title").orEmpty(),
            tabs = List(tabs.length()) { i -> tabs.getJSONObject(i).getJSONObject("properties").getString("title") },
        )
    }

    /** Every row of [tab] as text (what the cell shows). Rows can be shorter than the header. */
    suspend fun readTab(token: String, id: String, tab: String): List<List<String>> = withContext(Dispatchers.IO) {
        val json = request("GET", "$sheets/$id/values/${enc(quote(tab))}", token)
        val rows = json.optJSONArray("values") ?: JSONArray()
        List(rows.length()) { r ->
            val row = rows.getJSONArray(r)
            List(row.length()) { c -> row.optString(c, "") }
        }
    }

    suspend fun addTab(token: String, id: String, title: String) = withContext(Dispatchers.IO) {
        val body = JSONObject().put(
            "requests",
            JSONArray().put(JSONObject().put("addSheet", JSONObject().put("properties", JSONObject().put("title", title)))),
        )
        request("POST", "$sheets/$id:batchUpdate", token, body.toString())
        Unit
    }

    /** Clears [tab] and writes [rows] from A1. Values go in as typed text, so IDs like 00123 keep their zeros. */
    suspend fun replaceTab(token: String, id: String, tab: String, rows: List<List<String>>) = withContext(Dispatchers.IO) {
        request("POST", "$sheets/$id/values/${enc(quote(tab))}:clear", token, "{}")
        if (rows.isNotEmpty()) {
            val body = JSONObject()
                .put("majorDimension", "ROWS")
                .put("values", JSONArray(rows.map { JSONArray(it) }))
            request("PUT", "$sheets/$id/values/${enc(quote(tab) + "!A1")}?valueInputOption=RAW", token, body.toString())
        }
        Unit
    }

    /** A new spreadsheet in the person's Drive with one tab called [tab]. Returns its id. */
    suspend fun createSpreadsheet(token: String, title: String, tab: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("properties", JSONObject().put("title", title))
            .put("sheets", JSONArray().put(JSONObject().put("properties", JSONObject().put("title", tab))))
        request("POST", sheets, token, body.toString()).getString("spreadsheetId")
    }

    private fun quote(tab: String) = "'" + tab.replace("'", "''") + "'"
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun request(method: String, url: String, token: String, body: String? = null): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw SheetsApiException(code, explain(code, text))
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun explain(code: Int, text: String): String {
        val googleMessage = runCatching { JSONObject(text).getJSONObject("error").optString("message") }.getOrNull().orEmpty()
        return when {
            code == 401 -> "Google access expired. Tap Allow Google Sheets again."
            code == 404 -> "That sheet wasn't found. Check the link, and that this Google account can open it."
            code == 429 -> "Google is limiting requests. Try again in a minute."
            code == 403 && (googleMessage.contains("has not been used", true) || googleMessage.contains("disabled", true)) ->
                "Turn on the Google Sheets API (and Drive API) in your Google Cloud project. See the setup notes."
            code == 403 -> "This Google account isn't allowed to change that sheet."
            googleMessage.isNotBlank() -> googleMessage
            else -> "Google returned an error (HTTP $code)."
        }
    }
}
