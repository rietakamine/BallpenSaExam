package com.rietakamine.ballpensaexam.ui.keys

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.domain.key.KeyFormat
import com.rietakamine.ballpensaexam.domain.key.KeyParser
import com.rietakamine.ballpensaexam.domain.key.ParsedKey
import com.rietakamine.ballpensaexam.domain.model.formatPoints
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.ui.common.readTextFromUri
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyEditorScreen(
    onBack: () -> Unit,
    onScanKeySheet: () -> Unit,
    vm: KeyEditorViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showImport by remember { mutableStateOf(false) }
    var showMany by remember { mutableStateOf(false) }
    var editingQuestion by remember { mutableStateOf<Int?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }

    BackHandler(enabled = state.dirty) { confirmDiscard = true }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
            vm.noticeShown()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.keySetName, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${state.answeredCount} / ${state.masks.size} set • ${state.totalPoints.formatPoints()} pts max",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (state.dirty) confirmDiscard = true else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onScanKeySheet) { Icon(Icons.Default.CameraAlt, "Scan key sheet") }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(vm.asText()))
                        scope.launch { snackbar.showSnackbar("Key copied as text.") }
                    }) { Icon(Icons.Default.ContentCopy, "Copy key as text") }
                    IconButton(onClick = { showImport = true }) { Icon(Icons.Default.ContentPaste, "Import key") }
                },
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                state.errors.forEach {
                    Text("• $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (!state.isComplete) {
                    Text("Scanning stays off until every question has an answer.", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { vm.save(onBack) }, enabled = state.dirty, modifier = Modifier.fillMaxWidth()) {
                    Text("Save key")
                }
            }
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        val defaultText = PointKind.CORRECT.defaultText

        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
            item {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Tap one letter per question (two = either accepted). The box on the right is the points " +
                                "for a correct answer (blank = $defaultText). Tap the line under a question to add points " +
                                "for an other answer (negative = penalty) or just for attempting it.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { showMany = true }) { Text("Set points for many") }
                        Text("${state.customCount} custom", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            itemsIndexed(state.masks) { index, mask ->
                KeyRow(
                    number = index + 1,
                    choiceCount = state.choiceCount,
                    mask = mask,
                    correctText = state.correctTexts[index],
                    otherText = state.otherTexts[index],
                    attemptText = state.attemptTexts[index],
                    correctInvalid = state.invalidCorrect(index),
                    extrasInvalid = state.invalidExtras(index),
                    onToggle = { vm.toggle(index, it) },
                    onCorrect = { vm.setCorrectPoints(index, it) },
                    onExtras = { editingQuestion = index },
                )
            }
        }
    }

    if (showImport) {
        ImportKeyDialog(
            questionCount = state.masks.size,
            choiceCount = state.choiceCount,
            onDismiss = { showImport = false },
            onApply = { masks, points -> vm.applyImport(masks, points); showImport = false },
        )
    }

    if (showMany) {
        SetPointsDialog(questionCount = state.masks.size, onDismiss = { showMany = false }, onApply = vm::applyPoints)
    }

    editingQuestion?.let { i ->
        QuestionPointsDialog(
            number = i + 1,
            correct = state.correctTexts[i],
            other = state.otherTexts[i],
            attempt = state.attemptTexts[i],
            onDismiss = { editingQuestion = null },
            onSave = { c, o, a -> vm.setQuestionPoints(i, c, o, a) },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your edits to this key haven't been saved.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onBack() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeyRow(
    number: Int,
    choiceCount: Int,
    mask: Int,
    correctText: String,
    otherText: String,
    attemptText: String,
    correctInvalid: Boolean,
    extrasInvalid: Boolean,
    onToggle: (Int) -> Unit,
    onCorrect: (String) -> Unit,
    onExtras: () -> Unit,
) {
    val hasExtras = otherText.isNotBlank() || attemptText.isNotBlank()
    val extrasLabel = if (!hasExtras) "+ other / attempted points" else buildList {
        if (otherText.isNotBlank()) add("other answer ${if (otherText.startsWith("-")) otherText else "+$otherText"}")
        if (attemptText.isNotBlank()) add("attempted +$attemptText")
    }.joinToString(" · ")

    Column {
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("$number", Modifier.width(28.dp), style = MaterialTheme.typography.titleMedium)
            repeat(choiceCount) { c ->
                FilterChip(
                    selected = ((mask shr c) and 1) == 1,
                    onClick = { onToggle(c) },
                    label = { Text(('A' + c).toString()) },
                )
            }
            Spacer(Modifier.weight(1f))
            PointsField(correctText, PointKind.CORRECT.defaultText, correctInvalid, onCorrect)
        }
        Text(
            extrasLabel,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onExtras).padding(start = 28.dp, top = 2.dp, bottom = 6.dp),
            style = MaterialTheme.typography.labelSmall,
            color = when {
                extrasInvalid -> MaterialTheme.colorScheme.error
                hasExtras -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            },
        )
    }
}

