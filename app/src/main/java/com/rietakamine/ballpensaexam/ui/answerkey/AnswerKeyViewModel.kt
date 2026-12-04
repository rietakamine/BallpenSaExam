package com.rietakamine.ballpensaexam.ui.answerkey

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.KeyRepository
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AnswerKeyUiState(
    val loading: Boolean = true,
    val examName: String = "",
    val choiceCount: Int = 4,
    val choices: List<Int> = emptyList(),
    /** Per-question points, carried through so saving doesn't wipe them. */
    val points: List<Double?> = emptyList(),
) {
    val answeredCount: Int get() = choices.count { it >= 0 }
    val isComplete: Boolean get() = choices.isNotEmpty() && answeredCount == choices.size
}

class AnswerKeyViewModel(
    savedState: SavedStateHandle,
    private val examRepo: ExamRepository,
    private val keyRepo: KeyRepository,
    private val grading: GradingService,
) : ViewModel() {
    private val examId: Long = checkNotNull(savedState[Routes.ARG_EXAM_ID])
    private var keySetId: Long = 0

    private val _state = MutableStateFlow(AnswerKeyUiState())
    val state: StateFlow<AnswerKeyUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val exam = examRepo.getExam(examId) ?: return@launch
            val keySet = keyRepo.getKeySets(examId).firstOrNull() ?: return@launch
            keySetId = keySet.id
            val key = keyRepo.getKey(keySet.id, exam.questionCount)
            _state.value = AnswerKeyUiState(
                loading = false,
                examName = exam.name,
                choiceCount = exam.template.choicesPerQuestion,
                choices = key.masks.map { m -> if (m == 0) AnswerMark.BLANK else Integer.numberOfTrailingZeros(m) },
                points = key.points,
            )
        }
    }

    fun setChoice(questionIndex: Int, choice: Int) = _state.update { s ->
        s.copy(choices = s.choices.toMutableList().also { it[questionIndex] = choice })
    }

    fun save(onDone: () -> Unit) {
        val s = _state.value
        if (!s.isComplete) return
        viewModelScope.launch {
            keyRepo.saveKey(
                keySetId,
                AnswerKey(
                    masks = s.choices.map { if (it < 0) 0 else 1 shl it },
                    points = s.points,
                ),
            )
            grading.regrade(examId)
            onDone()
        }
    }
}