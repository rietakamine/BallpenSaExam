package com.rietakamine.ballpensaexam.data.sync

import java.io.File
import org.json.JSONObject

/**
 * What each item looked like at the end of the last successful sync (item key -> fingerprint).
 * Lets a sync tell "changed here" from "changed there". Tied to a [scope] (account or sheet):
 * a different scope starts from nothing, which is safe (the app simply wins on any difference).
 */
class BaselineStore(private val file: File) {
    private val lock = Any()

    fun load(scope: String): Map<String, String> = synchronized(lock) {
        runCatching {
            val root = JSONObject(file.readText())
            if (root.optString("scope") != scope) emptyMap()
            else {
                val items = root.getJSONObject("items")
                items.keys().asSequence().associateWith { items.getString(it) }
            }
        }.getOrDefault(emptyMap())
    }

    fun save(scope: String, items: Map<String, String>) = synchronized(lock) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(JSONObject().put("scope", scope).put("items", JSONObject(items as Map<*, *>)).toString())
            if (!tmp.renameTo(file)) { file.writeText(tmp.readText()); tmp.delete() }
        }
        Unit
    }

    fun clear() = synchronized(lock) { runCatching { file.delete() }; Unit }
}
