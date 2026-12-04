package com.rietakamine.ballpensaexam.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Size as CameraSize
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.omr.OmrConfig
import com.rietakamine.ballpensaexam.omr.SheetDetector
import com.rietakamine.ballpensaexam.omr.template.Pt
import com.rietakamine.ballpensaexam.omr.template.spec
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.Executors
import kotlin.math.min

/** Shows the camera only after the permission is granted. */
@Composable
fun CameraPermissionGate(onDenied: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    if (granted) {
        content()
    } else {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Camera permission is needed to scan answer sheets.")
            Spacer(Modifier.height(16.dp))
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("Grant permission") }
            TextButton(onClick = onDenied) { Text("Go back") }
        }
    }
}

/**
 * Camera preview + live sheet detection + still capture. The owner decides WHEN to shoot by
 * emitting on [captureRequests]; the photo comes back through [onPhoto].
 */
@Composable
fun SheetCamera(
    template: TemplateType?,
    detection: LiveDetection?,
    onDetection: (LiveDetection) -> Unit,
    captureRequests: Flow<Unit>,
    onPhoto: (Bitmap) -> Unit,
    onCaptureFailed: () -> Unit,
    flashMode: FlashMode = FlashMode.OFF,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val detector = remember { SheetDetector(OmrConfig()) }
    val currentOnDetection by rememberUpdatedState(onDetection)
    val currentOnPhoto by rememberUpdatedState(onPhoto)
    val currentOnFailed by rememberUpdatedState(onCaptureFailed)
    val currentFlash by rememberUpdatedState(flashMode)

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            setImageAnalysisBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            setImageCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            setImageAnalysisResolutionSelector(resolution(1280, 960))
            setImageCaptureResolutionSelector(resolution(2560, 1920))
        }
    }

    // OFF: no flash. ON: flash fires on capture only. STEADY: torch stays lit (also helps detection).
    fun applyFlash() {
        controller.imageCaptureFlashMode =
            if (currentFlash == FlashMode.ON) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        controller.enableTorch(currentFlash == FlashMode.STEADY)
    }

    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        // The torch can't be switched before the camera is attached, so re-apply once it is ready.
        controller.initializationFuture.addListener({ applyFlash() }, ContextCompat.getMainExecutor(context))
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            executor.shutdown()
        }
    }

    LaunchedEffect(flashMode) { applyFlash() }

    LaunchedEffect(template) {
        val t = template ?: return@LaunchedEffect
        controller.setImageAnalysisAnalyzer(
            executor,
            LiveSheetAnalyzer(detector, t.spec().aspect) { currentOnDetection(it) },
        )
    }

    LaunchedEffect(captureRequests) {
        captureRequests.collect {
            controller.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bitmap = try {
                        image.toUprightBitmap()
                    } finally {
                        image.close()
                    }
                    currentOnPhoto(bitmap)
                }

                override fun onError(exception: ImageCaptureException) = currentOnFailed()
            })
        }
    }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).also {
                    it.controller = controller
                    it.scaleType = PreviewView.ScaleType.FIT_CENTER
                }
            },
        )
        DetectionOverlay(detection, Modifier.fillMaxSize())
    }
}

/** White dots = squares the app sees. Green outline + dots = the 4 corners in use. */
@Composable
private fun DetectionOverlay(d: LiveDetection?, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (d == null) return@Canvas
        val s = min(size.width / d.frameWidth, size.height / d.frameHeight)
        val ox = (size.width - d.frameWidth * s) / 2f
        val oy = (size.height - d.frameHeight * s) / 2f
        fun map(p: Pt) = Offset(ox + p.x.toFloat() * s, oy + p.y.toFloat() * s)

        d.markers.forEach { m ->
            val c = map(m)
            drawCircle(Color.White.copy(alpha = 0.75f), 5.dp.toPx(), c)
        }
        d.corners?.let { quad ->
            val green = Color(0xFF00C853)
            val path = Path().apply {
                moveTo(map(quad[0]).x, map(quad[0]).y)
                for (i in 1..3) lineTo(map(quad[i]).x, map(quad[i]).y)
                close()
            }
            drawPath(path, green, style = Stroke(3.dp.toPx()))
            quad.forEach { drawCircle(green, 7.dp.toPx(), map(it)) }
        }
    }
}

private fun resolution(width: Int, height: Int) = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .setResolutionStrategy(
        ResolutionStrategy(CameraSize(width, height), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
    )
    .build()