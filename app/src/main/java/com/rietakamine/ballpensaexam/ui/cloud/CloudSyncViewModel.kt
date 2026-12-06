package com.rietakamine.ballpensaexam.ui.cloud

import android.app.PendingIntent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.auth.AuthRepository
import com.rietakamine.ballpensaexam.data.auth.AuthUser
import com.rietakamine.ballpensaexam.data.auth.GoogleAuthorizer
import com.rietakamine.ballpensaexam.data.auth.TokenResult
import com.rietakamine.ballpensaexam.data.settings.CloudSettings
import com.rietakamine.ballpensaexam.data.settings.CloudSyncStore
import com.rietakamine.ballpensaexam.data.sync.GoogleSheetsApi
import com.rietakamine.ballpensaexam.data.sync.StudentSheetSync
import com.rietakamine.ballpensaexam.data.sync.SyncCoordinator
import com.rietakamine.ballpensaexam.data.sync.SyncUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CloudUiState(
    val user: AuthUser?,
    val settings: CloudSettings,
    val sync: SyncUiState,
)

data class PickerState(
    val loading: Boolean = true,
    val sheets: List<GoogleSheetsApi.DriveSheet> = emptyList(),
    val error: String? = null,
)

class CloudSyncViewModel(
    private val auth: AuthRepository,
    private val store: CloudSyncStore,
    private val coordinator: SyncCoordinator,
    private val authorizer: GoogleAuthorizer,
    private val api: GoogleSheetsApi,
) : ViewModel() {

    val state: StateFlow<CloudUiState> = combine(auth.user, store.settings, coordinator.state) { u, s, c ->
        CloudUiState(u, s, c)
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000),
        CloudUiState(auth.current(), CloudSettings(), SyncUiState()),
    )

    private val _picker = MutableStateFlow<PickerState?>(null)
    val picker: StateFlow<PickerState?> = _picker.asStateFlow()

    private val _note = MutableStateFlow<String?>(null)
    val note: StateFlow<String?> = _note.asStateFlow()
    fun noteShown() { _note.value = null }

    /** Google's one-time approval screen. The screen launches it and reports back with [onConsentResult]. */
    private val _consent = MutableSharedFlow<PendingIntent>(extraBufferCapacity = 1)
    val consent: SharedFlow<PendingIntent> = _consent.asSharedFlow()
    private var afterConsent: (() -> Unit)? = null

    private fun askConsent(intent: PendingIntent, then: () -> Unit) {
        afterConsent = then
        _consent.tryEmit(intent)
    }

    fun onConsentResult(granted: Boolean) {
        val next = afterConsent
        afterConsent = null
        if (granted) next?.invoke() else {
            _note.value = "Google Sheets access wasn't allowed."
            _picker.value = _picker.value?.copy(loading = false, error = "Google Sheets access wasn't allowed.")
        }
    }

    // ---- settings ----

    fun setExamsAuto(on: Boolean) { viewModelScope.launch { store.setExamsAuto(on) } }
    fun setStudentsAuto(on: Boolean) { viewModelScope.launch { store.setStudentsAuto(on) } }

    fun signOut() {
        viewModelScope.launch {
            auth.signOut()
            store.clearAccountData()
            coordinator.forgetAccount()
        }
    }

    // ---- sync ----

    fun syncExams() { viewModelScope.launch { coordinator.syncExams() } }

    fun syncStudents() {
        viewModelScope.launch {
            val outcome = coordinator.syncStudents()
            outcome.consent?.let { askConsent(it) { syncStudents() } }
        }
    }

    fun allowSheets() {
        viewModelScope.launch {
            val outcome = coordinator.requestSheetsAccess()
            val intent = outcome.consent
            if (intent != null) askConsent(intent) { allowSheets() } else _note.value = outcome.message
        }
    }

    // ---- choosing the sheet ----

    private suspend fun token(retry: () -> Unit, onFail: (String) -> Unit): String? {
        val user = auth.current()
        if (user == null) { onFail("Sign in first."); return null }
        return when (val t = authorizer.requestToken(user.email)) {
            is TokenResult.Token -> t.value
            is TokenResult.NeedsConsent -> { askConsent(t.intent, retry); null }
            is TokenResult.Failed -> { onFail(t.message); null }
        }
    }

    fun openPicker() {
        _picker.value = PickerState()
        viewModelScope.launch {
            val token = token( retry = { openPicker() }) { _picker.value = PickerState(loading = false, error = it) } ?: return@launch
            _picker.value = try {
                PickerState(loading = false, sheets = api.listSpreadsheets(token))
            } catch (e: Exception) {
                PickerState(
                    loading = false,
                    error = "Couldn't list your sheets: ${coordinator.describe(e)} You can paste a link below instead.",
                )
            }
        }
    }

    fun closePicker() { _picker.value = null }

    fun pickSheet(sheet: GoogleSheetsApi.DriveSheet) {
        viewModelScope.launch {
            store.saveSheet(sheet.id, sheet.name)
            _picker.value = null
            _note.value = "Connected to \"${sheet.name}\". Tap Sync now to start."
        }
    }

    /** Accepts a full Google Sheets link or just the sheet ID. */
    fun useLink(text: String) {
        val id = Regex("""/spreadsheets/d/([a-zA-Z0-9_-]+)""").find(text)?.groupValues?.get(1)
            ?: text.trim().takeIf { Regex("""[a-zA-Z0-9_-]{20,}""").matches(it) }
        if (id == null) {
            _picker.value = _picker.value?.copy(error = "That doesn't look like a Google Sheets link.")
            return
        }
        viewModelScope.launch {
            _picker.value = _picker.value?.copy(loading = true, error = null)
            val token = token(retry = { useLink(text) }) { _picker.value = _picker.value?.copy(loading = false, error = it) }
                ?: return@launch
            try {
                val meta = api.meta(token, id)
                store.saveSheet(id, meta.title.ifBlank { "Google Sheet" })
                _picker.value = null
                _note.value = "Connected to \"${meta.title}\". Tap Sync now to start."
            } catch (e: Exception) {
                _picker.value = _picker.value?.copy(loading = false, error = coordinator.describe(e))
            }
        }
    }

    fun createSheet() {
        viewModelScope.launch {
            _picker.value = _picker.value?.copy(loading = true, error = null)
            val token = token(retry = { createSheet() }) { _picker.value = _picker.value?.copy(loading = false, error = it) }
                ?: return@launch
            try {
                val title = "Ballpensa Students"
                val id = api.createSpreadsheet(token, title, StudentSheetSync.TAB)
                store.saveSheet(id, title)
                _picker.value = null
                _note.value = "Created \"$title\" in your Google Drive. Tap Sync now to fill it."
            } catch (e: Exception) {
                _picker.value = _picker.value?.copy(loading = false, error = coordinator.describe(e))
            }
        }
    }

    fun disconnectSheet() { viewModelScope.launch { store.clearSheet() } }
}
