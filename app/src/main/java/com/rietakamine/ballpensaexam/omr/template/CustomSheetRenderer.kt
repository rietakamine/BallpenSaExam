package com.rietakamine.ballpensaexam.omr.template

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/** Paints a [CustomSheetLayout] with Android Canvas: to a Bitmap (preview/PNG) or to a PDF to print. */
object CustomSheetRenderer {

    private const val LABEL_TEXT_SIZE = 9.5f   // reference units

    const val PAGE_WIDTH_PT = 595
    const val PAGE_HEIGHT_PT = 842
    const val PAGE_MARGIN_PT = 28f
    const val MAX_PT_PER_UNIT = 0.8f

    /** Points per reference unit that [writePdf] will use, so previews can match the print. */
    fun fitScale(
        layout: CustomSheetLayout,
        pageWidthPt: Int = PAGE_WIDTH_PT,
        pageHeightPt: Int = PAGE_HEIGHT_PT,
        marginPt: Float = PAGE_MARGIN_PT,
        maxPtPerUnit: Float = MAX_PT_PER_UNIT,
    ): Float = min(
        maxPtPerUnit,
        min(
            (pageWidthPt - 2 * marginPt) / layout.width.toFloat(),
            (pageHeightPt - 2 * marginPt) / layout.height.toFloat(),
        ),
    )

    /** Draws the sheet at 1 reference unit = [scale] canvas units, origin at the canvas origin. */
    fun draw(canvas: Canvas, layout: CustomSheetLayout, scale: Float, shading: KeyShading? = null) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = LABEL_TEXT_SIZE * scale
        }
        fun s(v: Double) = (v * scale).toFloat()

        for (item in layout.items) when (item) {
            is SheetItem.Marker -> {
                val h = item.size / 2
                canvas.drawRect(
                    s(item.centre.x - h), s(item.centre.y - h),
                    s(item.centre.x + h), s(item.centre.y + h), fill,
                )
            }
            is SheetItem.Bubble -> {
                ring.strokeWidth = s(item.stroke)
                canvas.drawCircle(s(item.centre.x), s(item.centre.y), s(item.radius - item.stroke / 2), ring)
            }
            is SheetItem.Label -> {
                text.textAlign = when (item.align) {
                    -1 -> Paint.Align.RIGHT
                    1 -> Paint.Align.LEFT
                    else -> Paint.Align.CENTER
                }
                // drawText's y is the baseline: nudge down by ~0.35 of the text size to centre it on at.y
                canvas.drawText(item.text, s(item.at.x), s(item.at.y) + text.textSize * 0.35f, text)
            }
        }

        // Answer key sheet: fill the key's bubbles (same centres the scanner reads).
        if (shading != null) {
            val spec = layout.spec
            val r = s(spec.bubbleRadius) * 0.92f
            layout.spec.questions.forEachIndexed { q, row ->
                row.forEachIndexed { c, centre ->
                    if (shading.isMarked(q, c)) canvas.drawCircle(s(centre.x), s(centre.y), r, fill)
                }
            }
            shading.versionIndex?.let { v -> spec.keyVersion.getOrNull(v) }?.let { centre ->
                canvas.drawCircle(s(centre.x), s(centre.y), r, fill)
            }
        }
    }

    /** White background, [widthPx] wide, height follows the sheet's aspect. */
    fun toBitmap(layout: CustomSheetLayout, widthPx: Int = 1000): Bitmap {
        val scale = widthPx / layout.width.toFloat()
        val bmp = Bitmap.createBitmap(widthPx, (layout.height * scale).roundToInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        draw(canvas, layout, scale)
        return bmp
    }

    /**
     * One-page PDF (default A4, points). The sheet is drawn at [maxPtPerUnit] (about 6.8 mm
     * bubble pitch) or smaller if it would not fit, so a 10-question sheet prints small and a
     * 100-question one fills the page. Close [out] yourself.
     */
    fun writePdf(
        layout: CustomSheetLayout,
        out: OutputStream,
        pageWidthPt: Int = PAGE_WIDTH_PT,
        pageHeightPt: Int = PAGE_HEIGHT_PT,
        marginPt: Float = PAGE_MARGIN_PT,
        maxPtPerUnit: Float = MAX_PT_PER_UNIT,
        shading: KeyShading? = null,
    ) {
        val scale = fitScale(layout, pageWidthPt, pageHeightPt, marginPt, maxPtPerUnit)
        val doc = PdfDocument()
        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, 1).create())
            page.canvas.translate(marginPt, marginPt)
            draw(page.canvas, layout, scale, shading)
            doc.finishPage(page)
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }
}
