@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.rietakamine.ballpensaexam.ui.analysis

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.domain.analysis.ItemStat
import com.rietakamine.ballpensaexam.domain.analysis.KeySetAnalysis
import com.rietakamine.ballpensaexam.domain.analysis.ScoreStats
import com.rietakamine.ballpensaexam.domain.analysis.SectionStat
import com.rietakamine.ballpensaexam.domain.model.formatPoints
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import kotlinx.coroutines.launch
import java.util.Locale

private val ITEM_W = 44.dp
private val KEY_W = 56.dp
private val CHOICE_W = 44.dp
private val BLANK_W = 52.dp
private val MULTI_W = 52.dp
private val CORRECT_W = 64.dp
private val PERCENT_W = 64.dp
private val DISC_W = 56.dp
private val ROW_H = 44.dp

/** A discrimination index below this is weak: the item doesn't separate strong from weak learners. */
private const val WEAK_DISCRIMINATION = 0.20

@Composable
fun ItemAnalysisScreen(
    onBack: () -> Unit,
    vm: ItemAnalysisViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val hScroll = rememberScrollState() // shared, so the header and every row scroll together

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            vm.exportCsv(uri) { result ->
                scope.launch {
                    snackbar.showSnackbar(
                        result.fold(
                            onSuccess = { "Item analysis exported." },
                            onFailure = { "Export failed: ${it.message}" },
                        )
                    )
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Item analysis") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    TextButton(
                        enabled = state.overall != null,
                        onClick = {
                            val base = state.examName.filter { it.isLetterOrDigit() || it == ' ' }
                                .trim().replace(' ', '_').ifEmpty { "exam" }
                            exportLauncher.launch("${base}_item_analysis.csv")
                        },
                    ) { Text("Export CSV") }
                },
            )
        },
    ) { padding ->
        val overall = state.overall
        when {
            state.loading -> Box(Modifier.padding(padding).fillMaxSize(), Alignment.Center) {
                CircularProgressIndicator()
            }
            overall == null || state.keySets.isEmpty() -> Box(Modifier.padding(padding).fillMaxSize(), Alignment.Center) {
                Text(
                    "No verified scans yet. Verify scans in the review queue to see the analysis.",
                    Modifier.padding(32.dp),
                    textAlign = TextAlign.Center,
                )
            }
            else -> {
                val current = state.keySets.firstOrNull { it.id == selectedId } ?: state.keySets.first()
                LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(16.dp)) {
                    if (state.sections.size > 1) {
                        item {
                            SectionFilterRow(
                                sections = state.sections,
                                selected = state.selected,
                                onToggle = vm::toggleSection,
                                onClear = vm::clearSections,
                                modifier = Modifier.padding(bottom = 12.dp),
                            )
                        }
                    }
                    item {
                        val label = if (state.selected.isEmpty()) null
                        else state.sections.filter { it.sectionId in state.selected }.joinToString(", ") { it.name }
                        SummaryCard(overall, label, Modifier.padding(bottom = 12.dp))
                    }
                    // The comparison only makes sense while looking at everyone.
                    if (state.sections.size > 1 && state.selected.isEmpty()) {
                        item { SectionCard(state.sections, Modifier.padding(bottom = 12.dp)) }
                    }
                    item {
                        TableIntro(
                            keySets = state.keySets,
                            selectedId = current.id,
                            onSelect = { selectedId = it },
                            examinees = current.examinees,
                        )
                    }
                    stickyHeader { HeaderRow(state.choices, hScroll) }
                    items(current.items, key = { it.question }) { ItemRow(it, state.choices, hScroll) }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(stats: ScoreStats, sectionName: String?, modifier: Modifier = Modifier) {
    ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(
                    if (sectionName == null) "Mean Percentage Score" else "Mean Percentage Score • $sectionName",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stats.meanPercentage.pct() + "%", style = MaterialTheme.typography.displaySmall)
                Text(
                    "${stats.examinees} learner(s) • mean score " +
                        "${stats.meanScore.formatPoints()} / ${stats.meanMaxScore.formatPoints()}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(Modifier.fillMaxWidth()) {
                Stat("Highest", stats.highestPercent.f1() + "%", Modifier.weight(1f))
                Stat("Lowest", stats.lowestPercent.f1() + "%", Modifier.weight(1f))
                Stat("Median", stats.medianPercent.f1() + "%", Modifier.weight(1f))
                Stat("Std dev", stats.stdDevPercent.f1(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SectionFilterRow(
    sections: List<SectionStat>,
    selected: Set<Long?>,
    onToggle: (Long?) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Sections (tap to select more than one)", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selected.isEmpty(),
                onClick = onClear,
                label = { Text("All") },
            )
            sections.forEach { s ->
                FilterChip(
                    selected = s.sectionId in selected,
                    onClick = { onToggle(s.sectionId) },
                    label = { Text("${s.name} (${s.examinees})") },
                )
            }
        }
    }
}

@Composable
private fun SectionCard(sections: List<SectionStat>, modifier: Modifier = Modifier) {
    ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("MPS by section", style = MaterialTheme.typography.titleMedium)
            sections.forEach { s ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = MaterialTheme.typography.bodyLarge)
                        Text("${s.examinees} learner(s)", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(s.meanPercentage.pct() + "%", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun TableIntro(
    keySets: List<KeySetAnalysis>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    examinees: Int,
) {
    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Item analysis", style = MaterialTheme.typography.titleMedium)
        if (keySets.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                keySets.forEach { set ->
                    FilterChip(
                        selected = set.id == selectedId,
                        onClick = { onSelect(set.id) },
                        label = { Text("${set.name} (${set.examinees})") },
                    )
                }
            }
        }
        Text(
            "Based on $examinees verified learner(s). A–E show how many picked each choice; the correct " +
                "choice is highlighted. Blank and multiple marks are counted separately. " +
                "% is the share who got the item right. D compares the top and bottom 27% of learners " +
                "(below 0.20 is weak, negative means check the key). Swipe sideways to see all columns.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun HeaderRow(choices: Int, hScroll: ScrollState) {
    TableRow(hScroll, MaterialTheme.colorScheme.surfaceVariant) {
        Cell("Item", ITEM_W, bold = true)
        Cell("Key", KEY_W, bold = true)
        repeat(choices) { Cell(('A' + it).toString(), CHOICE_W, bold = true) }
        Cell("Blank", BLANK_W, bold = true)
        Cell("Multi", MULTI_W, bold = true)
        Cell("Correct", CORRECT_W, bold = true)
        Cell("% Right", PERCENT_W, bold = true)
        Cell("D", DISC_W, bold = true)
    }
}

@Composable
private fun ItemRow(item: ItemStat, choices: Int, hScroll: ScrollState) {
    Column {
        TableRow(hScroll, MaterialTheme.colorScheme.surface) {
            Cell(item.question.toString(), ITEM_W)
            Cell(item.keyLabel, KEY_W)
            repeat(choices) { c ->
                val isKey = item.isKey(c)
                Cell(
                    text = item.choiceCounts.getOrElse(c) { 0 }.toString(),
                    width = CHOICE_W,
                    bold = isKey,
                    background = if (isKey) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                )
            }
            Cell(item.blank.toString(), BLANK_W)
            Cell(item.multiple.toString(), MULTI_W)
            Cell(item.correct.toString(), CORRECT_W)
            Cell(item.percentCorrect.f1() + "%", PERCENT_W)
            val d = item.discrimination
            Cell(
                text = d?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                width = DISC_W,
                color = if (d != null && d < WEAK_DISCRIMINATION) MaterialTheme.colorScheme.error else Color.Unspecified,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
    }
}

@Composable
private fun TableRow(hScroll: ScrollState, background: Color, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(background).horizontalScroll(hScroll),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun Cell(
    text: String,
    width: Dp,
    bold: Boolean = false,
    color: Color = Color.Unspecified,
    background: Color = Color.Transparent,
) {
    Box(Modifier.width(width).height(ROW_H).background(background), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else null,
            color = color,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

private fun Double.pct() = String.format(Locale.US, "%.2f", this)
private fun Double.f1() = String.format(Locale.US, "%.1f", this)
