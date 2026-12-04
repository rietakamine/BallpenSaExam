package com.rietakamine.ballpensaexam.ui.keys

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.data.local.entity.KeySetEntity
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import kotlinx.coroutines.launch

private class KeySetDialogState(val editing: KeySetEntity?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeySetsScreen(
    onBack: () -> Unit,
    onEditKey: (Long) -> Unit,
    vm: KeySetsViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<KeySetDialogState?>(null) }
    var deleting by remember { mutableStateOf<KeySetEntity?>(null) }
    val versionChoices = state.keyVersionChoices
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportingKey by remember { mutableStateOf<KeySetEntity?>(null) }
    val keySheetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val key = exportingKey
        exportingKey = null
        if (uri != null && key != null) {
            vm.exportKeySheet(context, uri, key) { result ->
                scope.launch {
                    snackbar.showSnackbar(
                        result.fold(
                            onSuccess = { "Answer key sheet saved." },
                            onFailure = { "Export failed: ${it.message}" },
                        )
                    )
                }
            }
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Answer keys") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { dialog = KeySetDialogState(null) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Add key") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Text(
                        if (versionChoices > 0) {
                            "Students bubble a Key Version letter on ZipGrade sheets. The key linked to that " +
                                    "letter grades the sheet automatically. Without a match, the key chosen in the " +
                                    "scanner is used."
                        } else {
                            "EvalBee sheets have no key bubble. Choose the key in the scanner before scanning " +
                                    "each stack, or switch a scan's key in review."
                        },
                        Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Don't go below 0", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "If penalties push a score negative, report 0 instead.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(checked = state.floorAtZero, onCheckedChange = vm::setFloor)
                    }
                }
            }
            items(state.keySets, key = { it.keySet.id }) { item ->
                val k = item.keySet
                val complete = item.answeredCount == state.questionCount
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(k.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${item.answeredCount} / ${state.questionCount} answers set",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (complete) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.error,
                        )
                        if (versionChoices > 0) {
                            Text(
                                k.versionIndex?.let { "Sheet key version ${'A' + it}" } ?: "No sheet key version",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { onEditKey(k.id) }) { Text("Edit answers") }
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    val clean = { s: String -> s.filter { it.isLetterOrDigit() || it == ' ' }.trim().replace(' ', '_') }
                                    exportingKey = k
                                    keySheetLauncher.launch(
                                        "${clean(state.examName).ifEmpty { "exam" }}_${clean(k.name).ifEmpty { "key" }}_key_sheet.pdf"
                                    )
                                },
                                enabled = item.answeredCount > 0,
                            ) { Icon(Icons.Default.Download, "Export answer key sheet") }
                            IconButton(onClick = { dialog = KeySetDialogState(k) }) {
                                Icon(Icons.Default.Settings, "Key settings")
                            }
                            IconButton(onClick = { deleting = k }, enabled = state.keySets.size > 1) {
                                Icon(Icons.Default.Delete, "Delete key")
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    dialog?.let { d ->
        val editing = d.editing
        val taken = state.keySets
            .filter { it.keySet.id != editing?.id }
            .mapNotNull { it.keySet.versionIndex }
            .toSet()
        val firstFree = (0 until versionChoices).firstOrNull { it !in taken }
        KeySetDialog(
            title = if (editing == null) "Add answer key" else "Key settings",
            initialName = editing?.name ?: "Key ${'A' + state.keySets.size}",
            initialVersion = if (editing == null) firstFree else editing.versionIndex,
            versionChoices = versionChoices,
            taken = taken,
            onDismiss = { dialog = null },
            onConfirm = { name, version ->
                if (editing == null) vm.add(name, version) else vm.update(editing, name, version)
                dialog = null
            },
        )
    }

    deleting?.let { k ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${k.name}?") },
            text = { Text("Scans graded with it will switch to the first key and be re-graded.") },
            confirmButton = { TextButton(onClick = { deleting = null; vm.delete(k) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeySetDialog(
    title: String,
    initialName: String,
    initialVersion: Int?,
    versionChoices: Int,
    taken: Set<Int>,
    onDismiss: () -> Unit,
    onConfirm: (String, Int?) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var version by remember { mutableStateOf(initialVersion) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Key name") }, singleLine = true)
                if (versionChoices > 0) {
                    Text("Used when the sheet's Key Version bubble is:", style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = version == null, onClick = { version = null }, label = { Text("None") })
                        repeat(versionChoices) { i ->
                            FilterChip(
                                selected = version == i,
                                onClick = { version = i },
                                enabled = i !in taken,
                                label = { Text(('A' + i).toString()) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim(), version) }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}