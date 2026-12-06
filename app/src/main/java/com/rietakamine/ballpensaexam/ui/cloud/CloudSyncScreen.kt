package com.rietakamine.ballpensaexam.ui.cloud

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudSyncScreen(
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    vm: CloudSyncViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val picker by vm.picker.collectAsStateWithLifecycle()
    val note by vm.note.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val user = state.user
    val s = state.settings

    LaunchedEffect(note) { note?.let { snackbar.showSnackbar(it); vm.noteShown() } }

    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        vm.onConsentResult(r.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(Unit) {
        vm.consent.collect { consentLauncher.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Account & cloud sync") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---- account ----
            SectionCard("Account") {
                if (user == null) {
                    Text(
                        "You're not signed in. That's fine: everything works and stays saved on this phone. " +
                            "Sign in to back up and sync.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = onSignIn) { Text("Sign in or create account") }
                } else {
                    Text(user.email ?: user.displayName ?: "Signed in", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (user.isGoogle) "Signed in with Google" else "Signed in with email",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = vm::signOut) { Text("Sign out") }
                    Text(
                        "Signing out keeps everything on this phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // ---- subjects and exams ----
            SectionCard("Subjects & exams") {
                Text(
                    "Backs up subjects, exams and answer keys to your account, and brings them to another phone. " +
                        "Scanned sheets and photos stay on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                )
                SwitchRow("Sync automatically", s.examsAuto, enabled = user != null, onChange = vm::setExamsAuto)
                SyncRow(
                    busy = state.sync.examsBusy, enabled = user != null,
                    last = s.lastExamSync, message = state.sync.examsMessage, onSync = vm::syncExams,
                )
                if (user == null) NeedSignIn()
            }

            // ---- students <-> Google Sheet ----
            SectionCard("Students ↔ Google Sheet") {
                val canUseSheets = user?.isGoogle == true
                when {
                    user == null -> NeedSignIn()
                    !canUseSheets -> Text(
                        "Google Sheets needs a Google sign-in. Sign out and continue with Google to use it. " +
                            "(The older \"Sync from Google Sheet\" link in the Students list still works for reading a shared sheet.)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (canUseSheets) {
                    if (s.sheetId.isBlank()) {
                        Text("No sheet chosen yet.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(s.sheetName.ifBlank { "Google Sheet" }, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Students go to a tab called \"Students\" (added if missing). Your other tabs aren't touched. " +
                                "Change a row in the sheet or in the app and Sync brings it across; if both changed, the app wins. " +
                                "Students are never removed from the app by a sync.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = vm::openPicker) { Text(if (s.sheetId.isBlank()) "Choose sheet" else "Change sheet") }
                        if (s.sheetId.isNotBlank()) OutlinedButton(onClick = vm::disconnectSheet) { Text("Disconnect") }
                    }
                    if (s.sheetId.isNotBlank()) {
                        SwitchRow("Sync automatically", s.studentsAuto, enabled = true, onChange = vm::setStudentsAuto)
                        SyncRow(
                            busy = state.sync.studentsBusy, enabled = true,
                            last = s.lastStudentSync, message = state.sync.studentsMessage, onSync = vm::syncStudents,
                        )
                    }
                    TextButton(onClick = vm::allowSheets) { Text("Allow Google Sheets again") }
                }
            }

            Text(
                "Auto-sync runs while the app is open: when you open the app, then a few seconds after each change.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    picker?.let { p ->
        SheetPickerDialog(
            state = p,
            onPick = vm::pickSheet,
            onLink = vm::useLink,
            onCreate = vm::createSheet,
            onClose = vm::closePicker,
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun NeedSignIn() {
    Text(
        "Sign in to use this.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun SyncRow(busy: Boolean, enabled: Boolean, last: Long?, message: String?, onSync: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onSync, enabled = enabled && !busy) { Text("Sync now") }
        if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    }
    if (last != null) {
        Text(
            "Last synced ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last))}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
}

@Composable
private fun SheetPickerDialog(
    state: PickerState,
    onPick: (com.rietakamine.ballpensaexam.data.sync.GoogleSheetsApi.DriveSheet) -> Unit,
    onLink: (String) -> Unit,
    onCreate: () -> Unit,
    onClose: () -> Unit,
) {
    var link by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Choose a sheet") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (state.sheets.isNotEmpty()) {
                    Text("Your Google Sheets", style = MaterialTheme.typography.titleSmall)
                    state.sheets.forEach { sheet ->
                        ListItem(
                            modifier = Modifier.clickable { onPick(sheet) },
                            headlineContent = { Text(sheet.name.ifBlank { "Untitled" }) },
                        )
                    }
                    HorizontalDivider()
                }
                OutlinedTextField(
                    value = link, onValueChange = { link = it },
                    label = { Text("Or paste a sheet link") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = { onLink(link) }, enabled = link.isNotBlank() && !state.loading) { Text("Use this link") }
                HorizontalDivider()
                TextButton(onClick = onCreate, enabled = !state.loading) { Text("Create a new sheet for my students") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