/** Compact points box. Empty = the dimmed default is shown and used. */
@Composable
private fun PointsField(value: String, defaultText: String, invalid: Boolean, onChange: (String) -> Unit) {
    val borderColor = when {
        invalid -> MaterialTheme.colorScheme.error
        value.isNotEmpty() -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    BasicTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
            .width(56.dp)
            .height(36.dp)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp)),
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize().padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                if (value.isEmpty()) {
                    Text(
                        defaultText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                }
                inner()
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetPointsDialog(
    questionCount: Int,
    onDismiss: () -> Unit,
    onApply: (PointKind, String, String) -> String?,
) {
    var kind by remember { mutableStateOf(PointKind.CORRECT) }
    var points by remember { mutableStateOf("") }
    var spec by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set points for many") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PointKind.entries.forEach {
                        FilterChip(selected = kind == it, onClick = { kind = it; error = null }, label = { Text(it.short) })
                    }
                }
                OutlinedTextField(
                    value = points,
                    onValueChange = { points = it.filter { c -> c.isDigit() || c in ".,-" }; error = null },
                    label = { Text("Points") },
                    supportingText = {
                        Text(
                            when (kind) {
                                PointKind.CORRECT -> "For a correct answer. Blank = back to ${kind.defaultText}."
                                PointKind.OTHER -> "When a different choice is marked. Negative = penalty, e.g. -0.25. Blank = 0."
                                PointKind.ATTEMPT -> "Bonus for marking any answer, right or wrong. Blank = 0."
                            }
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = spec,
                    onValueChange = { spec = it; error = null },
                    label = { Text("Questions") },
                    supportingText = { Text("Blank = all $questionCount. Or e.g. 1-10, 15, 20-25.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val problem = onApply(kind, points, spec)
                if (problem == null) onDismiss() else error = problem
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun QuestionPointsDialog(
    number: Int,
    correct: String,
    other: String,
    attempt: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> String?,
) {
    var c by remember { mutableStateOf(correct) }
    var o by remember { mutableStateOf(other) }
    var a by remember { mutableStateOf(attempt) }
    var error by remember { mutableStateOf<String?>(null) }

    @Composable
    fun field(value: String, label: String, hint: String, onChange: (String) -> Unit) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it.filter { ch -> ch.isDigit() || ch in ".,-" }); error = null },
            label = { Text(label) },
            supportingText = { Text(hint) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Question $number points") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                field(c, "Correct answer", "Blank = ${PointKind.CORRECT.defaultText}") { c = it }
                field(o, "Other answer", "A different choice is marked. Negative = penalty. Blank = 0.") { o = it }
                field(a, "Attempted", "Bonus for marking any answer, right or wrong. Blank = 0.") { a = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val problem = onSave(c, o, a)
                if (problem == null) onDismiss() else error = problem
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ImportKeyDialog(
    questionCount: Int,
    choiceCount: Int,
    onDismiss: () -> Unit,
    onApply: (List<Int>, List<Double?>) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }

    val parsed: ParsedKey? = remember(text, questionCount, choiceCount) {
        if (text.isBlank()) null else KeyParser.parse(text, questionCount, choiceCount)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { readTextFromUri(context, uri)?.let { text = it } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import answer key") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Examples: ABCDADADEDDAD, A B C D, \"1. A  2-B\", \"1.A 2pts  2.B 1pts\", or AB to accept either A or B.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6,
                    label = { Text("Key text") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { clipboard.getText()?.text?.let { text = it } }) { Text("Paste") }
                    OutlinedButton(onClick = { picker.launch(arrayOf("text/*", "application/octet-stream")) }) {
                        Text("Open file")
                    }
                }
                parsed?.let { ImportPreview(it, questionCount) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.takeIf { it.isValid }?.let { onApply(it.masks, it.points) } },
                enabled = parsed?.isValid == true,
            ) { Text("Use this key") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ImportPreview(p: ParsedKey, questionCount: Int) {
    val read = p.masks.count { it != 0 }
    Text(
        "Format: ${p.format.label()} • $read / $questionCount answers read",
        style = MaterialTheme.typography.bodyMedium,
    )
    val withPoints = p.points.count { it != null }
    if (withPoints > 0) Text("$withPoints question(s) with custom points", style = MaterialTheme.typography.bodySmall)
    if (p.problems.isEmpty()) {
        Text("Looks good.", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
    } else {
        p.problems.take(6).forEach {
            Text("• ${it.message}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (p.problems.size > 6) Text("…and ${p.problems.size - 6} more", style = MaterialTheme.typography.bodySmall)
    }
    val line = KeyParser.format(p.masks)
    Text(
        if (' ' in line) line else line.chunked(5).joinToString(" "),
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodyMedium,
    )
}

private fun KeyFormat.label() = when (this) {
    KeyFormat.NUMBERED -> "numbered list"
    KeyFormat.PER_ITEM -> "one per question"
    KeyFormat.COMPACT -> "letters in a row"
    KeyFormat.EMPTY -> "empty"
}