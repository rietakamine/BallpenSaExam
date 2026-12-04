package com.rietakamine.ballpensaexam.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.settings.MailSettings
import com.rietakamine.ballpensaexam.data.settings.MailSettingsStore
import com.rietakamine.ballpensaexam.mail.MailResult
import com.rietakamine.ballpensaexam.mail.ResultMailer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val loaded: Boolean = false,
    val form: MailSettings = MailSettings(),
    val portText: String = "587",
    val busy: Boolean = false,
    val message: String? = null,
)

class SettingsViewModel(
    private val store: MailSettingsStore,
    private val mailer: ResultMailer,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = store.settings.first()
            _state.value = SettingsUiState(loaded = true, form = saved, portText = saved.smtpPort.toString())
        }
    }

    private fun edit(block: (MailSettings) -> MailSettings) =
        _state.update { it.copy(form = block(it.form)) }

    fun onEmail(v: String) = edit { it.copy(senderEmail = v.trim()) }
    /** Google shows App Passwords as 4 groups of 4 letters with spaces; spaces are not part of it. */
    fun onPassword(v: String) = edit { it.copy(appPassword = v.filterNot(Char::isWhitespace)) }
    fun onName(v: String) = edit { it.copy(senderName = v) }
    fun onHost(v: String) = edit { it.copy(smtpHost = v.trim()) }
    fun onAttach(v: Boolean) = edit { it.copy(attachMarkedSheet = v) }
    fun onBreakdown(v: Boolean) = edit { it.copy(includeBreakdown = v) }
    fun onPort(v: String) {
        if (v.all(Char::isDigit) && v.length <= 5) {
            _state.update { it.copy(portText = v, form = it.form.copy(smtpPort = v.toIntOrNull() ?: 0)) }
        }
    }

    private fun validate(): String? {
        val f = _state.value.form
        return when {
            f.senderEmail.isBlank() || "@" !in f.senderEmail -> "Enter your email address."
            f.appPassword.isBlank() -> "Enter your App Password."
            f.smtpHost.isBlank() -> "Enter the SMTP host."
            f.smtpPort !in 1..65535 -> "Enter a valid port."
            else -> null
        }
    }

    fun save() {
        validate()?.let { msg -> _state.update { it.copy(message = msg) }; return }
        viewModelScope.launch {
            store.save(_state.value.form)
            _state.update { it.copy(message = "Saved.") }
        }
    }

    fun sendTest() {
        validate()?.let { msg -> _state.update { it.copy(message = msg) }; return }
        val form = _state.value.form
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            store.save(form)
            val result = mailer.send(
                form, to = form.senderEmail,
                subject = "Ballpensa Exam test email",
                body = "If you can read this, email sending works.",
            )
            _state.update {
                it.copy(
                    busy = false,
                    message = when (result) {
                        MailResult.Sent -> "Test email sent to ${form.senderEmail}."
                        MailResult.AuthFailed -> "Login rejected. Check the email and App Password."
                        is MailResult.Failed -> result.reason
                    },
                )
            }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}