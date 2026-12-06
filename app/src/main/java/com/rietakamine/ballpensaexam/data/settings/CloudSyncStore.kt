package com.rietakamine.ballpensaexam.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cloudDataStore by preferencesDataStore(name = "cloud_sync")

data class CloudSettings(
    /** Subjects and exams sync on their own after changes. Off until the user turns it on. */
    val examsAuto: Boolean = false,
    /** Students sync with the chosen Google Sheet on their own. Off until the user turns it on. */
    val studentsAuto: Boolean = false,
    val sheetId: String = "",
    val sheetName: String = "",
    val lastExamSync: Long? = null,
    val lastStudentSync: Long? = null,
    /** The sign-in dialog has been shown (and closed) once, so it is not shown at every launch. */
    val loginPromptSeen: Boolean = false,
)

/** Settings of the optional account: what syncs, and how. Separate from the older link-based StudentSyncStore. */
class CloudSyncStore(private val context: Context) {
    private object Keys {
        val EXAMS_AUTO = booleanPreferencesKey("exams_auto")
        val STUDENTS_AUTO = booleanPreferencesKey("students_auto")
        val SHEET_ID = stringPreferencesKey("sheet_id")
        val SHEET_NAME = stringPreferencesKey("sheet_name")
        val LAST_EXAMS = longPreferencesKey("last_exam_sync")
        val LAST_STUDENTS = longPreferencesKey("last_student_sync")
        val PROMPT_SEEN = booleanPreferencesKey("login_prompt_seen")
    }

    val settings: Flow<CloudSettings> = context.cloudDataStore.data.map { p ->
        CloudSettings(
            examsAuto = p[Keys.EXAMS_AUTO] ?: false,
            studentsAuto = p[Keys.STUDENTS_AUTO] ?: false,
            sheetId = p[Keys.SHEET_ID].orEmpty(),
            sheetName = p[Keys.SHEET_NAME].orEmpty(),
            lastExamSync = p[Keys.LAST_EXAMS],
            lastStudentSync = p[Keys.LAST_STUDENTS],
            loginPromptSeen = p[Keys.PROMPT_SEEN] ?: false,
        )
    }

    suspend fun setExamsAuto(on: Boolean) { context.cloudDataStore.edit { it[Keys.EXAMS_AUTO] = on } }
    suspend fun setStudentsAuto(on: Boolean) { context.cloudDataStore.edit { it[Keys.STUDENTS_AUTO] = on } }
    suspend fun markExamSync() { context.cloudDataStore.edit { it[Keys.LAST_EXAMS] = System.currentTimeMillis() } }
    suspend fun markStudentSync() { context.cloudDataStore.edit { it[Keys.LAST_STUDENTS] = System.currentTimeMillis() } }
    suspend fun setLoginPromptSeen() { context.cloudDataStore.edit { it[Keys.PROMPT_SEEN] = true } }

    suspend fun saveSheet(id: String, name: String) {
        context.cloudDataStore.edit {
            it[Keys.SHEET_ID] = id
            it[Keys.SHEET_NAME] = name
            it.remove(Keys.LAST_STUDENTS)
        }
    }

    suspend fun clearSheet() {
        context.cloudDataStore.edit {
            it.remove(Keys.SHEET_ID); it.remove(Keys.SHEET_NAME); it.remove(Keys.LAST_STUDENTS)
            it[Keys.STUDENTS_AUTO] = false
        }
    }

    /** On sign-out: everything tied to the account goes. The "prompt seen" flag stays. */
    suspend fun clearAccountData() {
        context.cloudDataStore.edit {
            it.remove(Keys.EXAMS_AUTO); it.remove(Keys.STUDENTS_AUTO)
            it.remove(Keys.SHEET_ID); it.remove(Keys.SHEET_NAME)
            it.remove(Keys.LAST_EXAMS); it.remove(Keys.LAST_STUDENTS)
        }
    }
}
