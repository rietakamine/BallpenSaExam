package com.rietakamine.ballpensaexam.ui.review

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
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
fun ReviewScreen(
    onBack: () -> Unit,
    onOpenScan: (Long) -> Unit,
    vm: ReviewViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val staged by vm.staged.collectAsStateWithLifecycle()
    val flagged = staged.count { it.needsReview }
    var confirmVerify by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Review (${staged.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
        bottomBar = {
            if (staged.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(onClick = { confirmDiscard = true }) { Text("Discard all") }
                    Button(
                        onClick = { if (flagged > 0) confirmVerify = true else vm.verifyAll() },
                        modifier = Modifier.weight(1f),
                    ) { Text("Verify all (${staged.size})") }
                }
            }
        },
    ) { padding ->
        if (staged.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Nothing waiting for review.")
            }
        } else {
            LazyColumn(Modifier.padding(padding)) {
                items(staged, key = { it.scan.id }) { item ->
                    val scan = item.scan
                    ListItem(
                        modifier = Modifier.clickable { onOpenScan(scan.id) },
                        leadingContent = {
                            if (item.needsReview) {
                                Icon(Icons.Default.Warning, "Needs review", tint = MaterialTheme.colorScheme.error)
                            }
                        },
                        headlineContent = {
                            Text(item.student?.name ?: "Unknown ID: ${scan.studentId ?: "none"}")
                        },
                        supportingContent = {
                            Text("ID ${scan.studentId ?: "-"} • ${scan.score}/${scan.maxScore}")
                        },
                        trailingContent = {
                            IconButton(onClick = { vm.discard(scan) }) { Icon(Icons.Default.Close, "Discard") }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    if (confirmVerify) {
        AlertDialog(
            onDismissRequest = { confirmVerify = false },
            title = { Text("$flagged scan(s) still flagged") },
            text = { Text("They have an unknown student ID or something that needs a check. Verify anyway?") },
            confirmButton = { TextButton(onClick = { confirmVerify = false; vm.verifyAll() }) { Text("Verify") } },
            dismissButton = { TextButton(onClick = { confirmVerify = false }) { Text("Review first") } },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard all scans in the queue?") },
            text = { Text("This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; vm.discardAll() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancel") } },
        )
    }
}