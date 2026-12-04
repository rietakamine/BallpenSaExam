package com.rietakamine.ballpensaexam.ui.send

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    vm: SendViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }

    val hasFailures = state.rows.any { it.error != null && it.status == RowStatus.READY }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Email results") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                if (state.sending) {
                    LinearProgressIndicator(
                        progress = { if (state.total == 0) 0f else state.done / state.total.toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Button(
                    onClick = vm::sendAll,
                    enabled = state.mailConfigured && !state.sending && state.readyCount > 0,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            state.sending -> "Sending ${state.done} / ${state.total}…"
                            hasFailures -> "Retry ${state.readyCount} unsent"
                            else -> "Send ${state.readyCount} email(s)"
                        }
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (!state.mailConfigured) {
                Card(Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Email isn't set up yet.", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = onOpenSettings) { Text("Open email settings") }
                    }
                }
            }

            if (state.rows.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No verified scans yet.\nVerify scans in the review queue first.")
                }
            } else {
                Text(
                    "${state.readyCount} ready • ${state.sentCount} sent • ${state.blockedCount} can't be sent",
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
                LazyColumn {
                    items(state.rows, key = { it.item.scan.id }) { row -> SendListItem(row) }
                }
            }
        }
    }
}

@Composable
private fun SendListItem(row: SendRow) {
    val scan = row.item.scan
    val student = row.item.student
    ListItem(
        leadingContent = {
            when {
                row.sendingNow -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                row.status == RowStatus.SENT ->
                    Icon(Icons.Default.CheckCircle, "Sent", tint = MaterialTheme.colorScheme.primary)
                row.error != null ->
                    Icon(Icons.Default.ErrorOutline, "Failed", tint = MaterialTheme.colorScheme.error)
                row.status == RowStatus.READY -> Icon(Icons.Default.Schedule, "Ready")
                else -> Icon(Icons.Default.Warning, "Can't send", tint = MaterialTheme.colorScheme.error)
            }
        },
        headlineContent = { Text(student?.name ?: "Unknown ID: ${scan.studentId ?: "none"}") },
        supportingContent = {
            Text(
                row.error ?: when (row.status) {
                    RowStatus.SENT -> "Sent • ${scan.score}/${scan.maxScore}"
                    RowStatus.READY -> "${student?.email} • ${scan.score}/${scan.maxScore}"
                    RowStatus.NO_EMAIL -> "No email on file"
                    RowStatus.NO_STUDENT -> "Not in roster. Fix the ID in review, or import the student."
                },
                color = if (row.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
    HorizontalDivider()
}