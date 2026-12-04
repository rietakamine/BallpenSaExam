package com.rietakamine.ballpensaexam.ui.roster

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.entity.ClassSectionEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentEntity
import com.rietakamine.ballpensaexam.data.local.relation.SectionWithCount
import com.rietakamine.ballpensaexam.data.local.relation.StudentWithSection
import com.rietakamine.ballpensaexam.data.importer.StudentImportResult
import com.rietakamine.ballpensaexam.data.repository.StudentRepository
import com.rietakamine.ballpensaexam.data.settings.StudentSyncStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SectionFilter {
    data object All : SectionFilter
    data object Unassigned : SectionFilter
    data class Only(val sectionId: Long) : SectionFilter
}

data class RosterUiState(
    val visible: List<StudentWithSection> = emptyList(),
    val totalCount: Int = 0,
    val unassignedCount: Int = 0,
    val sections: List<SectionWithCount> = emptyList(),
    val filter: SectionFilter = SectionFilter.All,
)

class RosterViewModel(
    private val repo: StudentRepository,
    private val syncStore: StudentSyncStore,
) : ViewModel() {
    private val filter = MutableStateFlow<SectionFilter>(SectionFilter.All)
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()
    val sheetLink: StateFlow<String> = syncStore.link
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val autoSync: StateFlow<Boolean> = syncStore.autoSync
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val lastSyncMillis: StateFlow<Long?> = syncStore.lastSyncMillis
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val state: StateFlow<RosterUiState> = combine(
        repo.observeStudents(), repo.observeSections(), filter,
    ) { all, sections, f ->
        // A deleted section can leave a stale filter behind.
        val effective = if (f is SectionFilter.Only && sections.none { it.section.id == f.sectionId }) SectionFilter.All else f
        RosterUiState(
            visible = when (effective) {
                SectionFilter.All -> all
                SectionFilter.Unassigned -> all.filter { it.sections.isEmpty() }
                is SectionFilter.Only -> all.filter { s -> s.sections.any { it.id == effective.sectionId } }
            },
            totalCount = all.size,
            unassignedCount = all.count { it.sections.isEmpty() },
            sections = sections,
            filter = effective,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RosterUiState())

    fun setFilter(f: SectionFilter) { filter.value = f }
    fun messageShown() { _message.value = null }

    /** An Excel workbook (all tabs) or a CSV file. */
    fun importFile(uri: Uri) {
        viewModelScope.launch {
            _message.value = summary("Imported", repo.importFile(uri))
        }
    }

    private fun summary(verb: String, result: StudentImportResult): String = result.error ?: buildString {
        append("$verb ${result.students.size} students")
        val read = result.tabs.count { it.problem == null }
        if (result.tabs.size > 1) append(" from $read tab(s)")
        val sectionCount = result.students.flatMap { s -> s.sectionNames.map { it.lowercase() } }.distinct().size
        if (sectionCount > 0) append(" in $sectionCount section(s)")
        val noEmail = result.students.count { it.email.isBlank() }
        if (result.skippedRows > 0) append(", skipped ${result.skippedRows} incomplete rows")
        if (noEmail > 0) append(", $noEmail without an email")
        val skippedTabs = result.tabs.filter { it.problem != null }.map { it.name }
        if (skippedTabs.isNotEmpty()) append(". Skipped tab(s) without student columns: ${skippedTabs.joinToString()}")
    }

    init {
        // Quiet sync each time the list is opened, if a link is saved and auto-sync is on.
        viewModelScope.launch {
            if (syncStore.link.first().isNotBlank() && syncStore.autoSync.first()) runSync(silent = true)
        }
    }

    /** Saves [newLink] and [auto] (when given) and then syncs from the saved link. Does nothing without a link. */
    fun syncSheet(newLink: String? = null, auto: Boolean? = null) {
        viewModelScope.launch {
            if (newLink != null) syncStore.saveLink(newLink)
            if (auto != null) syncStore.saveAutoSync(auto)
            runSync(silent = false)
        }
    }

    /** A silent sync only speaks up when it changed something or failed. */
    private suspend fun runSync(silent: Boolean) {
        if (_syncing.value) return
        _syncing.value = true
        try {
            val link = syncStore.link.first()
            if (link.isBlank()) { if (!silent) _message.value = "Paste a Google Sheets link first."; return }
            val before = snapshot()
            val result = repo.syncFromSheet(link)
            if (result.error == null) syncStore.markSynced()
            when {
                !silent -> _message.value = summary("Synced", result)
                result.error != null -> _message.value = "Auto-sync failed: ${result.error}"
                snapshot() != before -> _message.value = summary("Auto-synced", result)
            }
        } finally {
            _syncing.value = false
        }
    }

    private suspend fun snapshot(): Set<List<String>> = repo.observeStudents().first().map {
        listOf(it.student.studentId, it.student.name, it.student.email, it.sectionNames.joinToString("|"))
    }.toSet()

    fun disconnectSheet() { viewModelScope.launch { syncStore.saveLink("") } }

    fun clearAll() { viewModelScope.launch { repo.clear() } }

    /** [newSection] (if filled) is created and added to [sectionIds]. [onDone] gets an error message or null. */
    fun saveStudent(
        editing: StudentEntity?,
        studentId: String,
        name: String,
        email: String,
        sectionIds: Set<Long>,
        newSection: String,
        onDone: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            val resolved = if (newSection.isNotBlank()) {
                sectionIds + repo.findOrCreateSection(newSection).getOrElse { onDone(it.message); return@launch }
            } else sectionIds
            onDone(
                if (editing == null) repo.addStudent(studentId, name, email, resolved)
                else repo.updateStudent(editing, name, email, resolved)
            )
        }
    }

    /** Exports the students currently shown (the section filter applies). */
    fun exportCsv(uri: Uri) {
        val rows = state.value.visible
        viewModelScope.launch {
            _message.value = repo.exportCsv(uri, rows).fold(
                onSuccess = { "Exported $it student(s)." },
                onFailure = { "Export failed: ${it.message}" },
            )
        }
    }

    /** Exports the students currently shown as an Excel workbook with one tab per section. */
    fun exportXlsx(uri: Uri) {
        val rows = state.value.visible
        viewModelScope.launch {
            _message.value = repo.exportXlsx(uri, rows).fold(
                onSuccess = { "Exported $it student(s)." },
                onFailure = { "Export failed: ${it.message}" },
            )
        }
    }

    fun deleteStudent(student: StudentEntity) { viewModelScope.launch { repo.deleteStudent(student) } }

    fun addSection(name: String, onDone: (String?) -> Unit) {
        viewModelScope.launch { onDone(repo.addSection(name)) }
    }

    fun renameSection(section: ClassSectionEntity, name: String, onDone: (String?) -> Unit) {
        viewModelScope.launch { onDone(repo.renameSection(section, name)) }
    }

    fun deleteSection(section: ClassSectionEntity) { viewModelScope.launch { repo.deleteSection(section) } }
}