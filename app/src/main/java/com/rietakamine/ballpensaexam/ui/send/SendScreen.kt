package com.rietakamine.ballpensaexam.ui.send

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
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
    onOpenScan: (Long) -> Unit = {},
    vm: SendViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmResendAll by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }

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

            if (state.totalCount == 0) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No verified scans yet.\nVerify scans in the review queue first.")
                }
            } else {
                OutlinedTextField(
                    value = state.query, onValueChange = vm::setQuery,
                    placeholder = { Text("Search name, ID or email") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Default.Close, "Clear") }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SendFilter.entries.forEach { f ->
                        FilterChip(
                            selected = state.filter == f,
                            onClick = { vm.setFilter(f) },
                            label = { Text("${f.label} ${state.countOf(f)}") },
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        TextButton(onClick = { sortOpen = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, null)
                            Spacer(Modifier.width(6.dp))
                            Text(state.sort.label)
                        }
                        DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                            SendSort.entries.forEach { o ->
                                DropdownMenuItem(
                                    text = { Text(o.label) },
                                    onClick = { vm.setSort(o); sortOpen = false },
                                    trailingIcon = {
                                        if (o == state.sort) Icon(Icons.Default.Check, null)
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (state.resendableCount > 0) {
                        TextButton(onClick = { confirmResendAll = true }, enabled = !state.sending && state.mailConfigured) {
                            Icon(Icons.Default.Refresh, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Resend ${state.resendableCount} sent")
                        }
                    }
                }
                HorizontalDivider()

                if (state.rows.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No scans match.")
                    }
                } else {
                    LazyColumn {
                        items(state.rows, key = { it.item.scan.id }) { row ->
                            SendListItem(
                                row = row,
                                canResend = !state.sending && state.mailConfigured,
                                onOpen = { onOpenScan(row.item.scan.id) },
                                onResend = { vm.resend(row.item.scan.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmResendAll) {
        AlertDialog(
            onDismissRequest = { confirmResendAll = false },
            title = { Text("Resend ${state.resendableCount} email(s)?") },
            text = {
                Text(
                    "These were already sent. Use this when students didn't get them (for example they went to spam). " +
                            "With more than one account set up, the resend leaves from a different account."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmResendAll = false; vm.resendAllShown() }) { Text("Resend") }
            },
            dismissButton = { TextButton(onClick = { confirmResendAll = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SendListItem(row: SendRow, canResend: Boolean, onOpen: () -> Unit, onResend: () -> Unit) {
    val scan = row.item.scan
    val student = row.item.student
    val score = "${scan.score}/${scan.maxScore} (${"%.1f".format(row.percent)}%)"
    ListItem(
        modifier = Modifier.clickable(onClick = onOpen),
        overlineContent = { Text("Rank #${row.rank}") },
        leadingContent = {
            when {
                row.sendingNow -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                row.error != null ->
                    Icon(Icons.Default.ErrorOutline, "Failed", tint = MaterialTheme.colorScheme.error)
                row.status == RowStatus.SENT ->
                    Icon(Icons.Default.CheckCircle, "Sent", tint = MaterialTheme.colorScheme.primary)
                row.status == RowStatus.READY -> Icon(Icons.Default.Schedule, "Ready")
                else -> Icon(Icons.Default.Warning, "Can't send", tint = MaterialTheme.colorScheme.error)
            }
        },
        headlineContent = { Text(student?.name ?: "Unknown ID: ${scan.studentId ?: "none"}") },
        supportingContent = {
            Text(
                row.error ?: when (row.status) {
                    RowStatus.SENT -> "Sent • $score" + (row.sentVia?.let { " • via $it" } ?: "")
                    RowStatus.READY -> "${student?.email} • $score"
                    RowStatus.NO_EMAIL -> "No email on file • $score"
                    RowStatus.NO_STUDENT -> "Not in roster. Fix the ID in review, or import the student."
                },
                color = if (row.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            if (row.canResend) {
                IconButton(onClick = onResend, enabled = canResend) {
                    Icon(Icons.Default.Refresh, "Resend to ${student?.name}")
                }
            }
        },
    )
    HorizontalDivider()
}