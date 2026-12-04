package com.rietakamine.ballpensaexam.ui.sheet

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.sheet.SheetLayout
import com.rietakamine.ballpensaexam.sheet.SheetOptions
import com.rietakamine.ballpensaexam.sheet.SheetPdfGenerator
import com.rietakamine.ballpensaexam.omr.template.CustomSheetLayout
import com.rietakamine.ballpensaexam.omr.template.CustomSheetRenderer
import com.rietakamine.ballpensaexam.omr.template.CustomSheetSettings
import com.rietakamine.ballpensaexam.omr.template.SheetTemplate
import com.rietakamine.ballpensaexam.ui.common.CustomSheetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetGeneratorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var template by rememberSaveable { mutableStateOf(TemplateType.ZIPGRADE) }
    var questionCount by rememberSaveable { mutableStateOf(20) }
    var choiceCount by rememberSaveable { mutableStateOf(4) }
    var customIdDigits by rememberSaveable { mutableStateOf(5) }
    var customKeyVersions by rememberSaveable { mutableStateOf(0) }
    var customRows by rememberSaveable { mutableStateOf(10) }
    var busy by remember { mutableStateOf(false) }

    // Switching sheet type can lower the limits (60 -> 50 questions, A-E -> A-D), so clamp every read.
    val maxQuestions = template.maxQuestions
    val maxChoices = template.choicesPerQuestion
    val effectiveQuestions = questionCount.coerceIn(1, maxQuestions)
    val effectiveChoices = choiceCount.coerceIn(SheetTemplate.MIN_CHOICES, maxChoices)
    val options = SheetOptions(template, effectiveQuestions, effectiveChoices)

    // BSE sheets: the layout is rebuilt whenever an option changes; null for the fixed sheets.
    val customSettings = CustomSheetSettings(
        choices = effectiveChoices,
        idDigits = customIdDigits,
        keyVersions = customKeyVersions,
        rowsPerBlock = customRows,
    )
    val customLayout = remember(template, effectiveQuestions, customSettings) {
        if (template == TemplateType.CUSTOM) CustomSheetLayout(customSettings.toParams(effectiveQuestions)) else null
    }

    val pdfGenerator = remember { SheetPdfGenerator() }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    if (customLayout != null) {
                        runCatching {
                            val stream = context.contentResolver.openOutputStream(uri, "wt")
                                ?: error("Could not open the destination file.")
                            stream.use { CustomSheetRenderer.writePdf(customLayout, it) }
                        }
                    } else {
                        pdfGenerator.writeTo(context, uri, options)
                    }
                }
                busy = false
                snackbar.showSnackbar(
                    result.fold(
                        onSuccess = { "Answer sheet saved." },
                        onFailure = { "Export failed: ${it.message}" },
                    )
                )
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Make an answer sheet") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---- Sheet type ---------------------------------------------------------
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Sheet type", style = MaterialTheme.typography.titleMedium)
                Column(Modifier.selectableGroup()) {
                    SHEET_TYPES.forEach { type ->
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(template == type, role = Role.RadioButton) { template = type }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = template == type, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(type.styleName(), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    type.styleSummary(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // ---- Choices ------------------------------------------------------------
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choices per question", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (SheetTemplate.MIN_CHOICES..maxChoices).forEach { n ->
                        FilterChip(
                            selected = effectiveChoices == n,
                            onClick = { choiceCount = n },
                            label = { Text(choiceLabel(n)) },
                        )
                    }
                }
            }

            // ---- Custom sheet options ----------------------------------------------
            if (template == TemplateType.CUSTOM) {
                CustomSheetOptions(
                    settings = customSettings,
                    showChoices = false,
                    onChange = {
                        customIdDigits = it.idDigits
                        customKeyVersions = it.keyVersions
                        customRows = it.rowsPerBlock
                    },
                )
            }

            // ---- Questions ----------------------------------------------------------
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Questions (1\u2013$maxQuestions)", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = { questionCount = (effectiveQuestions - 1).coerceAtLeast(1) },
                        enabled = effectiveQuestions > 1,
                    ) { Icon(Icons.Default.Remove, "Fewer questions") }
                    Text(
                        "$effectiveQuestions",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.width(56.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    IconButton(
                        onClick = { questionCount = (effectiveQuestions + 1).coerceAtMost(maxQuestions) },
                        enabled = effectiveQuestions < maxQuestions,
                    ) { Icon(Icons.Default.Add, "More questions") }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QUICK_COUNTS.filter { it <= maxQuestions }.forEach { n ->
                        FilterChip(
                            selected = effectiveQuestions == n,
                            onClick = { questionCount = n },
                            label = { Text("$n") },
                        )
                    }
                }
                Slider(
                    value = effectiveQuestions.toFloat(),
                    onValueChange = { questionCount = it.roundToInt() },
                    valueRange = 1f..maxQuestions.toFloat(),
                    steps = maxQuestions - 2,
                )
            }

            // ---- Preview ------------------------------------------------------------
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Preview", style = MaterialTheme.typography.titleMedium)
                if (customLayout != null) CustomSheetPreview(customLayout) else SheetPreview(options, pdfGenerator)
            }

            Text(
                "A4 page. When you print, choose \"${SheetLayout.PRINT_NOTE}\" and turn off any fit to page option, or the scanner may not recognise the sheet.",
                style = MaterialTheme.typography.bodyMedium,
            )

            Button(
                onClick = { picker.launch(suggestedFileName(template, effectiveQuestions, effectiveChoices)) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (busy) "Saving\u2026" else "Export PDF") }
        }
    }
}

