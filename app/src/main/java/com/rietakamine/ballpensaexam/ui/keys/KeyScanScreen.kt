package com.rietakamine.ballpensaexam.ui.keys

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.domain.QuestionSet
import com.rietakamine.ballpensaexam.domain.key.KeyParser
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.ui.scanner.CameraPermissionGate
import com.rietakamine.ballpensaexam.ui.scanner.SheetCamera
import kotlinx.coroutines.delay

@Composable
fun KeyScanScreen(
    onBack: () -> Unit,
    onUse: (IntArray) -> Unit,
    vm: KeyScanViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    CameraPermissionGate(onDenied = onBack) {
        val state by vm.state.collectAsStateWithLifecycle()
        val detection by vm.detection.collectAsStateWithLifecycle()

        LaunchedEffect(state.message) {
            if (state.message != null) {
                delay(2_500)
                vm.messageShown()
            }
        }

        Box(Modifier.fillMaxSize()) {
            SheetCamera(
                template = state.template,
                detection = detection,
                onDetection = vm::onDetection,
                captureRequests = vm.captureRequests,
                onPhoto = vm::onPhoto,
                onCaptureFailed = vm::onCaptureFailed,
                modifier = Modifier.fillMaxSize(),
            )
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }
                    Text("Scan key sheet", color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    when {
                        state.locked && state.holdProgress > 0f -> "Hold steady…"
                        state.locked -> "Sheet locked"
                        else -> "Fit all 4 outer corner squares."
                    },
                    color = Color.White,
                    modifier = Modifier.padding(start = 16.dp),
                )
                if (state.locked) {
                    LinearProgressIndicator(
                        progress = { state.holdProgress },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                state.message?.let {
                    Card(Modifier.padding(top = 8.dp)) { Text(it, Modifier.padding(12.dp)) }
                }
            }
            FilledIconButton(
                onClick = vm::onShutterPressed,
                enabled = !state.busy && state.preview == null && state.template != null,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp).size(72.dp),
            ) {
                if (state.busy) CircularProgressIndicator(Modifier.size(32.dp), color = Color.White)
                else Icon(Icons.Default.Camera, "Scan", Modifier.size(36.dp))
            }
        }

        state.preview?.let { p ->
            KeyScanPreviewSheet(p, onRescan = vm::rescan, onUse = { onUse(p.masks.toIntArray()) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeyScanPreviewSheet(p: KeyScanPreview, onRescan: () -> Unit, onUse: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onRescan,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Key read from the sheet", style = MaterialTheme.typography.titleLarge)
            Text("${p.masks.size - p.blanks.size} of ${p.masks.size} answers read")

            val line = KeyParser.format(p.masks)
            Text(
                if (' ' in line) line else line.chunked(5).joinToString(" "),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodyLarge,
            )

            if (p.acceptingTwo.isNotEmpty()) {
                Text(
                    "Two answers marked on Q${QuestionSet.format(p.acceptingTwo)}: either will be accepted.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (p.blanks.isNotEmpty()) {
                Text(
                    "No answer read for Q${QuestionSet.format(p.blanks)} (shown as ?). Set them in the editor.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                "Nothing is saved yet. The editor opens with these answers so you can check them.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = onRescan, modifier = Modifier.weight(1f)) { Text("Rescan") }
            Button(onClick = onUse, modifier = Modifier.weight(1f)) { Text("Use in editor") }
        }
    }
}