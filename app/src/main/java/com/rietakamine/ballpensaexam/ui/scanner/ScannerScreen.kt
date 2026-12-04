package com.rietakamine.ballpensaexam.ui.scanner

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.ui.common.KeySetPicker
import kotlinx.coroutines.delay

private val Accent = Color(0xFF00C853)
private val Amber = Color(0xFFFFC107)
private val Scrim = Color.Black.copy(alpha = 0.45f)
private val HoldOptions = listOf(500L, 1_000L, 1_500L, 2_000L, 3_000L)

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
private fun ScannerContent(
    onBack: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenScan: (Long) -> Unit,
    vm: ScannerViewModel,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val detection by vm.detection.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hasFlash = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isNotEmpty()) vm.onImagesPicked(uris) { context.decodePickedImage(it) }
    }

    var holdExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(2_500)
            vm.messageShown()
        }
    }

    val canShoot = state.ready && !state.busy && state.result == null
    val seen = detection?.markers?.size ?: 0
    val progress = state.importProgress
    val statusText = when {
        progress != null -> "Reading image ${progress.first} of ${progress.second}"
        state.busy -> "Processing…"
        !state.ready -> "Answer key isn't ready yet"
        state.locked && state.autoCapture && state.holdProgress > 0f -> "Hold steady…"
        state.locked && state.autoCapture -> "Sheet detected"
        state.locked -> "Sheet detected · tap to scan"
        else -> "Fit all 4 corner squares in view"
    }
    val statusColor = when {
        state.locked -> Accent
        seen > 0 && progress == null && !state.busy -> Amber
        else -> Color.White
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        SheetCamera(
            template = state.template,
            detection = detection,
            onDetection = vm::onDetection,
            captureRequests = vm.captureRequests,
            onPhoto = vm::onPhoto,
            onCaptureFailed = vm::onCaptureFailed,
            flashMode = state.flashMode,
            modifier = Modifier.fillMaxSize(),
        )

        // Soft gradients so white controls stay readable on any background.
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(170.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)))
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(320.dp)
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
                        state.examName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Answer sheet scanner",
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (hasFlash) FlashPill(state.flashMode) { vm.setFlashMode(state.flashMode.next()) }
            }

            StatusPill(statusText, statusColor, working = progress != null || state.busy)

            state.message?.let {
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xE61E1E1E))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(it, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            }
        }

        // ---- Bottom: key set, capture options, controls ----
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.keySets.size > 1) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier.clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                            .padding(4.dp)
                    ) {
                        KeySetPicker(state.keySets, state.activeKeySetId, onSelect = vm::setActiveKeySet)
                    }
                    if ((state.template?.keyVersionChoices ?: 0) > 0) {
                        Text(
                            "A Key Version bubble on the sheet overrides this.",
                            color = Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TogglePill(
                        label = if (state.autoCapture) "Auto-capture on" else "Auto-capture off",
                        selected = state.autoCapture,
                        tint = Accent,
                        onClick = { vm.setAutoCapture(!state.autoCapture) },
                    )
                    if (state.autoCapture) {
                        TogglePill(
                            label = "Hold ${formatHold(state.holdMillis)} ${if (holdExpanded) "▴" else "▾"}",
                            selected = holdExpanded,
                            tint = Color.White,
                            onClick = { holdExpanded = !holdExpanded },
                        )
                    }
                }
                if (state.autoCapture && holdExpanded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        HoldOptions.forEach { ms ->
                            TogglePill(
                                label = formatHold(ms),
                                selected = state.holdMillis == ms,
                                tint = Accent,
                                onClick = {
                                    vm.setHoldMillis(ms)
                                    holdExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                SideAction(
                    icon = { Icon(Icons.Default.PhotoLibrary, "Upload", tint = Color.White) },
                    label = "Upload",
                    enabled = canShoot,
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                )
                ShutterButton(
                    enabled = canShoot,
                    busy = state.busy,
                    progress = if (state.autoCapture) state.holdProgress else 0f,
                    onClick = vm::onShutterPressed,
                )
                SideAction(
                    icon = { Icon(Icons.Default.Check, "Review", tint = Color.White) },
                    label = "Review",
                    enabled = true,
                    badge = state.stagedCount,
                    onClick = onOpenReview,
                )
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

private fun FlashMode.next() = when (this) {
    FlashMode.OFF -> FlashMode.ON
    FlashMode.ON -> FlashMode.STEADY
    FlashMode.STEADY -> FlashMode.OFF
}

private fun formatHold(ms: Long) = if (ms % 1_000L == 0L) "${ms / 1_000}s" else "${ms / 1_000.0}s"

/** Round translucent button that sits on top of the camera preview. */
@Composable
private fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier.size(size).alpha(if (enabled) 1f else 0.4f).clip(CircleShape).background(Scrim)
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun FlashPill(mode: FlashMode, onClick: () -> Unit) {
    val active = mode != FlashMode.OFF
    val icon = when (mode) {
        FlashMode.OFF -> Icons.Default.FlashOff
        FlashMode.ON -> Icons.Default.FlashOn
        FlashMode.STEADY -> Icons.Default.FlashlightOn
    }
    val label = when (mode) {
        FlashMode.OFF -> "Off"
        FlashMode.ON -> "On"
        FlashMode.STEADY -> "Steady"
    }
    val tint = if (active) Amber else Color.White
    Row(
        Modifier.clip(CircleShape)
            .background(if (active) Amber.copy(alpha = 0.22f) else Scrim)
            .border(1.dp, if (active) Amber else Color.White.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, "Flash: $label", Modifier.size(18.dp), tint = tint)
        Text(label, color = tint, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun StatusPill(text: String, color: Color, working: Boolean) {
    Row(
        Modifier.clip(CircleShape).background(Scrim).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (working) {
            CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
        } else {
            Box(Modifier.size(8.dp).background(color, CircleShape))
        }
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun TogglePill(label: String, selected: Boolean, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape)
            .background(if (selected) tint.copy(alpha = 0.2f) else Scrim)
            .border(1.dp, if (selected) tint else Color.White.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selected) Box(Modifier.size(8.dp).background(tint, CircleShape))
        Text(label, color = if (selected) tint else Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

/** Icon button with a caption underneath and an optional count badge. Fixed width keeps the shutter centred. */
@Composable
private fun SideAction(
    icon: @Composable () -> Unit,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    badge: Int = 0,
) {
    Column(Modifier.width(72.dp).padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box {
            GlassButton(onClick = onClick, enabled = enabled, size = 52.dp) { icon() }
            if (badge > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp)
                        .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                        .background(Accent, CircleShape).padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(badge.toString(), color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(
            label,
            color = Color.White.copy(alpha = if (enabled) 1f else 0.5f),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** White ring + inner disc. The ring fills green while auto-capture counts down the hold. */
@Composable
private fun ShutterButton(enabled: Boolean, busy: Boolean, progress: Float, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.88f else 1f)
    val ringProgress by animateFloatAsState(progress)

    Box(
        Modifier.size(84.dp)
            .alpha(if (enabled || busy) 1f else 0.4f)
            .clip(CircleShape)
            .semantics { contentDescription = "Scan sheet" }
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val inset = stroke / 2f
            drawCircle(Color.White, radius = size.minDimension / 2f - inset, style = Stroke(stroke))
            if (ringProgress > 0f) {
                drawArc(
                    color = Accent,
                    startAngle = -90f,
                    sweepAngle = 360f * ringProgress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke + 1.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        Box(
            Modifier.size(66.dp).scale(pressScale).background(Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(28.dp), color = Color.DarkGray, strokeWidth = 3.dp)
        }
    }
}
