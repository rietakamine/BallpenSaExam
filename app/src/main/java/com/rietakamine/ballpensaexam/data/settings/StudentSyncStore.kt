package com.rietakamine.ballpensaexam.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.syncDataStore by preferencesDataStore(name = "student_sync")

/** The Google Sheet link the student list syncs from, and when it last synced. */
class StudentSyncStore(private val context: Context) {
    private object Keys {
        val LINK = stringPreferencesKey("sheet_link")
        val LAST_SYNC = longPreferencesKey("last_sync_millis")
        val AUTO = booleanPreferencesKey("auto_sync_on_open")
    }

    val link: Flow<String> = context.syncDataStore.data.map { it[Keys.LINK].orEmpty() }
    val lastSyncMillis: Flow<Long?> = context.syncDataStore.data.map { it[Keys.LAST_SYNC] }

    /** On by default once a link is saved. */
    val autoSync: Flow<Boolean> = context.syncDataStore.data.map { it[Keys.AUTO] ?: true }

    suspend fun saveAutoSync(on: Boolean) {
        context.syncDataStore.edit { it[Keys.AUTO] = on }
    }

    suspend fun saveLink(link: String) {
        context.syncDataStore.edit { p ->
            if (link.isBlank()) { p.remove(Keys.LINK); p.remove(Keys.LAST_SYNC) } else p[Keys.LINK] = link.trim()
        }
    }

    suspend fun markSynced() {
        context.syncDataStore.edit { it[Keys.LAST_SYNC] = System.currentTimeMillis() }
    }
}
