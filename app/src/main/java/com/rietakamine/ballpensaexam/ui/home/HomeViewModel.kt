package com.rietakamine.ballpensaexam.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.relation.ExamListItem
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(repo: ExamRepository) : ViewModel() {
    val exams: StateFlow<List<ExamListItem>> = repo.observeExams()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}