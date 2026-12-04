package com.rietakamine.ballpensaexam.ui.review

import android.graphics.BitmapFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity
import com.rietakamine.ballpensaexam.data.local.entity.ScanEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentEntity
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.ScanRepository
import com.rietakamine.ballpensaexam.data.repository.StudentRepository
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.domain.scoring.GradingSetup
import com.rietakamine.ballpensaexam.domain.scoring.ScoreReport
import com.rietakamine.ballpensaexam.omr.OmrEngine
import com.rietakamine.ballpensaexam.omr.ResolvedGrid
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ScanDetailUi(
    val scan: ScanEntity,
    val exam: ExamEntity,
    val setup: GradingSetup,
    /** The key this scan is graded with. */
    val key: AnswerKey,
    val report: ScoreReport,
    val student: StudentEntity?,
    val grid: ResolvedGrid,
)

class ReviewDetailViewModel(
    savedState: SavedStateHandle,
    private val examRepo: ExamRepository,
    private val scanRepo: ScanRepository,
    private val studentRepo: StudentRepository,
    private val grading: GradingService,
    private val engine: OmrEngine,
) : ViewModel() {
    private val scanId: Long = checkNotNull(savedState[Routes.ARG_SCAN_ID])

    private var gridCache: Pair<String, ResolvedGrid>? = null

    private suspend fun gridFor(scan: ScanEntity, exam: ExamEntity): ResolvedGrid? {
        gridCache?.takeIf { it.first == scan.imagePath }?.let { return it.second }
        val grid = withContext(Dispatchers.Default) {
            BitmapFactory.decodeFile(scan.imagePath)?.let { bmp ->
                try { engine.locateGrid(bmp, exam.template, exam.questionCount) } finally { bmp.recycle() }
            }
        } ?: return null
        gridCache = scan.imagePath to grid
        return grid
    }

    val ui: StateFlow<ScanDetailUi?> = scanRepo.observeScan(scanId)
        .filterNotNull()
        .mapNotNull { scan ->
            val exam = examRepo.getExam(scan.examId) ?: return@mapNotNull null
            val setup = grading.loadSetup(scan.examId) ?: return@mapNotNull null
            val grid = gridFor(scan, exam) ?: return@mapNotNull null
            val keySetId = setup.keySets.firstOrNull { it.id == scan.keySetId }?.id ?: setup.defaultKeySetId
            ScanDetailUi(
                scan = scan,
                exam = exam,
                setup = setup,
                key = setup.key(keySetId),
                report = setup.report(scan.answers, keySetId),
                student = scan.studentId?.let { studentRepo.findByStudentId(it) },
                grid = grid,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Tapping the already-selected choice clears it back to blank. */
    fun setAnswer(question: Int, choice: Int) {
        val d = ui.value ?: return
        val current = d.scan.answers.getOrNull(question - 1)
        val new = if (current == choice) AnswerMark.BLANK else choice
        viewModelScope.launch { scanRepo.correctAnswer(d.scan, question, new, d.setup) }
    }

    fun setKeySet(keySetId: Long) {
        val d = ui.value ?: return
        viewModelScope.launch { scanRepo.changeKeySet(d.scan, keySetId, d.setup) }
    }

    fun setStudentId(id: String) {
        val d = ui.value ?: return
        viewModelScope.launch { scanRepo.correctStudentId(d.scan, id) }
    }

    fun markChecked(onDone: () -> Unit) {
        val d = ui.value ?: return
        viewModelScope.launch {
            scanRepo.markChecked(d.scan)
            onDone()
        }
    }
}