package com.rietakamine.ballpensaexam.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.settings.MailAccount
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
    /** Port text for each account, same order as [MailSettings.accounts]. */
    val portTexts: List<String> = listOf("587"),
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
            _state.value = SettingsUiState(
                loaded = true, form = saved,
                portTexts = saved.accounts.map { it.smtpPort.toString() },
            )
        }
    }

    private fun edit(block: (MailSettings) -> MailSettings) =
        _state.update { it.copy(form = block(it.form)) }

    private fun editAccount(i: Int, block: (MailAccount) -> MailAccount) = edit { f ->
        f.copy(accounts = f.accounts.mapIndexed { idx, a -> if (idx == i) block(a) else a })
    }

    fun onEmail(i: Int, v: String) = editAccount(i) { it.copy(email = v.trim()) }
    /** Google shows App Passwords as 4 groups of 4 letters with spaces; spaces are not part of it. */
    fun onPassword(i: Int, v: String) = editAccount(i) { it.copy(appPassword = v.filterNot(Char::isWhitespace)) }
    fun onHost(i: Int, v: String) = editAccount(i) { it.copy(smtpHost = v.trim()) }
    fun onPort(i: Int, v: String) {
        if (v.all(Char::isDigit) && v.length <= 5) {
            _state.update { s ->
                s.copy(
                    portTexts = s.portTexts.mapIndexed { idx, t -> if (idx == i) v else t },
                    form = s.form.copy(
                        accounts = s.form.accounts.mapIndexed { idx, a ->
                            if (idx == i) a.copy(smtpPort = v.toIntOrNull() ?: 0) else a
                        },
                    ),
                )
            }
        }
    }

    fun onName(v: String) = edit { it.copy(senderName = v) }
    fun onAttach(v: Boolean) = edit { it.copy(attachMarkedSheet = v) }
    fun onBreakdown(v: Boolean) = edit { it.copy(includeBreakdown = v) }

    fun addAccount() = _state.update {
        it.copy(
            form = it.form.copy(accounts = it.form.accounts + MailAccount()),
            portTexts = it.portTexts + MailAccount().smtpPort.toString(),
        )
    }

    fun removeAccount(i: Int) = _state.update { s ->
        if (s.form.accounts.size <= 1) return@update s
        s.copy(
            form = s.form.copy(accounts = s.form.accounts.filterIndexed { idx, _ -> idx != i }),
            portTexts = s.portTexts.filterIndexed { idx, _ -> idx != i },
        )
    }

    private fun isEmpty(a: MailAccount) = a.email.isBlank() && a.appPassword.isBlank()

    private fun validate(): String? {
        val accounts = _state.value.form.accounts
        if (accounts.none { !isEmpty(it) }) return "Add at least one email account."
        accounts.forEachIndexed { i, a ->
            if (isEmpty(a)) return@forEachIndexed
            val n = i + 1
            when {
                a.email.isBlank() || "@" !in a.email -> return "Account $n: enter the email address."
                a.appPassword.isBlank() -> return "Account $n: enter the App Password."
                a.smtpHost.isBlank() -> return "Account $n: enter the SMTP host."
                a.smtpPort !in 1..65535 -> return "Account $n: enter a valid port."
            }
        }
        return null
    }

    /** Drops accounts left completely blank. */
    private fun cleaned(): MailSettings {
        val f = _state.value.form
        val kept = f.accounts.filterNot(::isEmpty)
        return f.copy(accounts = kept.ifEmpty { listOf(MailAccount()) })
    }

    private fun applyCleaned(clean: MailSettings) = _state.update {
        it.copy(form = clean, portTexts = clean.accounts.map { a -> a.smtpPort.toString() })
    }

    fun save() {
        validate()?.let { msg -> _state.update { it.copy(message = msg) }; return }
        viewModelScope.launch {
            val clean = cleaned()
            store.save(clean)
            applyCleaned(clean)
            _state.update { it.copy(message = "Saved.") }
        }
    }

    /** Sends a test from every account to itself and reports each one. */
    fun sendTest() {
        validate()?.let { msg -> _state.update { it.copy(message = msg) }; return }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val clean = cleaned()
            store.save(clean)
            applyCleaned(clean)
            val lines = clean.usableAccounts.map { a ->
                val r = mailer.sendVia(
                    clean, a, to = a.email,
                    subject = "Ballpensa Exam test email",
                    body = "If you can read this, email sending works.",
                )
                "${a.email}: " + when (r) {
                    is MailResult.Sent -> "OK"
                    MailResult.AuthFailed -> "login rejected"
                    MailResult.RateLimited -> "sending limit reached"
                    is MailResult.Failed -> r.reason
                }
            }
            _state.update { it.copy(busy = false, message = lines.joinToString("\n")) }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}
