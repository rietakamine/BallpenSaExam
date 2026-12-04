package com.rietakamine.ballpensaexam.mail

import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.omr.OmrConfig
import com.rietakamine.ballpensaexam.omr.OmrEngine
import com.rietakamine.ballpensaexam.omr.template.WarpGeometry
import com.rietakamine.ballpensaexam.omr.template.spec
import com.rietakamine.ballpensaexam.ui.review.drawSheetOverlay
import java.io.ByteArrayOutputStream

/** Bakes the review overlay into the saved sheet photo and returns JPEG bytes. */
class MarkedSheetRenderer(private val engine: OmrEngine) {

    fun render(
        imagePath: String,
        template: TemplateType,
        questionCount: Int,
        answers: List<Int>,
        key: AnswerKey,
        studentId: String?,
    ): ByteArray? {
        val base = BitmapFactory.decodeFile(imagePath) ?: return null
        try {
            val spec = template.spec()
            val geometry = WarpGeometry(spec, OmrConfig().warpWidth)
            val grid = engine.locateGrid(base, template, questionCount)

            val image = ImageBitmap(base.width, base.height)
            val canvas = Canvas(image)
            canvas.drawImage(base.asImageBitmap(), Offset.Zero, Paint())
            CanvasDrawScope().draw(
                Density(1f), LayoutDirection.Ltr, canvas,
                Size(base.width.toFloat(), base.height.toFloat()),
            ) {
                drawSheetOverlay(
                    spec, geometry, grid, questionCount, answers, key, studentId,
                    showGrid = false, showMarkers = false,
                )
            }
            val out = ByteArrayOutputStream()
            image.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
            return out.toByteArray()
        } finally {
            base.recycle()
        }
    }
}