package com.rietakamine.ballpensaexam.ui.send

import com.rietakamine.ballpensaexam.data.local.entity.sheetSpec
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity
import com.rietakamine.ballpensaexam.data.local.entity.ScanEntity
import com.rietakamine.ballpensaexam.data.local.relation.ScanWithStudent
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.ScanRepository
import com.rietakamine.ballpensaexam.data.settings.MailSettingsStore
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.mail.MailAttachment
import com.rietakamine.ballpensaexam.mail.MailResult
import com.rietakamine.ballpensaexam.mail.MarkedSheetRenderer
import com.rietakamine.ballpensaexam.mail.ResultMailer
import com.rietakamine.ballpensaexam.mail.ResultMessage
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class RowStatus { READY, SENT, NO_STUDENT, NO_EMAIL }

data class SendRow(
    val item: ScanWithStudent,
    val status: RowStatus,
    val error: String? = null,
    val sendingNow: Boolean = false,
)

private data class RunState(
    val sending: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val currentId: Long? = null,
    val message: String? = null,
)

data class SendUiState(
    val rows: List<SendRow> = emptyList(),
    val mailConfigured: Boolean = true,
    val sending: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val message: String? = null,
) {
    val readyCount: Int get() = rows.count { it.status == RowStatus.READY }
    val sentCount: Int get() = rows.count { it.status == RowStatus.SENT }
    val blockedCount: Int get() = rows.count { it.status == RowStatus.NO_STUDENT || it.status == RowStatus.NO_EMAIL }
}

class SendViewModel(
    savedState: SavedStateHandle,
    private val examRepo: ExamRepository,
    private val scanRepo: ScanRepository,
    private val settingsStore: MailSettingsStore,
    private val mailer: ResultMailer,
    private val renderer: MarkedSheetRenderer,
    private val grading: GradingService,
) : ViewModel() {

    private val examId: Long = checkNotNull(savedState[Routes.ARG_EXAM_ID])

    private val errors = MutableStateFlow<Map<Long, String>>(emptyMap())
    private val run = MutableStateFlow(RunState())

    val state: StateFlow<SendUiState> = combine(
        scanRepo.observeVerified(examId),
        errors,
        run,
        settingsStore.settings.map { it.isConfigured },
    ) { verified, errs, run, configured ->
        SendUiState(
            rows = verified.map { item ->
                SendRow(
                    item = item,
                    status = statusOf(item),
                    error = errs[item.scan.id],
                    sendingNow = run.currentId == item.scan.id,
                )
            },
            mailConfigured = configured,
            sending = run.sending,
            done = run.done,
            total = run.total,
            message = run.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SendUiState())

    private fun statusOf(item: ScanWithStudent) = when {
        item.scan.emailedAt != null -> RowStatus.SENT
        item.student == null -> RowStatus.NO_STUDENT
        item.student.email.isBlank() -> RowStatus.NO_EMAIL
        else -> RowStatus.READY
    }

    /** Sends every READY row. Run it again to retry the ones that failed. */
    fun sendAll() {
        if (run.value.sending) return
        val pending = state.value.rows.filter { it.status == RowStatus.READY }
        if (pending.isEmpty()) return

        viewModelScope.launch {
            val settings = settingsStore.settings.first()
            val exam = examRepo.getExam(examId)
            if (!settings.isConfigured || exam == null) {
                run.value = RunState(message = "Set up your email first.")
                return@launch
            }
            val setup = grading.loadSetup(examId) ?: return@launch

            errors.update { it - pending.map { r -> r.item.scan.id }.toSet() }
            run.value = RunState(sending = true, total = pending.size)

            var sent = 0
            var stoppedForAuth = false
            for ((index, row) in pending.withIndex()) {
                val scan = row.item.scan
                val student = row.item.student ?: continue
                run.update { it.copy(currentId = scan.id) }
                val key = setup.key(scan.keySetId)
                val attachment = if (settings.attachMarkedSheet) renderAttachment(exam, scan, student.name, key) else null

                val result = mailer.send(
                    settings = settings,
                    to = student.email,
                    subject = ResultMessage.subject(exam.name),
                    body = ResultMessage.body(
                        studentName = student.name, examName = exam.name,
                        report = setup.report(scan.answers, scan.keySetId),
                        answers = scan.answers, key = key,
                        includeBreakdown = settings.includeBreakdown,
                        senderName = settings.senderName,
                    ),
                    attachment = attachment,
                )
                when (result) {
                    MailResult.Sent -> { scanRepo.markEmailed(scan.id); sent++ }
                    MailResult.AuthFailed -> {
                        errors.update { it + (scan.id to "Login rejected") }
                        stoppedForAuth = true
                    }
                    is MailResult.Failed -> errors.update { it + (scan.id to result.reason) }
                }
                run.update { it.copy(done = index + 1) }
                if (stoppedForAuth) break
                delay(400) // be gentle with Gmail
            }

            run.value = RunState(
                message = when {
                    stoppedForAuth -> "Gmail rejected the login. Check Email settings, then retry."
                    sent == pending.size -> "Sent $sent email(s)."
                    else -> "Sent $sent of ${pending.size}. Tap retry for the rest."
                },
            )
        }
    }

    private suspend fun renderAttachment(
        exam: ExamEntity, scan: ScanEntity, studentName: String, key: AnswerKey,
    ): MailAttachment? = withContext(Dispatchers.Default) {
        runCatching {
            renderer.render(scan.imagePath, exam.sheetSpec(), exam.questionCount, scan.answers, key, scan.studentId)
        }.getOrNull()?.let { bytes ->
            val safe = studentName.filter { it.isLetterOrDigit() }.ifEmpty { "sheet" }
            MailAttachment("${safe}_marked_sheet.jpg", "image/jpeg", bytes)
        }
    }

    fun messageShown() = run.update { it.copy(message = null) }
}