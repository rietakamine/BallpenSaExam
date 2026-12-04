package com.rietakamine.ballpensaexam.ui.keys

import com.rietakamine.ballpensaexam.data.local.entity.choiceCount
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.KeyRepository
import com.rietakamine.ballpensaexam.domain.QuestionSet
import com.rietakamine.ballpensaexam.domain.key.KeyParser
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.QuestionPoints
import com.rietakamine.ballpensaexam.domain.model.formatPoints
import com.rietakamine.ballpensaexam.domain.model.toPointsOrNull
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PointKind(val label: String, val short: String, val defaultText: String, val allowNegative: Boolean) {
    CORRECT("Correct answer points", "Correct", QuestionPoints.DEFAULT_CORRECT.formatPoints(), false),
    OTHER("Other answer points", "Other answer", "0", true),
    ATTEMPT("Attempted points", "Attempted", "0", false),
}

data class KeyEditorUiState(
    val loading: Boolean = true,
    val keySetName: String = "",
    val choiceCount: Int = 4,
    /** Index 0 = question 1. Bit 0 = A. 0 = not set. */
    val masks: List<Int> = emptyList(),
    /** What was typed per question. Blank = default (correct 1, other 0, attempted 0). */
    val correctTexts: List<String> = emptyList(),
    val otherTexts: List<String> = emptyList(),
    val attemptTexts: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val dirty: Boolean = false,
    /** One-off line for a snackbar (e.g. after a key sheet is applied). */
    val notice: String? = null,
) {
    val answeredCount: Int get() = masks.count { it != 0 }
    val isComplete: Boolean get() = masks.isNotEmpty() && answeredCount == masks.size

    fun correctOf(i: Int): Double? = correctTexts.getOrNull(i)?.toPointsOrNull()?.takeIf { it >= 0 }
    fun otherOf(i: Int): Double? = otherTexts.getOrNull(i)?.toPointsOrNull()
    fun attemptOf(i: Int): Double? = attemptTexts.getOrNull(i)?.toPointsOrNull()?.takeIf { it >= 0 }

    fun invalidCorrect(i: Int) = correctTexts[i].isNotBlank() && correctOf(i) == null
    fun invalidExtras(i: Int) =
        (otherTexts[i].isNotBlank() && otherOf(i) == null) || (attemptTexts[i].isNotBlank() && attemptOf(i) == null)

    val customCount: Int
        get() = masks.indices.count { correctTexts[it].isNotBlank() || otherTexts[it].isNotBlank() || attemptTexts[it].isNotBlank() }

    /** Best possible total: each question's best outcome plus its attempted bonus. */
    val totalPoints: Double
        get() = masks.indices.sumOf { i ->
            maxOf(correctOf(i) ?: QuestionPoints.DEFAULT_CORRECT, otherOf(i) ?: 0.0, 0.0) + (attemptOf(i) ?: 0.0)
        }
}

