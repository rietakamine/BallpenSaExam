package com.rietakamine.ballpensaexam.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider

private const val GITHUB_USERNAME = "rietakamine"
private const val GITHUB_URL = "https://github.com/$GITHUB_USERNAME"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenCloudSync: () -> Unit = {},
    accountEmail: String? = null,
    vm: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showEmail by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    // While the dialog is open it shows messages itself (a snackbar would sit behind it).
    LaunchedEffect(state.message, showEmail) {
        if (!showEmail) state.message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
        bottomBar = {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconButton(onClick = { uriHandler.openUri(GITHUB_URL) }) {
                    Icon(GithubIcon, contentDescription = "GitHub: $GITHUB_USERNAME")
                }
                Text(
                    GITHUB_USERNAME,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            ListItem(
                modifier = Modifier.clickable(onClick = onOpenCloudSync),
                leadingContent = { Icon(Icons.Default.AccountCircle, null) },
                headlineContent = { Text("Account & cloud sync") },
                supportingContent = { Text(accountEmail ?: "Optional. Sign in to back up and sync.") },
            )
            HorizontalDivider()
            ListItem(
                modifier = Modifier.clickable(enabled = state.loaded) { showEmail = true },
                leadingContent = { Icon(Icons.Default.Email, null) },
                headlineContent = { Text("Email setup") },
                supportingContent = {
                    Text(
                        if (!state.loaded) "Loading…"
                        else state.form.senderEmail.ifBlank { "Not set up yet" },
                    )
                },
            )
            HorizontalDivider()
            // More settings can be added here as extra ListItem rows.
        }
    }

    if (showEmail && state.loaded) {
        EmailSetupDialog(
            state = state,
            vm = vm,
            onDismiss = { showEmail = false; vm.messageShown() },
        )
    }
}

@Composable
private fun EmailSetupDialog(state: SettingsUiState, vm: SettingsViewModel, onDismiss: () -> Unit) {
    var showPassword by remember { mutableStateOf(false) }
    val f = state.form

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Email setup") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Results are sent from your own Gmail account using an App Password " +
                            "(not your normal password). In your Google Account, turn on 2-Step Verification, " +
                            "then search for \"App passwords\", create one, and paste it below.",
                    style = MaterialTheme.typography.bodySmall,
                )

                OutlinedTextField(
                    value = f.senderEmail, onValueChange = vm::onEmail,
                    label = { Text("Your Gmail address") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = f.appPassword, onValueChange = vm::onPassword,
                    label = { Text("App Password") }, singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                if (showPassword) "Hide" else "Show",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = f.senderName, onValueChange = vm::onName,
                    label = { Text("Your name (shown as sender and signature)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                SwitchRow("Attach marked answer sheet", f.attachMarkedSheet, vm::onAttach)
                SwitchRow("Include wrong-answer list in the email", f.includeBreakdown, vm::onBreakdown)

                Text("Server (leave as is for Gmail)", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = f.smtpHost, onValueChange = vm::onHost,
                        label = { Text("SMTP host") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = state.portText, onValueChange = vm::onPort,
                        label = { Text("Port") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(96.dp),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = vm::save, enabled = !state.busy) { Text("Save") }
                    OutlinedButton(onClick = vm::sendTest, enabled = !state.busy) { Text("Send test") }
                    if (state.busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                }

                state.message?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
