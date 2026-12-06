package com.rietakamine.ballpensaexam.ui.roster

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.DateFormat
import java.util.Date
import com.rietakamine.ballpensaexam.data.local.entity.ClassSectionEntity
import com.rietakamine.ballpensaexam.data.local.entity.StudentEntity
import com.rietakamine.ballpensaexam.data.local.relation.SectionWithCount
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import kotlinx.coroutines.launch

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
private val IMPORT_MIME_TYPES = arrayOf(
    XLSX_MIME, "text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream",
)

private class StudentDialogState(val editing: StudentEntity?, val sectionIds: Set<Long> = emptySet())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RosterScreen(
    onBack: () -> Unit,
    onOpenCloudSync: () -> Unit = {},
    vm: RosterViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    val sheetLink by vm.sheetLink.collectAsStateWithLifecycle()
    val lastSync by vm.lastSyncMillis.collectAsStateWithLifecycle()
    val autoSync by vm.autoSync.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var studentDialog by remember { mutableStateOf<StudentDialogState?>(null) }
    var showSections by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var importMenu by remember { mutableStateOf(false) }
    var showSheetDialog by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFile(uri)
    }
    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri)
    }
    val exportXlsxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { uri ->
        if (uri != null) vm.exportXlsx(uri)
    }
    var exportMenu by remember { mutableStateOf(false) }
    fun exportBaseName(): String {
        val only = state.filter as? SectionFilter.Only
        val label = only?.let { f -> state.sections.firstOrNull { it.section.id == f.sectionId }?.section?.name }
        return (label ?: if (state.filter == SectionFilter.Unassigned) "no_section" else "all")
            .filter { it.isLetterOrDigit() || it == ' ' || it == '_' }
            .trim().replace(' ', '_').ifEmpty { "all" }
    }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Students (${state.totalCount})") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { showSections = true }) { Icon(Icons.Default.Folder, "Sections") }
                    Box {
                        IconButton(onClick = { importMenu = true }) { Icon(Icons.Default.UploadFile, "Import or sync") }
                        DropdownMenu(expanded = importMenu, onDismissRequest = { importMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Import Excel / CSV file") },
                                leadingIcon = { Icon(Icons.Default.UploadFile, null) },
                                onClick = { importMenu = false; picker.launch(IMPORT_MIME_TYPES) },
                            )
                            if (sheetLink.isNotBlank()) {
                                DropdownMenuItem(
                                    text = { Text("Sync now") },
                                    leadingIcon = { Icon(Icons.Default.Sync, null) },
                                    enabled = !syncing,
                                    onClick = { importMenu = false; vm.syncSheet() },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Sync with my Google account…") },
                                leadingIcon = { Icon(Icons.Default.Cloud, null) },
                                onClick = { importMenu = false; onOpenCloudSync() },
                            )
                            DropdownMenuItem(
                                text = { Text(if (sheetLink.isBlank()) "Sync from Google Sheet…" else "Google Sheet link…") },
                                leadingIcon = { Icon(Icons.Default.Link, null) },
                                onClick = { importMenu = false; showSheetDialog = true },
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { exportMenu = true }, enabled = state.visible.isNotEmpty()) {
                            Icon(Icons.Default.FileDownload, "Export students")
                        }
                        DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Excel workbook (one tab per section)") },
                                onClick = { exportMenu = false; exportXlsxLauncher.launch("students_${exportBaseName()}.xlsx") },
                            )
                            DropdownMenuItem(
                                text = { Text("CSV file") },
                                onClick = { exportMenu = false; exportCsvLauncher.launch("students_${exportBaseName()}.csv") },
                            )
                        }
                    }
                    IconButton(onClick = { confirmClear = true }, enabled = state.totalCount > 0) {
                        Icon(Icons.Default.DeleteSweep, "Remove all students")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { studentDialog = StudentDialogState(null) },
                icon = { Icon(Icons.Default.PersonAdd, null) },
                text = { Text("Add student") },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (syncing) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.totalCount > 0 || state.sections.isNotEmpty()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.filter == SectionFilter.All,
                        onClick = { vm.setFilter(SectionFilter.All) },
                        label = { Text("All (${state.totalCount})") },
                    )
                    state.sections.forEach { s ->
                        val f = SectionFilter.Only(s.section.id)
                        FilterChip(
                            selected = state.filter == f,
                            onClick = { vm.setFilter(f) },
                            label = { Text("${s.section.name} (${s.studentCount})") },
                        )
                    }
                    if (state.sections.isNotEmpty() && state.unassignedCount > 0) {
                        FilterChip(
                            selected = state.filter == SectionFilter.Unassigned,
                            onClick = { vm.setFilter(SectionFilter.Unassigned) },
                            label = { Text("No section (${state.unassignedCount})") },
                        )
                    }
                }
            }

            if (state.visible.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (state.totalCount == 0) {
                            "Add students with the button below, or import an Excel / Google Sheet / CSV file with the columns:\n\n" +
                                    "StudentID, Name, Email, Section\n\n" +
                                    "(RollID works instead of StudentID. Section is optional; for several sections, separate them with ; like Newton; Einstein. " +
                                    "With several tabs, a tab without a Section column counts as a section named after the tab.)"
                        } else "No students in this section yet.",
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn {
                    items(state.visible, key = { it.student.id }) { item ->
                        val s = item.student
                        ListItem(
                            modifier = Modifier.clickable {
                                studentDialog = StudentDialogState(s, item.sections.map { it.id }.toSet())
                            },
                            headlineContent = { Text(s.name) },
                            supportingContent = {
                                Column {
                                    Text("${s.studentId} • ${s.email.ifBlank { "no email" }}")
                                    if (item.sections.isNotEmpty()) {
                                        Text(item.sectionNames.joinToString(", "), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            },
                        )
                        HorizontalDivider()
                    }
                    item { Spacer(Modifier.height(88.dp)) }
                }
            }
        }
    }

    studentDialog?.let { d ->
        StudentDialog(
            editing = d.editing,
            editingSectionIds = d.sectionIds,
            sections = state.sections,
            onDismiss = { studentDialog = null },
            onSave = vm::saveStudent,
            onDelete = { vm.deleteStudent(it); studentDialog = null },
        )
    }

    if (showSections) {
        SectionsDialog(
            sections = state.sections,
            onAdd = vm::addSection,
            onRename = vm::renameSection,
            onDelete = vm::deleteSection,
            onDismiss = { showSections = false },
        )
    }

    if (showSheetDialog) {
        SheetLinkDialog(
            savedLink = sheetLink,
            lastSyncMillis = lastSync,
            autoSync = autoSync,
            onSync = { link, auto -> showSheetDialog = false; vm.syncSheet(link, auto) },
            onDisconnect = { showSheetDialog = false; vm.disconnectSheet() },
            onDismiss = { showSheetDialog = false },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Remove all students?") },
            text = { Text("Sections are kept. Scans keep their detected ID but won't match a name or email until you add the students again.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearAll() }) { Text("Remove all") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SheetLinkDialog(
    savedLink: String,
    lastSyncMillis: Long?,
    autoSync: Boolean,
    onSync: (String, Boolean) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    var link by remember { mutableStateOf(savedLink) }
    var auto by remember { mutableStateOf(autoSync) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sync from Google Sheet") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = link, onValueChange = { link = it },
                    label = { Text("Sheet link") }, minLines = 2, maxLines = 4,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Use the columns StudentID, Name, Email and optionally Section. " +
                        "In Google Sheets tap Share and set General access to \"Anyone with the link\" (Viewer). " +
                        "Every tab is read. With several tabs, a tab without a Section column becomes a section named after the tab (default names like Sheet1 are ignored). " +
                        "Tabs without these columns (notes, instructions) and hidden tabs are skipped.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sync automatically when this list opens", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = auto, onCheckedChange = { auto = it })
                }
                Text(
                    "Syncing adds new students and updates existing ones by ID. Nobody is removed.",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (savedLink.isNotBlank() && lastSyncMillis != null) {
                    Text(
                        "Last synced ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(lastSyncMillis))}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSync(link, auto) }, enabled = link.isNotBlank()) { Text("Save & sync") } },
        dismissButton = {
            Row {
                if (savedLink.isNotBlank()) {
                    TextButton(onClick = onDisconnect) { Text("Disconnect", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudentDialog(
    editing: StudentEntity?,
    editingSectionIds: Set<Long>,
    sections: List<SectionWithCount>,
    onDismiss: () -> Unit,
    onSave: (StudentEntity?, String, String, String, Set<Long>, String, (String?) -> Unit) -> Unit,
    onDelete: (StudentEntity) -> Unit,
) {
    var id by remember { mutableStateOf(editing?.studentId.orEmpty()) }
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var email by remember { mutableStateOf(editing?.email.orEmpty()) }
    var sectionIds by remember { mutableStateOf(editingSectionIds) }
    var newSection by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "Add student" else "Edit student") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = id,
                    onValueChange = { id = it.filter(Char::isLetterOrDigit); error = null },
                    label = { Text("Student ID") },
                    enabled = editing == null,
                    singleLine = true,
                    supportingText = {
                        Text(
                            when {
                                editing != null -> "The ID can't be changed: scans are matched by it."
                                id.isNotEmpty() && id.all(Char::isDigit) && id.length != 5 ->
                                    "Sheets read 5-digit IDs (e.g. 00123). Use the same digits the student bubbles."
                                else -> "Must match the digits the student bubbles on the sheet."
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name, onValueChange = { name = it; error = null },
                    label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = email, onValueChange = { email = it.trim(); error = null },
                    label = { Text("Email (optional)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Sections (tap to select more than one)", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = sectionIds.isEmpty() && newSection.isBlank(),
                        onClick = { sectionIds = emptySet(); newSection = "" },
                        label = { Text("None") },
                    )
                    sections.forEach { s ->
                        FilterChip(
                            selected = s.section.id in sectionIds,
                            onClick = {
                                sectionIds = if (s.section.id in sectionIds) sectionIds - s.section.id else sectionIds + s.section.id
                            },
                            label = { Text(s.section.name) },
                        )
                    }
                }
                OutlinedTextField(
                    value = newSection, onValueChange = { newSection = it; error = null },
                    label = { Text("Also add a new section") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(editing, id, name, email, sectionIds, newSection) { problem ->
                    if (problem == null) onDismiss() else error = problem
                }
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (editing != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )

    if (confirmDelete && editing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${editing.name}?") },
            text = { Text("Their scans stay, but won't match a name or email any more.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete(editing) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionsDialog(
    sections: List<SectionWithCount>,
    onAdd: (String, (String?) -> Unit) -> Unit,
    onRename: (ClassSectionEntity, String, (String?) -> Unit) -> Unit,
    onDelete: (ClassSectionEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<ClassSectionEntity?>(null) }
    var deleting by remember { mutableStateOf<ClassSectionEntity?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sections") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sections.isEmpty()) Text("No sections yet. Add one below.", style = MaterialTheme.typography.bodySmall)
                sections.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.section.name)
                            Text("${s.studentCount} student(s)", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { renaming = s.section }) { Icon(Icons.Default.Edit, "Rename") }
                        IconButton(onClick = { deleting = s.section }) { Icon(Icons.Default.Delete, "Delete") }
                    }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it; error = null },
                        label = { Text("New section") }, singleLine = true, modifier = Modifier.weight(1f),
                    )
                    Button(onClick = { onAdd(newName) { problem -> if (problem == null) newName = "" else error = problem } }) {
                        Text("Add")
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )

    renaming?.let { section ->
        var text by remember(section.id) { mutableStateOf(section.name) }
        var renameError by remember(section.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename section") },
            text = {
                Column {
                    OutlinedTextField(text, { text = it; renameError = null }, singleLine = true, label = { Text("Name") })
                    renameError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(section, text) { problem -> if (problem == null) renaming = null else renameError = problem }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }

    deleting?.let { section ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${section.name}?") },
            text = { Text("Its students are kept. Anyone whose only section this was becomes \"No section\".") },
            confirmButton = { TextButton(onClick = { deleting = null; onDelete(section) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}