/** Draws the sheet with the same code that writes the PDF, so the preview is what prints. */
@Composable
private fun SheetPreview(options: SheetOptions, generator: SheetPdfGenerator) {
    val plan = remember(options) { SheetLayout.build(options) }
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(plan.page.widthPt.toFloat() / plan.page.heightPt)
            .background(Color.White)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        val canvas = drawContext.canvas.nativeCanvas
        val s = size.width / plan.page.widthPt
        canvas.save()
        canvas.scale(s, s)
        generator.draw(canvas, plan)
        canvas.restore()
    }
}

/** Same drawing code and page fit as the PDF, so what shows here is what prints. */
@Composable
private fun CustomSheetPreview(layout: CustomSheetLayout) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(CustomSheetRenderer.PAGE_WIDTH_PT.toFloat() / CustomSheetRenderer.PAGE_HEIGHT_PT)
            .background(Color.White)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        val canvas = drawContext.canvas.nativeCanvas
        val s = size.width / CustomSheetRenderer.PAGE_WIDTH_PT
        canvas.save()
        canvas.scale(s, s)
        canvas.translate(CustomSheetRenderer.PAGE_MARGIN_PT, CustomSheetRenderer.PAGE_MARGIN_PT)
        CustomSheetRenderer.draw(canvas, layout, CustomSheetRenderer.fitScale(layout))
        canvas.restore()
    }
}

private val SHEET_TYPES = listOf(TemplateType.ZIPGRADE, TemplateType.EVALBEE, TemplateType.CUSTOM)
private val QUICK_COUNTS = listOf(10, 20, 30, 40, 50, 60, 100)

private fun TemplateType.styleName(): String = when (this) {
    TemplateType.ZIPGRADE -> "Standard (ZipGrade)"
    TemplateType.EVALBEE -> "Compact (EvalBee)"
    TemplateType.CUSTOM -> "BSE"
}

private fun TemplateType.styleSummary(): String = when (this) {
    TemplateType.ZIPGRADE -> "Up to 50 questions, A\u2013C, A\u2013D or A\u2013E, with a version strip"
    TemplateType.EVALBEE -> "Up to 60 questions, A\u2013C, A\u2013D or A\u2013E, fits more per page"
    TemplateType.CUSTOM -> "Up to 100 questions; any ID length is accepted. Choose the ID columns and version strip. Short quizzes print small"
}

private fun choiceLabel(count: Int): String = "A\u2013${'A' + (count - 1)}"

private fun suggestedFileName(template: TemplateType, questionCount: Int, choiceCount: Int): String {
    val slug = "answer-sheet"
    val style = when (template) {
        TemplateType.EVALBEE -> "evalbee"
        TemplateType.CUSTOM -> "bse"
        TemplateType.ZIPGRADE -> "zipgrade"
    }
    val letters = "abcde".take(choiceCount)
    return "$slug-$style-${questionCount}q-$letters.pdf"
}