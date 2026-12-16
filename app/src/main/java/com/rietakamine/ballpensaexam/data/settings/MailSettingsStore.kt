package com.rietakamine.ballpensaexam.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.mailDataStore by preferencesDataStore(name = "mail_settings")

class MailSettingsStore(private val context: Context) {

    private object Keys {
        // Legacy single-account keys. Read once to migrate, removed on the next save.
        val EMAIL = stringPreferencesKey("sender_email")
        val PASSWORD = stringPreferencesKey("app_password_encrypted")
        val HOST = stringPreferencesKey("smtp_host")
        val PORT = intPreferencesKey("smtp_port")

        val ACCOUNTS = stringPreferencesKey("accounts_json")
        val NAME = stringPreferencesKey("sender_name")
        val ATTACH = booleanPreferencesKey("attach_marked_sheet")
        val BREAKDOWN = booleanPreferencesKey("include_breakdown")
    }

    val settings: Flow<MailSettings> = context.mailDataStore.data.map { p ->
        val d = MailSettings()
        val accounts = p[Keys.ACCOUNTS]?.let(::decode)
            ?: p[Keys.EMAIL]?.let { email ->
                listOf(
                    MailAccount(
                        email = email,
                        appPassword = p[Keys.PASSWORD]?.let(SecretBox::decrypt).orEmpty(),
                        smtpHost = p[Keys.HOST] ?: MailAccount().smtpHost,
                        smtpPort = p[Keys.PORT] ?: MailAccount().smtpPort,
                    )
                )
            }
            ?: d.accounts
        MailSettings(
            accounts = accounts.ifEmpty { d.accounts },
            senderName = p[Keys.NAME] ?: d.senderName,
            attachMarkedSheet = p[Keys.ATTACH] ?: d.attachMarkedSheet,
            includeBreakdown = p[Keys.BREAKDOWN] ?: d.includeBreakdown,
        )
    }

    suspend fun save(s: MailSettings) {
        val cleaned = s.accounts
            .map { it.copy(email = it.email.trim(), smtpHost = it.smtpHost.trim()) }
            .filter { it.email.isNotBlank() }
        context.mailDataStore.edit { p ->
            p[Keys.ACCOUNTS] = encode(cleaned)
            p.remove(Keys.EMAIL); p.remove(Keys.PASSWORD); p.remove(Keys.HOST); p.remove(Keys.PORT)
            p[Keys.NAME] = s.senderName.trim()
            p[Keys.ATTACH] = s.attachMarkedSheet
            p[Keys.BREAKDOWN] = s.includeBreakdown
        }
    }

    private fun encode(list: List<MailAccount>): String = JSONArray().also { arr ->
        list.forEach {
            arr.put(
                JSONObject()
                    .put("e", it.email)
                    .put("p", if (it.appPassword.isBlank()) "" else SecretBox.encrypt(it.appPassword))
                    .put("h", it.smtpHost)
                    .put("o", it.smtpPort)
            )
        }
    }.toString()

    private fun decode(json: String): List<MailAccount> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val enc = o.optString("p")
            MailAccount(
                email = o.optString("e"),
                appPassword = if (enc.isBlank()) "" else SecretBox.decrypt(enc).orEmpty(),
                smtpHost = o.optString("h", MailAccount().smtpHost),
                smtpPort = o.optInt("o", MailAccount().smtpPort),
            )
        }
    }.getOrDefault(emptyList())
}
