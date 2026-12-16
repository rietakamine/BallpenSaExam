package com.rietakamine.ballpensaexam.ui.review

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.domain.model.ScanStatus
import com.rietakamine.ballpensaexam.omr.OmrConfig
import com.rietakamine.ballpensaexam.omr.template.WarpGeometry
import com.rietakamine.ballpensaexam.data.local.entity.choiceCount
import com.rietakamine.ballpensaexam.data.local.entity.sheetSpec
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.ui.common.KeySetPicker
import com.rietakamine.ballpensaexam.ui.common.ScoreBreakdown
import java.io.File
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewDetailScreen(
    onBack: () -> Unit,
    vm: ReviewDetailViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val detail by vm.ui.collectAsStateWithLifecycle()
    val verified = detail?.scan?.status == ScanStatus.VERIFIED
    var tab by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(detail?.student?.name ?: "Unknown student") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    if (!verified) {
                        IconButton(onClick = { vm.markChecked(onBack) }) {
                            Icon(Icons.Default.Check, "Mark as checked")
                        }
                    }
                },
            )
        },
    ) { padding ->
        val d = detail ?: return@Scaffold
        Column(Modifier.padding(padding)) {
            if (verified) {
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Row(
                        Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Verified", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = {
                            vm.reviewAgain {
                                scope.launch { snackbar.showSnackbar("Moved back to the review queue.") }
                            }
                        }) { Text("Review again") }
                    }
                }
            }
            Text(
                "Score ${d.scan.score}/${d.scan.maxScore}",
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            if (d.setup.keySets.size > 1) {
                KeySetPicker(
                    keySets = d.setup.keySets,
                    selectedId = d.scan.keySetId,
                    onSelect = vm::setKeySet,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Result") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Overlay") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Answers") })
            }
            when (tab) {
                0 -> SummaryTab(d)
                1 -> OverlayTab(d)
                else -> AnswersTab(d, vm)
            }
        }
    }
}

@Composable
private fun OverlayTab(d: ScanDetailUi) {
    var showGrid by remember { mutableStateOf(false) }
    var showMarkers by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ZoomableBox(Modifier.weight(1f)) {
            SheetOverlayView(
                imagePath = d.scan.imagePath,
                spec = remember(d.exam) { d.exam.sheetSpec() },
                grid = d.grid,
                questionCount = d.exam.questionCount,
                answers = d.scan.answers,
                key = d.key,
                studentId = d.scan.studentId,
                shaded = d.shaded,
                showGrid = showGrid,
                showMarkers = showMarkers,
            )
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = showGrid, onCheckedChange = { showGrid = it })
            Spacer(Modifier.width(8.dp))
            Text("Bubble grid")
            Spacer(Modifier.width(16.dp))
            Switch(checked = showMarkers, onCheckedChange = { showMarkers = it })
            Spacer(Modifier.width(8.dp))
            Text("Marker positions")
        }
        Text(
            "Bubble centres located on printed circles: ${(d.grid.locatedShare * 100).toInt()}%\n" +
                    "Green = correct • Red = wrong • Purple = correct answer not shaded • Orange = multiple (shaded only) • " +
                    "Yellow = no shade • Pink = student ID / key version • Pinch to zoom",
            Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
/** Pinch-zoom and pan, centred. Zoom is clamped to 1x6x. */
@Composable
private fun ZoomableBox(modifier: Modifier, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    val maxX = size.width * (scale - 1) / 2f
                    val maxY = size.height * (scale - 1) / 2f
                    offset = Offset(
                        (offset.x + pan.x).coerceIn(-maxX, maxX),
                        (offset.y + pan.y).coerceIn(-maxY, maxY),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.graphicsLayer {
                scaleX = scale; scaleY = scale
                translationX = offset.x; translationY = offset.y
            },
        ) { content() }
    }
}

@Composable
private fun AnswersTab(d: ScanDetailUi, vm: ReviewDetailViewModel) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { StudentIdEditor(d, onApply = vm::setStudentId) }
        itemsIndexed(d.scan.answers.take(d.exam.questionCount)) { index, given ->
            AnswerRow(
                number = index + 1,
                given = given,
                key = d.key,
                choiceCount = d.exam.choiceCount,
                onSelect = { vm.setAnswer(index + 1, it) },
            )
        }
    }
}

@Composable
private fun StudentIdEditor(d: ScanDetailUi, onApply: (String) -> Unit) {
    var text by remember(d.scan.studentId) { mutableStateOf(d.scan.studentId.orEmpty()) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.filter(Char::isLetterOrDigit) },
            label = { Text("Student ID") },
            supportingText = {
                val unreadable = '?' in text
                Text(
                    when {
                        unreadable -> "Contains an unreadable digit (?)"
                        d.student != null -> d.student.name
                        else -> "Not in roster"
                    }
                )
            },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Button(onClick = { onApply(text) }, enabled = text != d.scan.studentId.orEmpty()) { Text("Apply") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnswerRow(number: Int, given: Int, key: AnswerKey, choiceCount: Int, onSelect: (Int) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$number", Modifier.width(32.dp), style = MaterialTheme.typography.titleMedium)
            repeat(choiceCount) { choice ->
                FilterChip(
                    selected = given == choice,
                    onClick = { onSelect(choice) },
                    label = { Text(('A' + choice).toString()) },
                )
            }
        }
        if (!key.accepts(number - 1, given)) {
            val reason = when (given) {
                AnswerMark.MULTIPLE -> "multiple marks"
                AnswerMark.BLANK -> "blank"
                else -> "wrong"
            }
            Text(
                "$reason • key ${key.label(number - 1)}",
                Modifier.padding(start = 40.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
@Composable
private fun SummaryTab(d: ScanDetailUi) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val keyName = d.setup.keySets.firstOrNull { it.id == d.scan.keySetId }?.name.orEmpty()
        Text("ID ${d.scan.studentId ?: "none"} • $keyName", style = MaterialTheme.typography.bodyMedium)
        ScoreBreakdown(d.report)
    }
}