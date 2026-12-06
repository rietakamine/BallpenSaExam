package com.rietakamine.ballpensaexam.ui.account

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.auth.AuthOutcome
import com.rietakamine.ballpensaexam.data.auth.AuthRepository
import com.rietakamine.ballpensaexam.data.auth.AuthUser
import com.rietakamine.ballpensaexam.data.settings.CloudSyncStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

/**
 * Owns the sign-in dialog. One instance for the whole app (made at the top of the navigation),
 * so the dialog can be opened from any screen. Signing in is always optional.
 */
class AuthViewModel(
    private val auth: AuthRepository,
    private val store: CloudSyncStore,
) : ViewModel() {

    val user: StateFlow<AuthUser?> = auth.user
        .stateIn(viewModelScope, SharingStarted.Eagerly, auth.current())

    private val _dialogOpen = MutableStateFlow(false)
    val dialogOpen: StateFlow<Boolean> = _dialogOpen.asStateFlow()

    private val _ui = MutableStateFlow(LoginUiState())
    val ui: StateFlow<LoginUiState> = _ui.asStateFlow()

    init {
        // Offered once, on the first launch. After that it is only opened from Settings / Cloud sync.
        viewModelScope.launch {
            if (auth.current() == null && !store.settings.first().loginPromptSeen) _dialogOpen.value = true
        }
    }

    fun openDialog() {
        _ui.value = LoginUiState()
        _dialogOpen.value = true
    }

    /** "Exit": close the dialog and carry on with local saves only. */
    fun exit() {
        _dialogOpen.value = false
        viewModelScope.launch { store.setLoginPromptSeen() }
    }

    fun signIn(email: String, password: String) = perform { auth.signInWithEmail(email, password) }
    fun createAccount(email: String, password: String) = perform { auth.createWithEmail(email, password) }
    fun signInWithGoogle(activityContext: Context) = perform { auth.signInWithGoogle(activityContext) }

    fun resetPassword(email: String) {
        viewModelScope.launch {
            _ui.value = LoginUiState(busy = true)
            _ui.value = when (val r = auth.sendPasswordReset(email)) {
                AuthOutcome.Ok -> LoginUiState(message = "Password reset email sent. Check your inbox.")
                AuthOutcome.Cancelled -> LoginUiState()
                is AuthOutcome.Failed -> LoginUiState(message = r.message, isError = true)
            }
        }
    }

    private fun perform(block: suspend () -> AuthOutcome) {
        if (_ui.value.busy) return
        viewModelScope.launch {
            _ui.value = LoginUiState(busy = true)
            when (val r = block()) {
                AuthOutcome.Ok -> {
                    _ui.update { LoginUiState() }
                    exit()
                }
                AuthOutcome.Cancelled -> _ui.value = LoginUiState()
                is AuthOutcome.Failed -> _ui.value = LoginUiState(message = r.message, isError = true)
            }
        }
    }
}
