package com.rietakamine.ballpensaexam.ui.analysis

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.relation.ScanWithStudent
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.ScanRepository
import com.rietakamine.ballpensaexam.data.repository.StudentRepository
import com.rietakamine.ballpensaexam.data.repository.toAnalysisScan
import com.rietakamine.ballpensaexam.domain.analysis.ItemAnalyzer
import com.rietakamine.ballpensaexam.domain.analysis.ItemStat
import com.rietakamine.ballpensaexam.domain.analysis.ScoreStatistics
import com.rietakamine.ballpensaexam.domain.analysis.ScoreStats
import com.rietakamine.ballpensaexam.domain.analysis.SectionStat
import com.rietakamine.ballpensaexam.ui.navigation.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** Item analysis of one key set. With alternate keys (Set A/B) each set is analysed on its own. */
data class KeySetAnalysis(
    val id: Long,
    val name: String,
    val examinees: Int,
    val items: List<ItemStat>,
)

/** Which learners the analysis covers. */
sealed interface SectionFilter {
    data object All : SectionFilter
    /** [sectionId] null = learners without a section. */
    data class Only(val sectionId: Long?) : SectionFilter
}

data class AnalysisUiState(
    val loading: Boolean = true,
    val choices: Int = 5,
    val filter: SectionFilter = SectionFilter.All,
    /** Stats for the filtered learners. Null when there are no verified scans. */
    val overall: ScoreStats? = null,
    /** Every section with verified scans, regardless of the filter (for comparison and the chips). */
    val sections: List<SectionStat> = emptyList(),
    /** Only key sets that at least one verified scan used. */
    val keySets: List<KeySetAnalysis> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class ItemAnalysisViewModel(
    savedState: SavedStateHandle,
    private val scans: ScanRepository,
    private val grading: GradingService,
    private val students: StudentRepository,
) : ViewModel() {
    private val examId: Long = checkNotNull(savedState[Routes.ARG_EXAM_ID])

    private val filter = MutableStateFlow<SectionFilter>(SectionFilter.All)

    fun selectSection(selection: SectionFilter) { filter.value = selection }

    /** Verified scans only, the same set the CSV export and emails use. Updates live. */
    val state: StateFlow<AnalysisUiState> = combine(scans.observeVerified(examId), filter) { rows, f -> rows to f }
        .mapLatest { (rows, f) -> build(rows, f) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalysisUiState())

    private suspend fun build(allRows: List<ScanWithStudent>, requested: SectionFilter): AnalysisUiState {
        val setup = grading.loadSetup(examId)
        if (setup == null || allRows.isEmpty()) return AnalysisUiState(loading = false)
        val sectionNames = students.sectionNames()

        // A section whose learners are gone (or that was never there) falls back to everyone.
        val filtered = when (requested) {
            SectionFilter.All -> allRows
            is SectionFilter.Only -> allRows.filter { it.student?.sectionId == requested.sectionId }
        }
        val rows = if (filtered.isEmpty()) allRows else filtered
        val filter = if (filtered.isEmpty()) SectionFilter.All else requested

        return withContext(Dispatchers.Default) {
            val choices = setup.template.choicesPerQuestion
            val analysisScans = rows.map { it.scan.toAnalysisScan() }

            // A scan whose key set was deleted falls back to the default, like grading does.
            fun resolvedKeyId(keySetId: Long?) =
                keySetId?.takeIf { id -> setup.keySets.any { it.id == id } } ?: setup.defaultKeySetId

            val keySets = setup.keySets.mapNotNull { info ->
                val forSet = analysisScans.filter { resolvedKeyId(it.keySetId) == info.id }
                if (forSet.isEmpty()) null
                else KeySetAnalysis(
                    id = info.id,
                    name = info.name,
                    examinees = forSet.size,
                    items = ItemAnalyzer.analyze(forSet, setup.key(info.id), choices),
                )
            }

            val sections = allRows
                .groupBy { it.student?.sectionId }
                .map { (sectionId, group) ->
                    SectionStat(
                        sectionId = sectionId,
                        name = sectionId?.let { sectionNames[it] } ?: "No section",
                        examinees = group.size,
                        meanPercentage = ScoreStatistics.meanPercentage(group.map { it.scan.toAnalysisScan() }) ?: 0.0,
                    )
                }
                .sortedWith(compareBy({ it.name == "No section" }, { it.name.lowercase() }))

            AnalysisUiState(
                loading = false,
                choices = choices,
                filter = filter,
                overall = ScoreStatistics.of(analysisScans),
                sections = sections,
                keySets = keySets,
            )
        }
    }
}
