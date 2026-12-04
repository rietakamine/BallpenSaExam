package com.rietakamine.ballpensaexam.ui.analysis

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.export.ItemAnalysisCsv
import com.rietakamine.ballpensaexam.data.export.ItemAnalysisExporter
import com.rietakamine.ballpensaexam.data.local.relation.ScanWithStudent
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.ScanRepository
import com.rietakamine.ballpensaexam.data.repository.StudentRepository
import com.rietakamine.ballpensaexam.data.repository.toAnalysisScan
import com.rietakamine.ballpensaexam.domain.analysis.ItemAnalyzer
import com.rietakamine.ballpensaexam.domain.analysis.KeySetAnalysis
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AnalysisUiState(
    val loading: Boolean = true,
    val examName: String = "",
    val choices: Int = 5,
    /** Sections the analysis is limited to. Empty means everyone. A null id is "No section". */
    val selected: Set<Long?> = emptySet(),
    /** Stats for the selected learners. Null when there are no verified scans. */
    val overall: ScoreStats? = null,
    /** Every section with verified scans, regardless of the selection (for comparison and the chips). */
    val sections: List<SectionStat> = emptyList(),
    /** Only key sets that at least one selected learner used. */
    val keySets: List<KeySetAnalysis> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class ItemAnalysisViewModel(
    savedState: SavedStateHandle,
    private val scans: ScanRepository,
    private val grading: GradingService,
    private val students: StudentRepository,
    private val exporter: ItemAnalysisExporter,
) : ViewModel() {
    private val examId: Long = checkNotNull(savedState[Routes.ARG_EXAM_ID])

    private val requested = MutableStateFlow<Set<Long?>>(emptySet())

    /** Adds the section to the selection, or removes it if it was already selected. */
    fun toggleSection(sectionId: Long?) {
        requested.update { if (sectionId in it) it - sectionId else it + sectionId }
    }

    /** Back to everyone. */
    fun clearSections() {
        requested.value = emptySet()
    }

    /** Verified scans only, the same set the CSV export and emails use. Updates live. */
    val state: StateFlow<AnalysisUiState> = combine(scans.observeVerified(examId), requested) { rows, r -> rows to r }
        .mapLatest { (rows, r) -> build(rows, r) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalysisUiState())

    /** Writes what is on screen (the selected sections, every key set) to [uri]. */
    fun exportCsv(uri: Uri, onDone: (Result<Unit>) -> Unit) {
        val s = state.value
        val overall = s.overall
        if (overall == null) {
            onDone(Result.failure(IllegalStateException("Nothing to export.")))
            return
        }
        viewModelScope.launch {
            val shown = if (s.selected.isEmpty()) s.sections else s.sections.filter { it.sectionId in s.selected }
            val text = withContext(Dispatchers.Default) {
                ItemAnalysisCsv.build(
                    examName = s.examName,
                    sections = shown,
                    allSections = s.selected.isEmpty(),
                    overall = overall,
                    keySets = s.keySets,
                    choices = s.choices,
                )
            }
            onDone(exporter.write(uri, text))
        }
    }

    private suspend fun build(allRows: List<ScanWithStudent>, requested: Set<Long?>): AnalysisUiState {
        val setup = grading.loadSetup(examId)
        if (setup == null || allRows.isEmpty()) return AnalysisUiState(loading = false)
        val sectionNames = students.sectionNames()
        val links = students.sectionLinks()

        // A learner can be in several sections; one in none (or not on the roster) is "No section" (null).
        fun sectionsOf(row: ScanWithStudent): Set<Long?> =
            row.student?.id?.let { links[it] }?.takeIf { it.isNotEmpty() } ?: setOf(null)

        // Selected sections that no longer have scans are ignored; none left means everyone.
        val present: Set<Long?> = allRows.flatMapTo(HashSet<Long?>()) { sectionsOf(it) }
        val active = requested.intersect(present)
        // A learner counts once, even if several selected sections contain them.
        val rows = if (active.isEmpty()) allRows else allRows.filter { r -> sectionsOf(r).any { it in active } }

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

            // In the per-section figures a learner appears under every section they belong to.
            val sections = allRows
                .flatMap { r -> sectionsOf(r).map { it to r } }
                .groupBy({ it.first }, { it.second })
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
                examName = setup.examName,
                choices = choices,
                selected = active,
                overall = ScoreStatistics.of(analysisScans),
                sections = sections,
                keySets = keySets,
            )
        }
    }
}
