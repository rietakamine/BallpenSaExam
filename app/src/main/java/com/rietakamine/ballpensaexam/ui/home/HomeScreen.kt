package com.rietakamine.ballpensaexam.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.data.local.relation.ExamListItem
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNewExam: () -> Unit,
    onOpenExam: (Long) -> Unit,
    onOpenRoster: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSheetGenerator: () -> Unit,
    vm: HomeViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val exams by vm.exams.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Exams") },
                actions = {
                    IconButton(onClick = onOpenSheetGenerator) {
                        Icon(Icons.Default.Print, contentDescription = "Make answer sheet")
                    }
                    IconButton(onClick = onOpenRoster) {
                        Icon(Icons.Default.Groups, contentDescription = "Students")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Email settings")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewExam,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("New exam") },
            )
        },
    ) { padding ->
        if (exams.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No exams yet.\nTap \"New exam\" to start.", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(exams, key = { it.exam.id }) { item ->
                    ExamCard(item, onClick = { onOpenExam(item.exam.id) })
                }
            }
        }
    }
}

@Composable
private fun ExamCard(item: ExamListItem, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.exam.name, style = MaterialTheme.typography.titleMedium)
            Text(
                "${item.exam.template.displayName} • ${item.exam.questionCount} questions",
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