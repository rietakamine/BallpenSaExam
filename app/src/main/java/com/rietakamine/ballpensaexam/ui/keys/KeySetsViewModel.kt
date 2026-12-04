package com.rietakamine.ballpensaexam.ui.keys

import com.rietakamine.ballpensaexam.data.local.entity.keyVersionChoices
import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.entity.KeySetEntity
import com.rietakamine.ballpensaexam.data.local.relation.KeySetWithCount
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.KeyRepository
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.sheet.ExamSheetExporter
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class KeySetsUiState(
    val template: TemplateType? = null,
    val examName: String = "",
    /** "Key Version" bubbles printed on this exam's sheet (0 = none). */
    val keyVersionChoices: Int = 0,
    val questionCount: Int = 0,
    val keySets: List<KeySetWithCount> = emptyList(),
    val message: String? = null,
    val floorAtZero: Boolean = false,
)

class KeySetsViewModel(
    savedState: SavedStateHandle,
    private val examRepo: ExamRepository,
    private val keyRepo: KeyRepository,
    private val grading: GradingService,
) : ViewModel() {
    private val examId: Long = checkNotNull(savedState[Routes.ARG_EXAM_ID])
    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<KeySetsUiState> = combine(
        examRepo.observeExam(examId), keyRepo.observeKeySets(examId), message,
    ) { exam, sets, msg ->
        KeySetsUiState(
            template = exam?.template,
            examName = exam?.name.orEmpty(),
            keyVersionChoices = exam?.keyVersionChoices ?: 0,
            questionCount = exam?.questionCount ?: 0,
            keySets = sets,
            message = msg,
            floorAtZero = exam?.floorAtZero ?: false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), KeySetsUiState())

    private fun versionTaken(version: Int?, exceptId: Long?) =
        version != null && state.value.keySets.any {
            it.keySet.id != exceptId && it.keySet.versionIndex == version
        }

    fun add(name: String, versionIndex: Int?) {
        if (versionTaken(versionIndex, null)) { message.value = "That key version is already used."; return }
        viewModelScope.launch { keyRepo.addKeySet(examId, name, versionIndex) }
    }

    fun update(set: KeySetEntity, name: String, versionIndex: Int?) {
        if (versionTaken(versionIndex, set.id)) { message.value = "That key version is already used."; return }
        viewModelScope.launch { keyRepo.updateKeySet(set.copy(name = name.trim(), versionIndex = versionIndex)) }
    }

    /** Scans graded with the deleted key fall back to the default key. */
    fun delete(set: KeySetEntity) {
        viewModelScope.launch {
            if (keyRepo.deleteKeySet(set)) grading.regrade(examId)
            else message.value = "An exam needs at least one key."
        }
    }

    /** "Don't go below 0": the one exam-wide scoring option. */
    fun setFloor(enabled: Boolean) {
        viewModelScope.launch {
            examRepo.updateFloor(examId, enabled)
            grading.regrade(examId)
        }
    }

    /** Writes the exam's blank sheet with [keySet]'s answers filled in, as a PDF at [uri]. */
    fun exportKeySheet(context: Context, uri: Uri, keySet: KeySetEntity, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val exam = examRepo.getExam(examId) ?: error("Exam not found.")
                val key = keyRepo.getKey(keySet.id, exam.questionCount)
                withContext(Dispatchers.IO) {
                    ExamSheetExporter.writeKeyTo(
                        context.applicationContext, uri, exam, keySet.name, key.masks, keySet.versionIndex,
                    ).getOrThrow()
                }
            }
            onDone(result)
        }
    }

    fun messageShown() { message.value = null }
}