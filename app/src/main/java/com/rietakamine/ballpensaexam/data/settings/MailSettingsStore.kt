package com.rietakamine.ballpensaexam.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mailDataStore by preferencesDataStore(name = "mail_settings")

class MailSettingsStore(private val context: Context) {

    private object Keys {
        val EMAIL = stringPreferencesKey("sender_email")
        val PASSWORD = stringPreferencesKey("app_password_encrypted")
        val NAME = stringPreferencesKey("sender_name")
        val HOST = stringPreferencesKey("smtp_host")
        val PORT = intPreferencesKey("smtp_port")
        val ATTACH = booleanPreferencesKey("attach_marked_sheet")
        val BREAKDOWN = booleanPreferencesKey("include_breakdown")
    }

    val settings: Flow<MailSettings> = context.mailDataStore.data.map { p ->
        val d = MailSettings()
        MailSettings(
            senderEmail = p[Keys.EMAIL] ?: d.senderEmail,
            appPassword = p[Keys.PASSWORD]?.let(SecretBox::decrypt).orEmpty(),
            senderName = p[Keys.NAME] ?: d.senderName,
            smtpHost = p[Keys.HOST] ?: d.smtpHost,
            smtpPort = p[Keys.PORT] ?: d.smtpPort,
            attachMarkedSheet = p[Keys.ATTACH] ?: d.attachMarkedSheet,
            includeBreakdown = p[Keys.BREAKDOWN] ?: d.includeBreakdown,
        )
    }

    suspend fun save(s: MailSettings) {
        context.mailDataStore.edit { p ->
            p[Keys.EMAIL] = s.senderEmail.trim()
            if (s.appPassword.isBlank()) p.remove(Keys.PASSWORD)
            else p[Keys.PASSWORD] = SecretBox.encrypt(s.appPassword)
            p[Keys.NAME] = s.senderName.trim()
            p[Keys.HOST] = s.smtpHost.trim()
            p[Keys.PORT] = s.smtpPort
            p[Keys.ATTACH] = s.attachMarkedSheet
            p[Keys.BREAKDOWN] = s.includeBreakdown
        }
    }
}