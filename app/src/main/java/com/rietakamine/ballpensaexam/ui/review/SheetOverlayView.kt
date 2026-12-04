package com.rietakamine.ballpensaexam.ui.review

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.omr.OmrConfig
import com.rietakamine.ballpensaexam.omr.ResolvedGrid
import com.rietakamine.ballpensaexam.omr.ShadedMarks
import com.rietakamine.ballpensaexam.omr.template.WarpGeometry
import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
import java.io.File

/** The flattened sheet photo with the answer / student ID marks drawn on top. */
@Composable
fun SheetOverlayView(
    imagePath: String,
    spec: TemplateSpec,
    grid: ResolvedGrid,
    questionCount: Int,
    answers: List<Int>,
    key: AnswerKey,
    studentId: String?,
    shaded: ShadedMarks,
    modifier: Modifier = Modifier,
    showGrid: Boolean = false,
    showMarkers: Boolean = false,
) {
    val geometry = remember(spec) { WarpGeometry(spec, spec.warpWidth ?: OmrConfig().warpWidth) }

    Box(modifier.fillMaxWidth().aspectRatio(geometry.width.toFloat() / geometry.height)) {
        AsyncImage(
            model = File(imagePath),
            contentDescription = "Scanned sheet",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(Modifier.fillMaxSize()) {
            drawSheetOverlay(spec, geometry, grid, questionCount, answers, key, studentId, shaded, showGrid, showMarkers)
        }
    }
}