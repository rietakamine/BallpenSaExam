package com.rietakamine.ballpensaexam.ui.scanner

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.ui.common.KeySetPicker
import kotlinx.coroutines.delay

@Composable
fun ScannerScreen(
    onBack: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenScan: (Long) -> Unit,
    vm: ScannerViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    CameraPermissionGate(onDenied = onBack) { ScannerContent(onBack, onOpenReview, onOpenScan, vm) }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ScannerContent(
    onBack: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenScan: (Long) -> Unit,
    vm: ScannerViewModel,
) {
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
                Text(state.examName, color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
            val seen = detection?.markers?.size ?: 0
            Text(
                when {
                    state.locked && state.autoCapture && state.holdProgress > 0f -> "Hold steady…"
                    state.locked -> "Sheet locked • $seen squares seen"
                    else -> "$seen squares seen. Fit all 4 outer corner squares."
                },
                color = Color.White,
                modifier = Modifier.padding(start = 16.dp),
            )
            if (state.autoCapture) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Hold still for", color = Color.White)
                    listOf(500L to "0.5s", 1_000L to "1s", 1_500L to "1.5s", 2_000L to "2s").forEach { (ms, label) ->
                        FilterChip(
                            selected = state.holdMillis == ms,
                            onClick = { vm.setHoldMillis(ms) },
                            label = { Text(label) },
                        )
                    }
                }
            }
            state.message?.let {
                Card(Modifier.padding(top = 8.dp)) {
                    Text(it, Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.keySets.size > 1) {
                KeySetPicker(state.keySets, state.activeKeySetId, onSelect = vm::setActiveKeySet)
                if ((state.template?.keyVersionChoices ?: 0) > 0) {
                    Text(
                        "A Key Version bubble on the sheet overrides this.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-capture", color = Color.White)
                Spacer(Modifier.width(8.dp))
                Switch(checked = state.autoCapture, onCheckedChange = vm::setAutoCapture)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Scanned: ${state.scannedCount}", color = Color.White)
                FilledIconButton(
                    onClick = vm::onShutterPressed,
                    enabled = state.ready && !state.busy && state.result == null,
                    modifier = Modifier.size(72.dp),
                ) {
                    if (state.busy) CircularProgressIndicator(Modifier.size(32.dp), color = Color.White)
                    else Icon(Icons.Default.Camera, "Scan", Modifier.size(36.dp))
                }
                FilledTonalButton(onClick = onOpenReview) { Text("Review") }
            }
        }
    }

    state.result?.let { result ->
        ScanResultSheet(
            result = result,
            onRetake = vm::retake,
            onContinue = vm::continueScanning,
            onOpenDetails = {
                vm.continueScanning()
                onOpenScan(result.scan.id)
            },
        )
    }
}