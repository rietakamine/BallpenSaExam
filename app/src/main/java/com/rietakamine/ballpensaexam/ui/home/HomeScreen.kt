package com.rietakamine.ballpensaexam.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.data.repository.UNSORTED_ID
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.ui.common.NameDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSubject: (Long) -> Unit,
    onOpenRoster: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSheetGenerator: () -> Unit,
    vm: HomeViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var showNew by remember { mutableStateOf(false) }
    var newError by remember { mutableStateOf<String?>(null) }
    var showSort by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Subjects") },
                actions = {
                    Box {
                        IconButton(onClick = { showSort = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort subjects")
                        }
                        DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                            SubjectSort.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    leadingIcon = {
                                        if (option == state.sort) Icon(Icons.Default.Check, null)
                                    },
                                    onClick = { vm.onSortChange(option); showSort = false },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onOpenSheetGenerator) {
                        Icon(Icons.Default.Print, contentDescription = "Make answer sheet")
                    }
                    IconButton(onClick = onOpenRoster) {
                        Icon(Icons.Default.Groups, contentDescription = "Students")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        bottomBar = { CreditsFooter() },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { newError = null; showNew = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("New subject") },
            )
        },
    ) { padding ->
        if (!state.loaded) {
            Box(Modifier.fillMaxSize().padding(padding))
        } else if (state.subjects.isEmpty() && state.unsortedCount == 0) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No subjects yet.\nTap \"New subject\" to start.", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(state.subjects, key = { it.subject.id }) { item ->
                    SubjectCard(
                        name = item.subject.name,
                        examCount = item.examCount,
                        stagedCount = item.stagedCount,
                        onClick = { onOpenSubject(item.subject.id) },
                    )
                }
                if (state.unsortedCount > 0) {
                    item(key = "unsorted") {
                        SubjectCard(
                            name = "Unsorted",
                            examCount = state.unsortedCount,
                            stagedCount = null,
                            onClick = { onOpenSubject(UNSORTED_ID) },
                        )
                    }
                }
            }
        }
    }

    if (showNew) {
        NameDialog(
            title = "New subject",
            confirmLabel = "Create",
            error = newError,
            onDismiss = { showNew = false },
            onConfirm = { name ->
                vm.createSubject(name) { ok ->
                    if (ok) showNew = false else newError = "A subject with that name already exists."
                }
            },
        )
    }
}

@Composable
private fun CreditsFooter() {
    Text(
        "Made by Jet Gumisad (rietakamine)",
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SubjectCard(name: String, examCount: Int, stagedCount: Int?, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(
                if (examCount == 1) "1 exam" else "$examCount exams",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (stagedCount != null && stagedCount > 0) {
                Text(
                    "$stagedCount to review",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}