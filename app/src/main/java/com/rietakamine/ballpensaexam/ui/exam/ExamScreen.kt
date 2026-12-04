package com.rietakamine.ballpensaexam.ui.exam

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamScreen(
    onBack: () -> Unit,
    onOpenKeys: (Long) -> Unit,
    onScan: (Long) -> Unit,
    onReview: (Long) -> Unit,
    onEmail: (Long) -> Unit,
    onAnalysis: (Long) -> Unit,
    vm: ExamViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val exam by vm.exam.collectAsStateWithLifecycle()
    val keyComplete by vm.keyComplete.collectAsStateWithLifecycle()
    val stagedCount by vm.stagedCount.collectAsStateWithLifecycle()
    val verifiedCount by vm.verifiedCount.collectAsStateWithLifecycle()
    val mps by vm.meanPercentageScore.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var pickSubject by remember { mutableStateOf(false) }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            vm.exportCsv(uri) { result ->
                scope.launch {
                    snackbar.showSnackbar(
                        result.fold(
                            onSuccess = { "Exported $it result(s)." },
                            onFailure = { "Export failed: ${it.message}" },
                        )
                    )
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(exam?.name.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { pickSubject = true }) { Icon(Icons.Default.Folder, "Move to subject") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete exam") }
                },
            )
        },
    ) { padding ->
        val current = exam ?: return@Scaffold
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "${current.template.displayName} • ${current.questionCount} questions",
                style = MaterialTheme.typography.bodyLarge,
            )

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Answer keys", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (keyComplete) "All keys complete." else "Incomplete. Required before scanning.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (keyComplete) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.error,
                    )
                    Button(onClick = { onOpenKeys(current.id) }) { Text("Manage answer keys") }
                }
            }

            ElevatedCard(
                onClick = { onScan(current.id) },
                modifier = Modifier.fillMaxWidth(),
                enabled = keyComplete,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Scan sheets", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (keyComplete) "Scan papers back-to-back." else "Finish the answer keys first.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            ElevatedCard(
                onClick = { onReview(current.id) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Review queue", style = MaterialTheme.typography.titleMedium)
                    Text("$stagedCount waiting for review", style = MaterialTheme.typography.bodyMedium)
                }
            }

            ElevatedCard(
                onClick = { onEmail(current.id) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Email results", style = MaterialTheme.typography.titleMedium)
                    Text("$verifiedCount verified scans", style = MaterialTheme.typography.bodyMedium)
                }
            }

            ElevatedCard(
                onClick = { onAnalysis(current.id) },
                modifier = Modifier.fillMaxWidth(),
                enabled = verifiedCount > 0,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Item analysis", style = MaterialTheme.typography.titleMedium)
                    Text(
                        mps?.let { "Mean Percentage Score: ${String.format(Locale.US, "%.2f", it)}% • $verifiedCount verified scans" }
                            ?: "Verify scans to see item analysis and the Mean Percentage Score.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Export results", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "CSV with score, counts and per-section columns for the $verifiedCount verified scans.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(
                        onClick = {
                            val base = current.name.filter { it.isLetterOrDigit() || it == ' ' }
                                .trim().replace(' ', '_').ifEmpty { "exam" }
                            exportLauncher.launch("${base}_results.csv")
                        },
                        enabled = verifiedCount > 0,
                    ) { Text("Export CSV") }
                }
            }
        }
    }

    if (pickSubject) {
        val currentSubjectId = exam?.subjectId
        AlertDialog(
            onDismissRequest = { pickSubject = false },
            title = { Text("Move to subject") },
            text = {
                Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                    val choices = listOf<Pair<Long?, String>>(null to "Unsorted") + subjects.map { it.id to it.name }
                    choices.forEach { (id, label) ->
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(currentSubjectId == id, role = Role.RadioButton) {
                                    vm.moveToSubject(id)
                                    pickSubject = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = currentSubjectId == id, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickSubject = false }) { Text("Close") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this exam?") },
            text = { Text("Its answer keys, sections and all scans will be removed. Students are kept.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}