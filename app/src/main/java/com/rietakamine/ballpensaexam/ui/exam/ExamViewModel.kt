package com.rietakamine.ballpensaexam.ui.exam

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.export.ResultsExporter
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity
import com.rietakamine.ballpensaexam.data.local.entity.SubjectEntity
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.KeyRepository
import com.rietakamine.ballpensaexam.data.repository.ScanRepository
import com.rietakamine.ballpensaexam.data.repository.SubjectRepository
import com.rietakamine.ballpensaexam.data.repository.toAnalysisScan
import com.rietakamine.ballpensaexam.domain.analysis.ScoreStatistics
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ExamViewModel(
    savedState: SavedStateHandle,
    private val examRepo: ExamRepository,
    subjectRepo: SubjectRepository,
    keyRepo: KeyRepository,
    private val scanRepo: ScanRepository,
    private val exporter: ResultsExporter,
) : ViewModel() {
    private val examId: Long = checkNotNull(savedState[Routes.ARG_EXAM_ID])

    val exam: StateFlow<ExamEntity?> = examRepo.observeExam(examId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val subjects: StateFlow<List<SubjectEntity>> = subjectRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun moveToSubject(subjectId: Long?) {
        viewModelScope.launch { examRepo.moveToSubject(examId, subjectId) }
    }

    val keyComplete: StateFlow<Boolean> = combine(exam, keyRepo.observeKeySets(examId)) { exam, sets ->
        exam != null && sets.isNotEmpty() && sets.all { it.answeredCount == exam.questionCount }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val stagedCount: StateFlow<Int> = scanRepo.observeStaged(examId).map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val verifiedCount: StateFlow<Int> = scanRepo.observeVerified(examId).map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Mean Percentage Score of the verified scans. Null until there is one. */
    val meanPercentageScore: StateFlow<Double?> = scanRepo.observeVerified(examId)
        .map { rows -> ScoreStatistics.meanPercentage(rows.map { it.scan.toAnalysisScan() }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun exportCsv(uri: Uri, onDone: (Result<Int>) -> Unit) {
        viewModelScope.launch { onDone(exporter.export(examId, uri)) }
    }

    fun delete(onDone: () -> Unit) {
        val current = exam.value ?: return
        viewModelScope.launch {
            scanRepo.deleteImagesForExam(examId)
            examRepo.deleteExam(current)
            onDone()
        }
    }
}