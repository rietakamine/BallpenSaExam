package com.rietakamine.ballpensaexam.ui.roster

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rietakamine.ballpensaexam.data.local.entity.ClassSectionEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentEntity
import com.rietakamine.ballpensaexam.data.local.relation.SectionWithCount
import com.rietakamine.ballpensaexam.data.local.relation.StudentWithSection
import com.rietakamine.ballpensaexam.data.repository.StudentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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

class RosterViewModel(private val repo: StudentRepository) : ViewModel() {
    private val filter = MutableStateFlow<SectionFilter>(SectionFilter.All)
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val state: StateFlow<RosterUiState> = combine(
        repo.observeStudents(), repo.observeSections(), filter,
    ) { all, sections, f ->
        // A deleted section can leave a stale filter behind.
        val effective = if (f is SectionFilter.Only && sections.none { it.section.id == f.sectionId }) SectionFilter.All else f
        RosterUiState(
            visible = when (effective) {
                SectionFilter.All -> all
                SectionFilter.Unassigned -> all.filter { it.student.sectionId == null }
                is SectionFilter.Only -> all.filter { it.student.sectionId == effective.sectionId }
            },
            totalCount = all.size,
            unassignedCount = all.count { it.student.sectionId == null },
            sections = sections,
            filter = effective,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RosterUiState())

    fun setFilter(f: SectionFilter) { filter.value = f }
    fun messageShown() { _message.value = null }

    fun importCsv(uri: Uri) {
        viewModelScope.launch {
            val result = repo.importCsv(uri)
            _message.value = result.error ?: buildString {
                append("Imported ${result.students.size} students")
                val sectionCount = result.students.mapNotNull { it.sectionName?.lowercase() }.distinct().size
                if (sectionCount > 0) append(" in $sectionCount section(s)")
                val noEmail = result.students.count { it.email.isBlank() }
                if (result.skippedRows > 0) append(", skipped ${result.skippedRows} incomplete rows")
                if (noEmail > 0) append(", $noEmail without an email")
            }
        }
    }

    fun clearAll() { viewModelScope.launch { repo.clear() } }

    /** [newSection] (if filled) wins over [sectionId]. [onDone] gets an error message or null. */
    fun saveStudent(
        editing: StudentEntity?,
        studentId: String,
        name: String,
        email: String,
        sectionId: Long?,
        newSection: String,
        onDone: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            val resolved = if (newSection.isNotBlank()) {
                repo.findOrCreateSection(newSection).getOrElse { onDone(it.message); return@launch }
            } else sectionId
            onDone(
                if (editing == null) repo.addStudent(studentId, name, email, resolved)
                else repo.updateStudent(editing, name, email, resolved)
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