package com.rietakamine.ballpensaexam.ui.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.entity.ScanEntity
import com.rietakamine.ballpensaexam.data.local.relation.ScanWithStudent
import com.rietakamine.ballpensaexam.data.repository.ScanRepository
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReviewViewModel(
    savedState: SavedStateHandle,
    private val repo: ScanRepository,
) : ViewModel() {
    private val examId: Long = checkNotNull(savedState[Routes.ARG_EXAM_ID])

    val staged: StateFlow<List<ScanWithStudent>> = repo.observeStaged(examId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun verifyAll() { viewModelScope.launch { repo.verifyAll(examId) } }
    fun discardAll() { viewModelScope.launch { repo.discardAllStaged(examId) } }
    fun discard(scan: ScanEntity) { viewModelScope.launch { repo.discard(scan) } }
}