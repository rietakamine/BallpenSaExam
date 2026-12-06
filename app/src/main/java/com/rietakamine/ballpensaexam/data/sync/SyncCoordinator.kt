package com.rietakamine.ballpensaexam.data.sync

import android.app.PendingIntent
import com.google.firebase.firestore.FirebaseFirestoreException
import com.rietakamine.ballpensaexam.data.auth.AuthRepository
import com.rietakamine.ballpensaexam.data.auth.GoogleAuthorizer
import com.rietakamine.ballpensaexam.data.auth.TokenResult
import com.rietakamine.ballpensaexam.data.local.dao.SyncDao
import com.rietakamine.ballpensaexam.data.settings.CloudSyncStore
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

data class SyncOutcome(
    val ok: Boolean,
    val message: String,
    /** Set when Google needs the person to approve Sheets access first (can't happen in the background). */
    val consent: PendingIntent? = null,
)

data class SyncUiState(
    val examsBusy: Boolean = false,
    val studentsBusy: Boolean = false,
    val examsMessage: String? = null,
    val studentsMessage: String? = null,
)

/**
 * Runs the two syncs, by hand ("Sync now") or on their own.
 * Auto-sync works while the app is open: once at start, then a few seconds after each change.
 */
@OptIn(FlowPreview::class)
class SyncCoordinator(
    private val scope: CoroutineScope,
    private val auth: AuthRepository,
    private val authorizer: GoogleAuthorizer,
    private val store: CloudSyncStore,
    private val examSync: CloudExamSync,
    private val studentSync: StudentSheetSync,
    private val syncDao: SyncDao,
) {
    private val _state = MutableStateFlow(SyncUiState())
    val state: StateFlow<SyncUiState> = _state.asStateFlow()

    private val examLock = Mutex()
    private val studentLock = Mutex()
    private var lastExamFingerprint: String? = null
    private var lastStudentFingerprint: String? = null

    fun start() {
        // Subjects and exams.
        scope.launch {
            combine(auth.user.map { it?.uid }.distinctUntilChanged(), store.settings.map { it.examsAuto }.distinctUntilChanged()) { uid, on ->
                if (on) uid else null
            }.distinctUntilChanged().collectLatest { uid ->
                if (uid == null) return@collectLatest
                syncExams(auto = true)
                syncDao.observeChangeTick().debounce(5_000).collect {
                    if (runCatching { examSync.localFingerprint() }.getOrNull() != lastExamFingerprint) syncExams(auto = true)
                }
            }
        }
        // Students <-> Google Sheet.
        scope.launch {
            combine(
                auth.user.map { u -> u?.takeIf { it.isGoogle }?.uid }.distinctUntilChanged(),
                store.settings.map { if (it.studentsAuto) it.sheetId else "" }.distinctUntilChanged(),
            ) { uid, sheetId -> if (uid != null && sheetId.isNotBlank()) sheetId else null }
                .distinctUntilChanged().collectLatest { sheetId ->
                    if (sheetId == null) return@collectLatest
                    syncStudents(auto = true)
                    syncDao.observeChangeTick().debounce(5_000).collect {
                        if (runCatching { studentSync.localFingerprint() }.getOrNull() != lastStudentFingerprint) syncStudents(auto = true)
                    }
                }
        }
    }

    fun clearMessages() = _state.update { it.copy(examsMessage = null, studentsMessage = null) }

    /** Forget what the last syncs saw. Called on sign-out, so the next account starts clean. */
    fun forgetAccount() {
        lastExamFingerprint = null
        lastStudentFingerprint = null
        _state.value = SyncUiState()
    }

    suspend fun syncExams(auto: Boolean = false): SyncOutcome = examLock.withLock {
        val user = auth.current() ?: return@withLock SyncOutcome(false, "Sign in first.")
        _state.update { it.copy(examsBusy = true) }
        val outcome = try {
            val r = withTimeout(90_000) { examSync.sync(user.uid) }
            store.markExamSync()
            lastExamFingerprint = examSync.localFingerprint()
            val changed = r.fromCloud + r.toCloud + r.removedFromCloud > 0
            SyncOutcome(true, if (!changed) "Subjects and exams are up to date." else buildString {
                append("Subjects and exams synced")
                val parts = listOfNotNull(
                    r.toCloud.takeIf { it > 0 }?.let { "$it uploaded" },
                    r.fromCloud.takeIf { it > 0 }?.let { "$it downloaded" },
                    r.removedFromCloud.takeIf { it > 0 }?.let { "$it removed from the cloud" },
                )
                append(": ").append(parts.joinToString(", ")).append(".")
            })
        } catch (e: TimeoutCancellationException) {
            SyncOutcome(false, "Timed out. Check your connection and try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncOutcome(false, describe(e))
        }
        val quiet = auto && outcome.ok && outcome.message.endsWith("up to date.")
        _state.update { it.copy(examsBusy = false, examsMessage = if (quiet) it.examsMessage else outcome.message) }
        outcome
    }

    suspend fun syncStudents(auto: Boolean = false): SyncOutcome = studentLock.withLock {
        val user = auth.current() ?: return@withLock SyncOutcome(false, "Sign in first.")
        if (!user.isGoogle) return@withLock SyncOutcome(false, "Sign in with Google to use Google Sheets.")
        val sheetId = store.settings.first().sheetId
        if (sheetId.isBlank()) return@withLock SyncOutcome(false, "Choose a sheet first.")
        _state.update { it.copy(studentsBusy = true) }
        val outcome = try {
            when (val t = authorizer.requestToken(user.email)) {
                is TokenResult.Failed -> SyncOutcome(false, t.message)
                is TokenResult.NeedsConsent -> SyncOutcome(
                    false, "Google Sheets needs your permission. Open Cloud sync and tap Allow Google Sheets.", t.intent,
                )
                is TokenResult.Token -> {
                    val r = withTimeout(90_000) { studentSync.sync(t.value, sheetId) }
                    store.markStudentSync()
                    lastStudentFingerprint = studentSync.localFingerprint()
                    val parts = listOfNotNull(
                        r.toSheet.takeIf { it > 0 }?.let { "$it sent to the sheet" },
                        r.fromSheet.takeIf { it > 0 }?.let { "$it brought in from the sheet" },
                        r.removedFromSheet.takeIf { it > 0 }?.let { "$it removed from the sheet" },
                    )
                    SyncOutcome(
                        true,
                        if (parts.isEmpty()) "Students are up to date (${r.total})."
                        else "Students synced: ${parts.joinToString(", ")}. ${r.total} in total.",
                    )
                }
            }
        } catch (e: TimeoutCancellationException) {
            SyncOutcome(false, "Timed out. Check your connection and try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncOutcome(false, describe(e))
        }
        val quiet = auto && outcome.ok && outcome.message.startsWith("Students are up to date")
        _state.update { it.copy(studentsBusy = false, studentsMessage = if (quiet) it.studentsMessage else outcome.message) }
        outcome
    }

    /** One-time approval screen for Sheets. Returns a result with [SyncOutcome.consent] when Google wants to ask. */
    suspend fun requestSheetsAccess(): SyncOutcome {
        val user = auth.current() ?: return SyncOutcome(false, "Sign in first.")
        if (!user.isGoogle) return SyncOutcome(false, "Sign in with Google to use Google Sheets.")
        return when (val t = authorizer.requestToken(user.email)) {
            is TokenResult.Failed -> SyncOutcome(false, t.message)
            is TokenResult.NeedsConsent -> SyncOutcome(false, "", t.intent)
            is TokenResult.Token -> SyncOutcome(true, "Google Sheets is allowed.")
        }
    }

    fun describe(e: Throwable): String = when {
        e is UnknownHostException || e is ConnectException || e is SocketTimeoutException -> "No internet connection."
        e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.UNAVAILABLE -> "No internet connection."
        e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "The cloud refused access. Turn on Firestore and set its rules (see the setup notes)."
        e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
            "Firestore isn't set up for this project yet (see the setup notes)."
        e is IOException -> e.message ?: "Couldn't reach Google."
        else -> e.message ?: "Sync failed."
    }
}
