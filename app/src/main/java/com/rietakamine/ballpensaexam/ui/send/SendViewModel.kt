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

enum class SendFilter(val label: String) {
    ALL("All"), READY("Ready"), SENT("Sent"), FAILED("Failed"), BLOCKED("Can't send"),
}

enum class SendSort(val label: String) {
    RANK_BEST("Rank: highest first"),
    RANK_WORST("Rank: lowest first"),
    NAME("Name A–Z"),
    STUDENT_ID("Student ID"),
    LATEST("Latest scanned"),
}

data class SendRow(
    val item: ScanWithStudent,
    val status: RowStatus,
    val error: String? = null,
    val sendingNow: Boolean = false,
    /** 1 = best. Equal scores share a rank. Always among ALL verified scans, whatever the filter. */
    val rank: Int = 0,
    val percent: Double = 0.0,
    /** Account that sent it in this session. Not stored. */
    val sentVia: String? = null,
) {
    val canResend: Boolean get() = status == RowStatus.SENT && item.student?.email?.isNotBlank() == true
}

private data class RunState(
    val sending: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val currentId: Long? = null,
    val message: String? = null,
)

private data class LocalState(
    val errors: Map<Long, String> = emptyMap(),
    val sentVia: Map<Long, String> = emptyMap(),
    val filter: SendFilter = SendFilter.ALL,
    val sort: SendSort = SendSort.RANK_BEST,
    val query: String = "",
)

