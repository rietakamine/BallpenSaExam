package com.rietakamine.ballpensaexam.ui.keys

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.domain.QuestionSet
import com.rietakamine.ballpensaexam.domain.key.KeyParser
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.ui.scanner.Accent
import com.rietakamine.ballpensaexam.ui.scanner.Amber
import com.rietakamine.ballpensaexam.ui.scanner.CameraPermissionGate
import com.rietakamine.ballpensaexam.ui.scanner.CaptureOptionsRow
import com.rietakamine.ballpensaexam.ui.scanner.FlashPill
import com.rietakamine.ballpensaexam.ui.scanner.GlassButton
import com.rietakamine.ballpensaexam.ui.scanner.OptionPill
import com.rietakamine.ballpensaexam.ui.scanner.ShutterButton
import com.rietakamine.ballpensaexam.ui.scanner.SheetCamera
import com.rietakamine.ballpensaexam.ui.scanner.SideAction
import com.rietakamine.ballpensaexam.ui.scanner.StatusPill
import com.rietakamine.ballpensaexam.ui.scanner.nextFlashMode
import com.rietakamine.ballpensaexam.ui.scanner.decodePickedImage
import kotlinx.coroutines.delay

/** Same look and controls as the exam scanner, for reading an answer key from a filled-in sheet. */
@Composable
fun KeyScanScreen(
    onBack: () -> Unit,
    onUse: (IntArray) -> Unit,
    vm: KeyScanViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    CameraPermissionGate(onDenied = onBack) {
        val state by vm.state.collectAsStateWithLifecycle()
        val detection by vm.detection.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val hasFlash = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) vm.onImagePicked(uri) { context.decodePickedImage(it) }
        }
        var openPill by remember { mutableStateOf<OptionPill?>(null) }

        LaunchedEffect(state.message) {
            if (state.message != null) {
                delay(2_500)
                vm.messageShown()
            }
        }

        val canShoot = state.spec != null && !state.busy && state.preview == null
        val seen = detection?.markers?.size ?: 0
        val statusText = when {
            state.busy -> "Processing…"
            state.spec == null -> "Loading the sheet…"
            state.locked && state.autoCapture && state.holdProgress > 0f -> "Hold steady…"
            state.locked && state.autoCapture -> "Sheet detected"
            state.locked -> "Sheet detected · tap to scan"
            else -> "Fit all 4 corner squares in view"
        }
        val statusColor = when {
            state.locked -> Accent
            seen > 0 && !state.busy -> Amber
            else -> Color.White
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            SheetCamera(
                spec = state.spec,
                detection = detection,
                onDetection = vm::onDetection,
                captureRequests = vm.captureRequests,
                onPhoto = vm::onPhoto,
                onCaptureFailed = vm::onCaptureFailed,
                flashMode = state.flashMode,
                showDots = state.showDots,
                showLines = state.showLines,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().height(170.dp)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)))
            )
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(260.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
            )

            // ---- Top: back, title, flash, status ----
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    GlassButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            "Scan key sheet",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            state.examName.ifEmpty { "Answer key" },
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (hasFlash) FlashPill(state.flashMode) { vm.setFlashMode(state.flashMode.nextFlashMode()) }
                }

                StatusPill(statusText, statusColor, working = state.busy)

                state.message?.let {
                    Box(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xE61E1E1E))
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(it, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    }
                }
            }

            // ---- Bottom: options (scroll sideways), then upload and shutter ----
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CaptureOptionsRow(
                    autoCapture = state.autoCapture,
                    onAuto = vm::setAutoCapture,
                    holdMillis = state.holdMillis,
                    onHold = vm::setHoldMillis,
                    showDots = state.showDots,
                    onDots = vm::setShowDots,
                    showLines = state.showLines,
                    onLines = vm::setShowLines,
                    openPill = openPill,
                    onOpenPill = { openPill = it },
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    SideAction(
                        icon = { Icon(Icons.Default.PhotoLibrary, "Upload", tint = Color.White) },
                        label = "Upload",
                        enabled = canShoot,
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    )
                    ShutterButton(
                        enabled = canShoot,
                        busy = state.busy,
                        progress = if (state.autoCapture) state.holdProgress else 0f,
                        onClick = vm::onShutterPressed,
                    )
                    // Keeps the shutter centred, the same width as the Upload button.
                    Spacer(Modifier.width(72.dp))
                }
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