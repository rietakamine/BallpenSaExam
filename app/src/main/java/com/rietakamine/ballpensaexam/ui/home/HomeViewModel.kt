package com.rietakamine.ballpensaexam.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.relation.SubjectWithStats
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.SubjectRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SubjectSort(val label: String) {
    NAME("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    NEWEST("Newest first"),
    MOST_EXAMS("Most exams"),
}

data class HomeUiState(
    val subjects: List<SubjectWithStats> = emptyList(),
    /** Exams that are in no subject. Shown as an "Unsorted" row when above zero. */
    val unsortedCount: Int = 0,
    val sort: SubjectSort = SubjectSort.NAME,
    /** False until the first query returns, so the empty message doesn't flash on open. */
    val loaded: Boolean = false,
)

class HomeViewModel(
    private val subjectRepo: SubjectRepository,
    examRepo: ExamRepository,
) : ViewModel() {
    private val sort = MutableStateFlow(SubjectSort.NAME)

    val state: StateFlow<HomeUiState> = combine(
        subjectRepo.observeSubjects(),
        examRepo.observeUnsortedCount(),
        sort,
    ) { subjects, unsorted, sort ->
        HomeUiState(subjects = subjects.sortedWith(sort.comparator()), unsortedCount = unsorted, sort = sort, loaded = true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun onSortChange(value: SubjectSort) = sort.update { value }

    /** [onDone] gets false when the name is blank or already used. */
    fun createSubject(name: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(subjectRepo.create(name) != null) }
    }
}

private fun SubjectSort.comparator(): Comparator<SubjectWithStats> {
    val byName = compareBy<SubjectWithStats, String>(String.CASE_INSENSITIVE_ORDER) { it.subject.name }
    return when (this) {
        SubjectSort.NAME -> byName
        SubjectSort.NAME_DESC -> byName.reversed()
        SubjectSort.NEWEST -> compareByDescending<SubjectWithStats> { it.subject.createdAt }.then(byName)
        SubjectSort.MOST_EXAMS -> compareByDescending<SubjectWithStats> { it.examCount }.then(byName)
    }
}