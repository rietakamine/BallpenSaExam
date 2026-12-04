package com.rietakamine.ballpensaexam.ui.scanner

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.entity.ScanEntity
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.ScanRepository
import com.rietakamine.ballpensaexam.data.repository.StudentRepository
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.KeySetInfo
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.domain.scoring.GradingSetup
import com.rietakamine.ballpensaexam.domain.scoring.ScoreReport
import com.rietakamine.ballpensaexam.omr.OmrEngine
import com.rietakamine.ballpensaexam.omr.OmrOutcome
import com.rietakamine.ballpensaexam.omr.ResolvedGrid
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
import org.opencv.core.Mat

/** Everything the post-scan sheet shows. The scan itself is already saved in the review queue. */
data class ScanResultUi(
    val scan: ScanEntity,
    val report: ScoreReport,
    val studentName: String?,
    val keySetName: String,
    val key: AnswerKey,
    val grid: ResolvedGrid,
    val template: TemplateType,
    val questionCount: Int,
)

data class ScannerUiState(
    val template: TemplateType? = null,
    val examName: String = "",
    val ready: Boolean = false,
    val locked: Boolean = false,
    val busy: Boolean = false,
    val autoCapture: Boolean = true,
    val scannedCount: Int = 0,
    val message: String? = null,
    val keySets: List<KeySetInfo> = emptyList(),
    val activeKeySetId: Long? = null,
    val result: ScanResultUi? = null,
    val holdProgress: Float = 0f,
    val holdMillis: Long = 1_000L,
)

class ScannerViewModel(
    savedState: SavedStateHandle,
    private val grading: GradingService,
    private val scanRepo: ScanRepository,
    private val studentRepo: StudentRepository,
    private val engine: OmrEngine,
) : ViewModel() {

    private val examId: Long = checkNotNull(savedState[Routes.ARG_EXAM_ID])
    private var setup: GradingSetup? = null
    private val trigger = AutoCapture()

    private val _state = MutableStateFlow(ScannerUiState())
    val state: StateFlow<ScannerUiState> = _state.asStateFlow()

    private val _detection = MutableStateFlow<LiveDetection?>(null)
    val detection: StateFlow<LiveDetection?> = _detection.asStateFlow()

    private val _captureRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val captureRequests: SharedFlow<Unit> = _captureRequests.asSharedFlow()

    init {
        viewModelScope.launch {
            val loaded = grading.loadSetup(examId) ?: return@launch
            setup = loaded
            _state.update {
                it.copy(
                    template = loaded.template,
                    examName = loaded.examName,
                    ready = loaded.isReady,
                    keySets = loaded.keySets,
                    activeKeySetId = loaded.defaultKeySetId,
                    message = if (loaded.isReady) null else "Finish the answer key first.",
                )
            }
        }
    }

    fun setActiveKeySet(id: Long) = _state.update { it.copy(activeKeySetId = id) }
    fun setAutoCapture(enabled: Boolean) = _state.update { it.copy(autoCapture = enabled) }
    fun messageShown() = _state.update { it.copy(message = null) }

    /** Called from the camera analysis thread. */
    fun onDetection(d: LiveDetection) {
        _detection.value = d
        val s = _state.value
        val allowed = s.autoCapture && s.ready && !s.busy && s.result == null
        val update = trigger.onFrame(d.corners, d.frameWidth, allowed)
        _state.update { it.copy(locked = d.corners != null, holdProgress = update.progress) }
        if (update.fire) requestCapture()
    }
    fun setHoldMillis(ms: Long) {
        trigger.holdMillis = ms
        _state.update { it.copy(holdMillis = ms) }
    }

    fun onShutterPressed() {
        val s = _state.value
        if (s.busy || !s.ready || s.result != null) return
        requestCapture()
    }

    private fun requestCapture() {
        trigger.fired()
        _state.update { it.copy(busy = true, holdProgress = 0f) }
        _captureRequests.tryEmit(Unit)
    }

    fun onCaptureFailed() = fail("Camera error. Try again.")

    fun onPhoto(bitmap: Bitmap) {
        val s = setup ?: return
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Default) {
                val frame = Mat()
                try {
                    Utils.bitmapToMat(bitmap, frame)
                    engine.process(frame, s.template, s.questionCount)
                } finally {
                    frame.release()
                    bitmap.recycle()
                }
            }
            when (outcome) {
                OmrOutcome.SheetNotFound -> fail("Couldn't see all 4 corner squares. Try again.")
                is OmrOutcome.Success -> {
                    val r = outcome.result
                    val choice = s.choose(r.keyVersion, _state.value.activeKeySetId)
                    val scan = scanRepo.stage(
                        setup = s,
                        examId = examId,
                        studentId = r.studentId,
                        answers = r.answers,
                        keySetId = choice.keySetId,
                        image = r.warped,
                        needsAttention = r.needsAttention || choice.versionMismatch,
                    )
                    r.warped.recycle()

                    val keySetId = scan.keySetId ?: s.defaultKeySetId
                    val result = ScanResultUi(
                        scan = scan,
                        report = s.report(scan.answers, keySetId),
                        studentName = scan.studentId?.let { studentRepo.findByStudentId(it)?.name },
                        keySetName = s.keySets.firstOrNull { it.id == keySetId }?.name.orEmpty(),
                        key = s.key(keySetId),
                        grid = r.grid,
                        template = s.template,
                        questionCount = s.questionCount,
                    )
                    _state.update {
                        it.copy(busy = false, message = null, scannedCount = it.scannedCount + 1, result = result)
                    }
                }
            }
        }
    }

    /** Keeps the scan (already in the review queue) and readies the scanner for the next sheet. */
    fun continueScanning() {
        trigger.reset()
        _state.update { it.copy(result = null) }
    }

    /** Throws this scan away, image included, and readies the scanner to shoot it again. */
    fun retake() {
        val result = _state.value.result ?: return
        viewModelScope.launch {
            scanRepo.discard(result.scan)
            trigger.reset()
            _state.update {
                it.copy(
                    result = null,
                    scannedCount = maxOf(0, it.scannedCount - 1),
                    message = "Discarded. Press the shutter to scan it again.",
                )
            }
        }
    }

    private fun fail(message: String) = _state.update { it.copy(busy = false, message = message) }
}