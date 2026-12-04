package com.rietakamine.ballpensaexam.ui.scanner

import android.graphics.Bitmap
import android.net.Uri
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
import com.rietakamine.ballpensaexam.omr.ShadedMarks
import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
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
    val shaded: ShadedMarks,
    val template: TemplateType,
    /** What this sheet was read against (differs per exam for CUSTOM sheets). */
    val spec: TemplateSpec,
    val questionCount: Int,
)

/** OFF = no flash. ON = flash fires when the photo is taken. STEADY = torch stays lit. */
enum class FlashMode { OFF, ON, STEADY }

data class ScannerUiState(
    val template: TemplateType? = null,
    /** The exam's sheet, for live detection and reading. Null until the exam has loaded. */
    val spec: TemplateSpec? = null,
    /** "Key Version" bubbles printed on this exam's sheet (0 = none). */
    val keyVersionChoices: Int = 0,
    val examName: String = "",
    val ready: Boolean = false,
    val locked: Boolean = false,
    val busy: Boolean = false,
    val autoCapture: Boolean = true,
    /** White dots on every black square the camera sees. */
    val showDots: Boolean = true,
    /** Green outline (and corner dots) around the sheet the app has locked onto. Off unless turned on. */
    val showLines: Boolean = false,
    val scannedCount: Int = 0,
    val message: String? = null,
    val keySets: List<KeySetInfo> = emptyList(),
    val activeKeySetId: Long? = null,
    val result: ScanResultUi? = null,
    val holdProgress: Float = 0f,
    val holdMillis: Long = 1_000L,
    val flashMode: FlashMode = FlashMode.OFF,
    /** (done, total) while uploaded images are being read, else null. */
    val importProgress: Pair<Int, Int>? = null,
    /** Sheets currently waiting in the review queue (drops when review is cleared). */
    val stagedCount: Int = 0,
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
            scanRepo.observeStaged(examId).collect { staged ->
                _state.update { it.copy(stagedCount = staged.size) }
            }
        }
        viewModelScope.launch {
            val loaded = grading.loadSetup(examId) ?: return@launch
            setup = loaded
            _state.update {
                it.copy(
                    template = loaded.template,
                    spec = loaded.spec,
                    keyVersionChoices = loaded.keyVersionChoices,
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
    fun setShowDots(enabled: Boolean) = _state.update { it.copy(showDots = enabled) }
    fun setShowLines(enabled: Boolean) = _state.update { it.copy(showLines = enabled) }
    fun setFlashMode(mode: FlashMode) = _state.update { it.copy(flashMode = mode) }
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
        viewModelScope.launch {
            val ui = processBitmap(bitmap)
            if (ui == null) {
                fail("Couldn't see all 4 corner squares. Try again.")
            } else {
                _state.update {
                    it.copy(busy = false, message = null, scannedCount = it.scannedCount + 1, result = ui)
                }
            }
        }
    }

    /**
     * Scans images picked from the device instead of the camera. [decode] turns a Uri into an
     * upright bitmap (or null if it can't be read). One image opens the usual result sheet;
     * several are saved straight to the review queue with a summary message.
     */
    fun onImagesPicked(uris: List<Uri>, decode: suspend (Uri) -> Bitmap?) {
        val s = _state.value
        if (uris.isEmpty() || s.busy || !s.ready || s.result != null) return
        _state.update { it.copy(busy = true, holdProgress = 0f, message = null) }
        viewModelScope.launch {
            var ok = 0
            var notFound = 0
            var unreadable = 0
            var last: ScanResultUi? = null
            uris.forEachIndexed { i, uri ->
                _state.update { it.copy(importProgress = (i + 1) to uris.size) }
                val bitmap = decode(uri)
                if (bitmap == null) {
                    unreadable++
                } else {
                    val ui = processBitmap(bitmap)
                    if (ui == null) notFound++ else { ok++; last = ui }
                }
            }
            val single = uris.size == 1 && last != null
            val message = when {
                single -> null
                uris.size == 1 ->
                    if (unreadable > 0) "Couldn't open that image." else "Couldn't see all 4 corner squares in that image."
                else -> buildString {
                    append("Imported $ok of ${uris.size}.")
                    if (notFound > 0) append(" $notFound had no readable sheet.")
                    if (unreadable > 0) append(" $unreadable couldn't be opened.")
                }
            }
            _state.update {
                it.copy(
                    busy = false,
                    importProgress = null,
                    scannedCount = it.scannedCount + ok,
                    result = if (single) last else null,
                    message = message,
                )
            }
        }
    }

    /** Runs OMR on [bitmap] (recycled here) and saves the scan. Returns null if no sheet was found. */
    private suspend fun processBitmap(bitmap: Bitmap): ScanResultUi? {
        val s = setup ?: run { bitmap.recycle(); return null }
        val outcome = withContext(Dispatchers.Default) {
            val frame = Mat()
            try {
                Utils.bitmapToMat(bitmap, frame)
                engine.process(frame, s.spec, s.questionCount)
            } finally {
                frame.release()
                bitmap.recycle()
            }
        }
        return when (outcome) {
            OmrOutcome.SheetNotFound -> null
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
                ScanResultUi(
                    scan = scan,
                    report = s.report(scan.answers, keySetId),
                    studentName = scan.studentId?.let { studentRepo.findByStudentId(it)?.name },
                    keySetName = s.keySets.firstOrNull { it.id == keySetId }?.name.orEmpty(),
                    key = s.key(keySetId),
                    grid = r.grid,
                    shaded = r.shaded,
                    template = s.template,
                    spec = s.spec,
                    questionCount = s.questionCount,
                )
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