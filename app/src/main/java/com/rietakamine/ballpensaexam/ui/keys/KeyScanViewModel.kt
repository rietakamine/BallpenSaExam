package com.rietakamine.ballpensaexam.ui.keys

import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
import com.rietakamine.ballpensaexam.data.local.entity.sheetSpec
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.omr.OmrEngine
import com.rietakamine.ballpensaexam.omr.OmrOutcome
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import com.rietakamine.ballpensaexam.ui.scanner.AutoCapture
import com.rietakamine.ballpensaexam.ui.scanner.FlashMode
import com.rietakamine.ballpensaexam.ui.scanner.LiveDetection
import com.rietakamine.ballpensaexam.domain.model.TemplateType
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

data class KeyScanPreview(val masks: List<Int>) {
    val blanks: List<Int> get() = masks.indices.filter { masks[it] == 0 }.map { it + 1 }
    val acceptingTwo: List<Int> get() = masks.indices.filter { Integer.bitCount(masks[it]) > 1 }.map { it + 1 }
}

data class KeyScanUiState(
    val template: TemplateType? = null,
    /** The exam's sheet; null until the exam has loaded. */
    val spec: TemplateSpec? = null,
    val locked: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val preview: KeyScanPreview? = null,
    val holdProgress: Float = 0f,
    val examName: String = "",
    val autoCapture: Boolean = true,
    val holdMillis: Long = 1_000L,
    val showDots: Boolean = true,
    val showLines: Boolean = false,
    val flashMode: FlashMode = FlashMode.OFF,
)

class KeyScanViewModel(
    savedState: SavedStateHandle,
    private val examRepo: ExamRepository,
    private val engine: OmrEngine,
) : ViewModel() {
    private val examId: Long = checkNotNull(savedState[Routes.ARG_EXAM_ID])
    private var exam: ExamEntity? = null
    private val trigger = AutoCapture()

    private val _state = MutableStateFlow(KeyScanUiState())
    val state: StateFlow<KeyScanUiState> = _state.asStateFlow()

    private val _detection = MutableStateFlow<LiveDetection?>(null)
    val detection: StateFlow<LiveDetection?> = _detection.asStateFlow()

    private val _captureRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val captureRequests: SharedFlow<Unit> = _captureRequests.asSharedFlow()

    init {
        viewModelScope.launch {
            val e = examRepo.getExam(examId) ?: return@launch
            exam = e
            _state.update { it.copy(template = e.template, spec = e.sheetSpec(), examName = e.name) }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
    fun setAutoCapture(enabled: Boolean) = _state.update { it.copy(autoCapture = enabled) }
    fun setShowDots(enabled: Boolean) = _state.update { it.copy(showDots = enabled) }
    fun setShowLines(enabled: Boolean) = _state.update { it.copy(showLines = enabled) }
    fun setFlashMode(mode: FlashMode) = _state.update { it.copy(flashMode = mode) }
    fun setHoldMillis(ms: Long) {
        trigger.holdMillis = ms
        _state.update { it.copy(holdMillis = ms) }
    }

    fun onDetection(d: LiveDetection) {
        _detection.value = d
        val s = _state.value
        val allowed = s.autoCapture && exam != null && !s.busy && s.preview == null
        val update = trigger.onFrame(d.corners, d.frameWidth, allowed)
        _state.update { it.copy(locked = d.corners != null, holdProgress = update.progress) }
        if (update.fire) requestCapture()
    }

    fun onShutterPressed() {
        val s = _state.value
        if (exam == null || s.busy || s.preview != null) return
        requestCapture()
    }

    private fun requestCapture() {
        trigger.fired()
        _state.update { it.copy(busy = true, holdProgress = 0f) }
        _captureRequests.tryEmit(Unit)
    }

    fun onCaptureFailed() = fail("Camera error. Try again.")

    fun onPhoto(bitmap: Bitmap) {
        viewModelScope.launch { processBitmap(bitmap, "Couldn't see all 4 corner squares. Try again.") }
    }

    /** Reads a key sheet from a picked image instead of the camera. */
    fun onImagePicked(uri: Uri, decode: suspend (Uri) -> Bitmap?) {
        val s = _state.value
        if (exam == null || s.spec == null || s.busy || s.preview != null) return
        _state.update { it.copy(busy = true, holdProgress = 0f, message = null) }
        viewModelScope.launch {
            val bitmap = decode(uri)
            if (bitmap == null) fail("Couldn't open that image.")
            else processBitmap(bitmap, "Couldn't see all 4 corner squares in that image.")
        }
    }

    /** Runs OMR on [bitmap] (recycled here) and opens the key preview. */
    private suspend fun processBitmap(bitmap: Bitmap, notFound: String) {
        val e = exam ?: run { bitmap.recycle(); return }
        val spec = _state.value.spec ?: run { bitmap.recycle(); return }
        val outcome = withContext(Dispatchers.Default) {
            val frame = Mat()
            try {
                Utils.bitmapToMat(bitmap, frame)
                engine.process(frame, spec, e.questionCount)
            } finally {
                frame.release()
                bitmap.recycle()
            }
        }
        when (outcome) {
            OmrOutcome.SheetNotFound -> fail(notFound)
            is OmrOutcome.Success -> {
                val r = outcome.result
                val masks = r.answers.mapIndexed { i, a ->
                    when {
                        a >= 0 -> AnswerKey.single(a)
                        a == AnswerMark.MULTIPLE -> r.marks.getOrElse(i) { 0 } // either answer accepted
                        else -> 0
                    }
                }
                r.warped.recycle()
                _state.update { it.copy(busy = false, message = null, preview = KeyScanPreview(masks)) }
            }
        }
    }

    fun rescan() {
        trigger.reset()
        _state.update { it.copy(preview = null) }
    }

    private fun fail(message: String) = _state.update { it.copy(busy = false, message = message) }
}