package com.rietakamine.ballpensaexam.ui.scanner

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.domain.model.KeySetInfo
import kotlinx.coroutines.delay

internal val Accent = Color(0xFF00C853)
internal val Amber = Color(0xFFFFC107)
internal val Scrim = Color.Black.copy(alpha = 0.45f)
internal val HoldOptions = listOf(500L, 1_000L, 1_500L, 2_000L, 3_000L)

/** The option pills that stretch open in place. Only one is open at a time. */
internal enum class OptionPill { HOLD, GUIDES, KEY }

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

    var openPill by remember { mutableStateOf<OptionPill?>(null) }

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
                if (hasFlash) FlashPill(state.flashMode) { vm.setFlashMode(state.flashMode.nextFlashMode()) }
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

        // ---- Bottom: options (scroll sideways), then the main controls ----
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
            ) {
                if (state.keySets.size > 1) {
                    KeyControl(
                        expanded = openPill == OptionPill.KEY,
                        keySets = state.keySets,
                        activeId = state.activeKeySetId,
                        showVersionHint = state.keyVersionChoices > 0,
                        onToggle = { openPill = if (openPill == OptionPill.KEY) null else OptionPill.KEY },
                        onSelect = {
                            vm.setActiveKeySet(it)
                            openPill = null
                        },
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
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

internal fun FlashMode.nextFlashMode() = when (this) {
    FlashMode.OFF -> FlashMode.ON
    FlashMode.ON -> FlashMode.STEADY
    FlashMode.STEADY -> FlashMode.OFF
}

internal fun formatHold(ms: Long) = if (ms % 1_000L == 0L) "${ms / 1_000}s" else "${ms / 1_000.0}s"

/** Round translucent button that sits on top of the camera preview. */
@Composable
internal fun GlassButton(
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
internal fun FlashPill(mode: FlashMode, onClick: () -> Unit) {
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
internal fun StatusPill(text: String, color: Color, working: Boolean) {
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

/**
 * The scrolling row of capture options shared by the exam scanner and the key-sheet scanner:
 * Auto, Hold (only while Auto is on) and Guides, plus whatever the caller adds in [extra].
 * Each stretched pill closes the others. [openPill] is owned by the caller.
 */
@Composable
internal fun CaptureOptionsRow(
    autoCapture: Boolean,
    onAuto: (Boolean) -> Unit,
    holdMillis: Long,
    onHold: (Long) -> Unit,
    showDots: Boolean,
    onDots: (Boolean) -> Unit,
    showLines: Boolean,
    onLines: (Boolean) -> Unit,
    openPill: OptionPill?,
    onOpenPill: (OptionPill?) -> Unit,
    extra: @Composable RowScope.() -> Unit = {},
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AutoPill(enabled = autoCapture, onClick = { onAuto(!autoCapture) })
            if (autoCapture) {
                HoldControl(
                    expanded = openPill == OptionPill.HOLD,
                    holdMillis = holdMillis,
                    onToggle = { onOpenPill(if (openPill == OptionPill.HOLD) null else OptionPill.HOLD) },
                    onSelect = {
                        onHold(it)
                        onOpenPill(null)
                    },
                )
            }
            GuidesControl(
                expanded = openPill == OptionPill.GUIDES,
                showDots = showDots,
                showLines = showLines,
                onToggleExpanded = { onOpenPill(if (openPill == OptionPill.GUIDES) null else OptionPill.GUIDES) },
                onDots = { onDots(!showDots) },
                onLines = { onLines(!showLines) },
            )
            extra()
        }
    }
}

/** Diagonal slash drawn over a switched-off item, like the flash-off icon. */
private fun Modifier.slash(show: Boolean, color: Color = Color.White.copy(alpha = 0.85f), width: Dp = 1.5.dp, inset: Float = 0.08f): Modifier =
    if (!show) this else this.drawWithContent {
        drawContent()
        val from = Offset(size.width * inset, size.height * inset)
        val to = Offset(size.width * (1f - inset), size.height * (1f - inset))
        // Dark edge underneath so the slash stays visible over bright camera frames.
        drawLine(Color.Black.copy(alpha = 0.55f), from, to, width.toPx() + 2.dp.toPx(), StrokeCap.Round)
        drawLine(color, from, to, width.toPx(), StrokeCap.Round)
    }

/** Shared look of every option pill: dark glass capsule that animates as it stretches. */
@Composable
internal fun PillShell(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.clip(CircleShape)
            .background(Scrim)
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .animateContentSize(),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun PillLabel(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Color.White,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun CollapseArrow(onClick: () -> Unit) {
    Text(
        "\u25B4",
        color = Color.White,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/** One choice inside a stretched pill. The picked one is brighter and bold; nothing turns green. */
@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        label,
        color = if (selected) Color.White else Color.White.copy(alpha = 0.6f),
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(CircleShape)
            .background(if (selected) Color.White.copy(alpha = 0.25f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}

/** Auto-capture switch. Plain "Auto" when on, slashed when off. */
@Composable
internal fun AutoPill(enabled: Boolean, onClick: () -> Unit) {
    PillShell {
        Box(Modifier.clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(
                "Auto",
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.slash(show = !enabled, inset = 0f),
            )
        }
    }
}

/** "Hold 1s" that stretches sideways into the choices. */
@Composable
internal fun HoldControl(expanded: Boolean, holdMillis: Long, onToggle: () -> Unit, onSelect: (Long) -> Unit) {
    PillShell {
        if (!expanded) {
            PillLabel("Hold ${formatHold(holdMillis)} \u25BE", onToggle)
        } else {
            Row(Modifier.padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
                HoldOptions.forEach { ms -> OptionChip(formatHold(ms), ms == holdMillis, onClick = { onSelect(ms) }) }
                CollapseArrow(onToggle)
            }
        }
    }
}

/** Places a popup centred over its anchor, just above it. */
private class AbovePopupPositioner(private val gapPx: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2)
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val y = (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}

/**
 * Answer key picker. Shows the active key; tapped, the keys open as a list going UP from the pill
 * (a sideways stretch would run off the screen with several keys).
 */
@Composable
private fun KeyControl(
    expanded: Boolean,
    keySets: List<KeySetInfo>,
    activeId: Long?,
    showVersionHint: Boolean,
    onToggle: () -> Unit,
    onSelect: (Long) -> Unit,
) {
    val active = keySets.firstOrNull { it.id == activeId }?.name ?: "Key"
    PillShell {
        PillLabel("Key: $active \u25B4", onToggle, Modifier.widthIn(max = 170.dp))
        if (expanded) {
            val gap = with(LocalDensity.current) { 10.dp.roundToPx() }
            Popup(
                popupPositionProvider = remember(gap) { AbovePopupPositioner(gap) },
                onDismissRequest = onToggle,
                properties = PopupProperties(focusable = true),
            ) {
                val shape = RoundedCornerShape(18.dp)
                Column(
                    Modifier.widthIn(min = 150.dp, max = 260.dp)
                        .clip(shape)
                        .background(Color(0xE61E1E1E))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                        keySets.forEach { k ->
                            OptionChip(k.name, k.id == activeId, onClick = { onSelect(k.id) }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    if (showVersionHint) {
                        Text(
                            "A Key Version bubble on the sheet overrides this.",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The camera guides. Collapsed it reads "Guides"; tapped, it stretches into two icon-only
 * switches, one for the dots and one for the sheet outline. An item that is off gets a slash.
 */
@Composable
internal fun GuidesControl(
    expanded: Boolean,
    showDots: Boolean,
    showLines: Boolean,
    onToggleExpanded: () -> Unit,
    onDots: () -> Unit,
    onLines: () -> Unit,
) {
    PillShell {
        if (!expanded) {
            PillLabel("Guides \u25BE", onToggleExpanded)
        } else {
            Row(Modifier.padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
                GuideIconButton(selected = showDots, description = "Dots on the squares", onClick = onDots) { c ->
                    GuideDotsIcon(c)
                }
                GuideIconButton(selected = showLines, description = "Sheet outline", onClick = onLines) { c ->
                    GuideLinesIcon(c)
                }
                CollapseArrow(onToggleExpanded)
            }
        }
    }
}

@Composable
private fun GuideIconButton(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val tint = if (selected) Color.White else Color.White.copy(alpha = 0.55f)
    Box(
        Modifier.size(34.dp).clip(CircleShape)
            .semantics { contentDescription = if (selected) "$description: on" else "$description: off" }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.slash(show = !selected)) { icon(tint) }
    }
}

/** Four dots at the corners of a square. */
@Composable
private fun GuideDotsIcon(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val r = 2.2.dp.toPx()
        val m = r + 1.dp.toPx()
        listOf(
            Offset(m, m), Offset(size.width - m, m),
            Offset(size.width - m, size.height - m), Offset(m, size.height - m),
        ).forEach { drawCircle(color, r, it) }
    }
}

/** A plain outlined quadrilateral. */
@Composable
private fun GuideLinesIcon(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val m = 2.dp.toPx()
        val path = Path().apply {
            moveTo(m + 1.dp.toPx(), m)
            lineTo(size.width - m, m + 1.dp.toPx())
            lineTo(size.width - m - 1.dp.toPx(), size.height - m)
            lineTo(m, size.height - m - 1.dp.toPx())
            close()
        }
        drawPath(path, color, style = Stroke(1.2.dp.toPx()))
    }
}

/** Icon button with a caption underneath and an optional count badge. Fixed width keeps the shutter centred. */
@Composable
internal fun SideAction(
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
internal fun ShutterButton(enabled: Boolean, busy: Boolean, progress: Float, onClick: () -> Unit) {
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