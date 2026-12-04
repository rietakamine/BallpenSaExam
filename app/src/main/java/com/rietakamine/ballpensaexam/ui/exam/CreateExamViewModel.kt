package com.rietakamine.ballpensaexam.ui.exam

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.UNSORTED_ID
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.omr.template.CustomSheetSettings
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreateExamUiState(
    val name: String = "",
    val template: TemplateType = TemplateType.ZIPGRADE,
    val questionCountText: String = TemplateType.ZIPGRADE.maxQuestions.toString(),
    /** Only used when [template] is CUSTOM. */
    val custom: CustomSheetSettings = CustomSheetSettings(),
) {
    val questionCount: Int? get() = questionCountText.toIntOrNull()
    val isValid: Boolean
        get() = name.isNotBlank() && questionCount?.let { it in 1..template.maxQuestions } == true
}

class CreateExamViewModel(
    savedState: SavedStateHandle,
    private val repo: ExamRepository,
) : ViewModel() {
    /** The subject this exam is created inside. Null when opened from Unsorted. */
    private val subjectId: Long? = (savedState.get<Long>(Routes.ARG_SUBJECT_ID))?.takeIf { it != UNSORTED_ID }

    private val _state = MutableStateFlow(CreateExamUiState())
    val state: StateFlow<CreateExamUiState> = _state.asStateFlow()

    fun onNameChange(value: String) = _state.update { it.copy(name = value) }

    fun onTemplateChange(template: TemplateType) = _state.update {
        // A custom sheet is sized to the exam, so start from a typical quiz instead of the 100 limit.
        val count = if (template == TemplateType.CUSTOM) 20 else template.maxQuestions
        it.copy(template = template, questionCountText = count.toString())
    }

    fun onCustomChange(settings: CustomSheetSettings) = _state.update { it.copy(custom = settings) }

    fun onQuestionCountChange(value: String) {
        if (value.all(Char::isDigit) && value.length <= 3) _state.update { it.copy(questionCountText = value) }
    }

    fun create(onCreated: (Long) -> Unit) {
        val s = _state.value
        val count = s.questionCount ?: return
        if (!s.isValid) return
        val custom = s.custom.takeIf { s.template == TemplateType.CUSTOM }
        viewModelScope.launch {
            val id = repo.createExam(
                ExamEntity(
                    name = s.name.trim(),
                    template = s.template,
                    questionCount = count,
                    subjectId = subjectId,
                    customChoices = custom?.choices,
                    customIdDigits = custom?.idDigits,
                    customIdMinDigits = custom?.idMinDigits,
                    customKeyVersions = custom?.keyVersions,
                    customRowsPerBlock = custom?.rowsPerBlock,
                ),
            )
            onCreated(id)
        }
    }
}