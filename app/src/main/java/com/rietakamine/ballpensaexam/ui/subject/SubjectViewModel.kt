package com.rietakamine.ballpensaexam.ui.subject

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.entity.SubjectEntity
import com.rietakamine.ballpensaexam.data.local.relation.ExamListItem
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.SubjectRepository
import com.rietakamine.ballpensaexam.data.repository.UNSORTED_ID
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SubjectViewModel(
    savedState: SavedStateHandle,
    private val subjectRepo: SubjectRepository,
    examRepo: ExamRepository,
) : ViewModel() {
    val subjectId: Long = checkNotNull(savedState[Routes.ARG_SUBJECT_ID])
    val isUnsorted: Boolean = subjectId == UNSORTED_ID

    /** Null for Unsorted, and briefly while loading. */
    val subject: StateFlow<SubjectEntity?> =
        (if (isUnsorted) flowOf(null) else subjectRepo.observeSubject(subjectId))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null until the first query returns, so the empty message doesn't flash on open. */
    val exams: StateFlow<List<ExamListItem>?> = examRepo.observeExamsIn(subjectId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** [onDone] gets false when the name is blank or used by another subject. */
    fun rename(name: String, onDone: (Boolean) -> Unit) {
        val current = subject.value ?: return
        viewModelScope.launch { onDone(subjectRepo.rename(current, name)) }
    }

    /** The subject's exams are kept; they move to Unsorted. */
    fun delete(onDone: () -> Unit) {
        val current = subject.value ?: return
        viewModelScope.launch {
            subjectRepo.delete(current)
            onDone()
        }
    }
}