class KeyEditorViewModel(
    savedState: SavedStateHandle,
    private val examRepo: ExamRepository,
    private val keyRepo: KeyRepository,
    private val grading: GradingService,
) : ViewModel() {
    private val examId: Long = checkNotNull(savedState[Routes.ARG_EXAM_ID])
    private val keySetId: Long = checkNotNull(savedState[Routes.ARG_KEYSET_ID])

    private val _state = MutableStateFlow(KeyEditorUiState())
    val state: StateFlow<KeyEditorUiState> = _state.asStateFlow()

    companion object {
        /** Set by the key-sheet scanner on this screen's SavedStateHandle. */
        const val SCANNED_MASKS = "scanned_masks"
    }

    init {
        viewModelScope.launch {
            val exam = examRepo.getExam(examId) ?: return@launch
            val keySet = keyRepo.getKeySets(examId).firstOrNull { it.id == keySetId } ?: return@launch
            val key = keyRepo.getKey(keySetId, exam.questionCount)
            fun texts(values: List<Double?>) = values.map { it?.formatPoints().orEmpty() }
            _state.value = KeyEditorUiState(
                loading = false,
                keySetName = keySet.name,
                choiceCount = exam.choiceCount,
                masks = key.masks,
                correctTexts = texts(key.points),
                otherTexts = texts(key.otherPoints),
                attemptTexts = texts(key.attemptPoints),
            )
        }
        viewModelScope.launch {
            ScannedKeyHandoff.pending.filterNotNull().collect { item ->
                if (item.examId != examId) return@collect
                _state.first { !it.loading }          // the key may still be loading when the scan returns
                applyScanned(item.masks)
                ScannedKeyHandoff.consume(item)
            }
        }
    }

    private fun edit(block: (KeyEditorUiState) -> KeyEditorUiState) =
        _state.update { block(it).copy(dirty = true, errors = emptyList()) }

    private fun List<String>.with(i: Int, v: String) = toMutableList().also { it[i] = v }

    /** Selecting two letters on one question means either answer is accepted. */
    fun toggle(questionIndex: Int, choice: Int) = edit { s ->
        val masks = s.masks.toMutableList()
        masks[questionIndex] = masks[questionIndex] xor (1 shl choice)
        s.copy(masks = masks)
    }

    /** The box beside the letters: points for a correct answer. */
    fun setCorrectPoints(questionIndex: Int, text: String) = edit { s ->
        s.copy(correctTexts = s.correctTexts.with(questionIndex, text))
    }

    private fun validate(kind: PointKind, text: String): String? {
        if (text.isBlank()) return null
        val v = text.toPointsOrNull() ?: return "${kind.label} must be a number like 2 or 0.5."
        if (v < 0 && !kind.allowNegative) return "${kind.label} can't be negative."
        return null
    }

    private fun normalise(text: String) = text.toPointsOrNull()?.formatPoints().orEmpty()

    /** All three values for one question. Returns an error message, or null when applied. */
    fun setQuestionPoints(i: Int, correct: String, other: String, attempt: String): String? {
        validate(PointKind.CORRECT, correct)?.let { return it }
        validate(PointKind.OTHER, other)?.let { return it }
        validate(PointKind.ATTEMPT, attempt)?.let { return it }
        edit { s ->
            s.copy(
                correctTexts = s.correctTexts.with(i, normalise(correct)),
                otherTexts = s.otherTexts.with(i, normalise(other)),
                attemptTexts = s.attemptTexts.with(i, normalise(attempt)),
            )
        }
        return null
    }

    /**
     * Sets one kind of points for [spec] ("1-10, 15"; blank = every question).
     * A blank [pointsText] resets those questions to the default. Returns an error, or null.
     */
    fun applyPoints(kind: PointKind, pointsText: String, spec: String): String? {
        validate(kind, pointsText)?.let { return it }
        val s = _state.value
        val targets: Set<Int> =
            if (spec.isBlank()) s.masks.indices.toSet()
            else QuestionSet.parse(spec, s.masks.size).fold(
                onSuccess = { qs -> qs.map { it - 1 }.toSet() },
                onFailure = { return it.message ?: "Can't read the question list." },
            )
        val text = normalise(pointsText)
        fun List<String>.apply(): List<String> = mapIndexed { i, old -> if (i in targets) text else old }
        edit { st ->
            when (kind) {
                PointKind.CORRECT -> st.copy(correctTexts = st.correctTexts.apply())
                PointKind.OTHER -> st.copy(otherTexts = st.otherTexts.apply())
                PointKind.ATTEMPT -> st.copy(attemptTexts = st.attemptTexts.apply())
            }
        }
        return null
    }

    /** Puts a scanned key sheet into the editor, padded or trimmed to this exam's question count. */
    private fun applyScanned(scanned: List<Int>) {
        val n = _state.value.masks.size
        if (n == 0) return
        val fitted = List(n) { scanned.getOrElse(it) { 0 } }
        val read = fitted.count { it != 0 }
        _state.update { s ->
            s.copy(
                masks = fitted,
                dirty = true,
                errors = emptyList(),
                notice = "Key sheet applied: $read of $n answers. Tap Save key to keep it.",
            )
        }
    }

    fun noticeShown() = _state.update { it.copy(notice = null) }

    /** [masks] must come from a valid parse. [points] entries that are null keep what's there. */
    fun applyImport(masks: List<Int>, points: List<Double?>) = edit { s ->
        if (masks.size != s.masks.size) s
        else s.copy(
            masks = masks,
            correctTexts = s.correctTexts.mapIndexed { i, old -> points.getOrNull(i)?.formatPoints() ?: old },
        )
    }

    /** Extra (other / attempted) points aren't part of the text format. */
    fun asText(): String {
        val s = _state.value
        return KeyParser.format(s.masks, s.masks.indices.map { s.correctOf(it) })
    }

    fun save(onDone: () -> Unit) {
        val s = _state.value
        val bad = s.masks.indices.filter { s.invalidCorrect(it) || s.invalidExtras(it) }
        if (bad.isNotEmpty()) {
            _state.update {
                it.copy(errors = listOf("Points must be numbers like 2 or 0.5 (check Q${QuestionSet.format(bad.map { q -> q + 1 })})."))
            }
            return
        }
        val key = AnswerKey(
            masks = s.masks,
            points = s.masks.indices.map { s.correctOf(it) },
            otherPoints = s.masks.indices.map { s.otherOf(it) },
            attemptPoints = s.masks.indices.map { s.attemptOf(it) },
        )
        viewModelScope.launch {
            keyRepo.saveKey(keySetId, key)
            grading.regrade(examId)
            onDone()
        }
    }
}