package com.rietakamine.ballpensaexam.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Delete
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
import com.rietakamine.ballpensaexam.data.settings.MailAccount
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
                        else state.form.usableAccounts.let { acc ->
                            when (acc.size) {
                                0 -> "Not set up yet"
                                1 -> acc[0].email
                                else -> "${acc.size} accounts • ${acc[0].email} first"
                            }
                        },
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
                            "then search for \"App passwords\", create one, and paste it below.\n\n" +
                            "Add more than one account: if one hits its sending limit or gets rejected, " +
                            "the next one is used automatically. Accounts are tried from top to bottom.",
                    style = MaterialTheme.typography.bodySmall,
                )

                f.accounts.forEachIndexed { i, account ->
                    AccountCard(
                        index = i,
                        account = account,
                        portText = state.portTexts.getOrElse(i) { account.smtpPort.toString() },
                        canRemove = f.accounts.size > 1,
                        vm = vm,
                    )
                }
                OutlinedButton(onClick = vm::addAccount, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add another account")
                }

                OutlinedTextField(
                    value = f.senderName, onValueChange = vm::onName,
                    label = { Text("Your name (shown as sender and signature)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                SwitchRow("Attach marked answer sheet", f.attachMarkedSheet, vm::onAttach)
                SwitchRow("Include wrong-answer list in the email", f.includeBreakdown, vm::onBreakdown)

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
private fun AccountCard(
    index: Int,
    account: MailAccount,
    portText: String,
    canRemove: Boolean,
    vm: SettingsViewModel,
) {
    var showPassword by remember { mutableStateOf(false) }
    var showServer by remember { mutableStateOf(false) }

    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (index == 0) "Account 1 (used first)" else "Account ${index + 1} (backup)",
                    Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                )
                if (canRemove) {
                    IconButton(onClick = { vm.removeAccount(index) }) {
                        Icon(Icons.Default.Delete, "Remove account ${index + 1}")
                    }
                }
            }
            OutlinedTextField(
                value = account.email, onValueChange = { vm.onEmail(index, it) },
                label = { Text("Gmail address") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = account.appPassword, onValueChange = { vm.onPassword(index, it) },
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
            TextButton(onClick = { showServer = !showServer }) {
                Text(if (showServer) "Hide server settings" else "Server settings (Gmail by default)")
            }
            if (showServer) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = account.smtpHost, onValueChange = { vm.onHost(index, it) },
                        label = { Text("SMTP host") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = portText, onValueChange = { vm.onPort(index, it) },
                        label = { Text("Port") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(96.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