data class SendUiState(
    /** Rows after filter, search and sort. */
    val rows: List<SendRow> = emptyList(),
    val totalCount: Int = 0,
    val filterCounts: Map<SendFilter, Int> = emptyMap(),
    val filter: SendFilter = SendFilter.ALL,
    val sort: SendSort = SendSort.RANK_BEST,
    val query: String = "",
    val mailConfigured: Boolean = true,
    val accountCount: Int = 0,
    val sending: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val message: String? = null,
) {
    /** Of the rows currently shown. */
    val readyCount: Int get() = rows.count { it.status == RowStatus.READY }
    val resendableCount: Int get() = rows.count { it.canResend }
    fun countOf(f: SendFilter) = filterCounts[f] ?: 0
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

    private val local = MutableStateFlow(LocalState())
    private val run = MutableStateFlow(RunState())

    val state: StateFlow<SendUiState> = combine(
        scanRepo.observeVerified(examId),
        local,
        run,
        settingsStore.settings,
    ) { verified, loc, run, settings ->
        val percents = verified.associate { it.scan.id to percentOf(it) }
        val all = verified.map { item ->
            val pct = percents.getValue(item.scan.id)
            SendRow(
                item = item,
                status = statusOf(item),
                error = loc.errors[item.scan.id],
                sendingNow = run.currentId == item.scan.id,
                rank = 1 + percents.values.count { it > pct },
                percent = pct,
                sentVia = loc.sentVia[item.scan.id],
            )
        }
        val q = loc.query.trim().lowercase()
        val shown = all
            .filter { matches(it, loc.filter) }
            .filter {
                q.isEmpty() ||
                    (it.item.student?.name?.lowercase()?.contains(q) == true) ||
                    (it.item.scan.studentId?.lowercase()?.contains(q) == true) ||
                    (it.item.student?.email?.lowercase()?.contains(q) == true)
            }
            .sortedWith(comparatorFor(loc.sort))
        SendUiState(
            rows = shown,
            totalCount = all.size,
            filterCounts = SendFilter.entries.associateWith { f -> all.count { matches(it, f) } },
            filter = loc.filter,
            sort = loc.sort,
            query = loc.query,
            mailConfigured = settings.isConfigured,
            accountCount = settings.usableAccounts.size,
            sending = run.sending,
            done = run.done,
            total = run.total,
            message = run.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SendUiState())

    private fun percentOf(item: ScanWithStudent): Double {
        val s = item.scan
        val p = if (s.maxScore > 0) s.score * 100.0 / s.maxScore else 0.0
        return Math.round(p * 10_000.0) / 10_000.0 // avoids float noise splitting equal scores
    }

    private fun matches(row: SendRow, f: SendFilter) = when (f) {
        SendFilter.ALL -> true
        SendFilter.READY -> row.status == RowStatus.READY
        SendFilter.SENT -> row.status == RowStatus.SENT
        SendFilter.FAILED -> row.error != null
        SendFilter.BLOCKED -> row.status == RowStatus.NO_STUDENT || row.status == RowStatus.NO_EMAIL
    }

    private fun comparatorFor(sort: SendSort): Comparator<SendRow> {
        val byName = compareBy<SendRow> { it.item.student?.name?.lowercase() ?: "\uFFFF" }
        return when (sort) {
            SendSort.RANK_BEST -> compareBy<SendRow> { it.rank }.then(byName)
            SendSort.RANK_WORST -> compareByDescending<SendRow> { it.rank }.then(byName)
            SendSort.NAME -> byName
            SendSort.STUDENT_ID -> compareBy<SendRow> { it.item.scan.studentId ?: "\uFFFF" }
            SendSort.LATEST -> compareByDescending { it.item.scan.createdAt }
        }
    }

    fun setFilter(f: SendFilter) = local.update { it.copy(filter = f) }
    fun setSort(s: SendSort) = local.update { it.copy(sort = s) }
    fun setQuery(q: String) = local.update { it.copy(query = q) }

    private fun statusOf(item: ScanWithStudent) = when {
        item.scan.emailedAt != null -> RowStatus.SENT
        item.student == null -> RowStatus.NO_STUDENT
        item.student.email.isBlank() -> RowStatus.NO_EMAIL
        else -> RowStatus.READY
    }

    /** Sends every shown READY row. Run it again to retry the ones that failed. */
    fun sendAll() = dispatch(state.value.rows.filter { it.status == RowStatus.READY })

    /** Sends one already-sent row again (e.g. it landed in spam). Leaves from a different account if possible. */
    fun resend(scanId: Long) = dispatch(state.value.rows.filter { it.item.scan.id == scanId && it.canResend })

    /** Sends every shown, already-sent row again. */
    fun resendAllShown() = dispatch(state.value.rows.filter { it.canResend })

    private fun dispatch(pending: List<SendRow>) {
        if (run.value.sending || pending.isEmpty()) return

        viewModelScope.launch {
            val settings = settingsStore.settings.first()
            val exam = examRepo.getExam(examId)
            if (!settings.isConfigured || exam == null) {
                run.value = RunState(message = "Set up your email first.")
                return@launch
            }
            val setup = grading.loadSetup(examId) ?: return@launch

            val ids = pending.map { it.item.scan.id }.toSet()
            local.update { it.copy(errors = it.errors - ids) }
            run.value = RunState(sending = true, total = pending.size)
            mailer.resetBlocked()

            var sent = 0
            var stop: String? = null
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
                    avoid = local.value.sentVia[scan.id],
                )
                when (result) {
                    is MailResult.Sent -> {
                        scanRepo.markEmailed(scan.id)
                        local.update { it.copy(sentVia = it.sentVia + (scan.id to result.from)) }
                        sent++
                    }
                    MailResult.AuthFailed -> {
                        local.update { it.copy(errors = it.errors + (scan.id to "Login rejected")) }
                        stop = "Gmail rejected the login on all accounts. Check Email settings, then retry."
                    }
                    MailResult.RateLimited -> {
                        local.update { it.copy(errors = it.errors + (scan.id to "Sending limit reached")) }
                        stop = "All accounts hit their sending limit. Add another account or retry later."
                    }
                    is MailResult.Failed -> local.update { it.copy(errors = it.errors + (scan.id to result.reason)) }
                }
                run.update { it.copy(done = index + 1) }
                if (stop != null) break
                delay(400) // be gentle with Gmail
            }

            run.value = RunState(
                message = stop ?: when (sent) {
                    pending.size -> "Sent $sent email(s)."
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