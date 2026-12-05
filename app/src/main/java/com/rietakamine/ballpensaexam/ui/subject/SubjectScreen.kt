package com.rietakamine.ballpensaexam.ui.subject

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.data.local.relation.ExamListItem
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.ui.common.NameDialog
import com.rietakamine.ballpensaexam.ui.common.sheetName

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectScreen(
    onBack: () -> Unit,
    onNewExam: () -> Unit,
    onOpenExam: (Long) -> Unit,
    vm: SubjectViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val subject by vm.subject.collectAsStateWithLifecycle()
    val exams by vm.exams.collectAsStateWithLifecycle()
    var showRename by remember { mutableStateOf(false) }
    var renameError by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isUnsorted) "Unsorted" else subject?.name.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    if (!vm.isUnsorted) {
                        IconButton(onClick = { renameError = null; showRename = true }) {
                            Icon(Icons.Default.Edit, "Rename subject")
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Default.Delete, "Delete subject")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            // Exams are created inside a real subject; Unsorted only holds leftovers.
            if (!vm.isUnsorted) {
                ExtendedFloatingActionButton(
                    onClick = onNewExam,
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("New exam") },
                )
            }
        },
    ) { padding ->
        val list = exams
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding))
        } else if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(
                    if (vm.isUnsorted) "Nothing unsorted." else "No exams in this subject yet.\nTap \"New exam\" to start.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(list, key = { it.exam.id }) { item ->
                    ExamCard(item, onClick = { onOpenExam(item.exam.id) })
                }
            }
        }
    }

    if (showRename) {
        NameDialog(
            title = "Rename subject",
            confirmLabel = "Save",
            initial = subject?.name.orEmpty(),
            error = renameError,
            onDismiss = { showRename = false },
            onConfirm = { name ->
                vm.rename(name) { ok ->
                    if (ok) showRename = false else renameError = "A subject with that name already exists."
                }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this subject?") },
            text = { Text("Its ${exams?.size ?: 0} exam(s) are kept and moved to Unsorted.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ExamCard(item: ExamListItem, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.exam.name, style = MaterialTheme.typography.titleMedium)
            Text(
                "${item.exam.template.sheetName()} • ${item.exam.questionCount} questions",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "${item.stagedCount} to review • ${item.verifiedCount} verified",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
