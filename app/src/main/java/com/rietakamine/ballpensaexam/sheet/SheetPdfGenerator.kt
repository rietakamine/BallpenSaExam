package com.rietakamine.ballpensaexam.sheet

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.rietakamine.ballpensaexam.omr.template.KeyShading
import java.io.IOException
import java.io.OutputStream

/**
 * Renders a SheetPlan to a one-page A4 vector PDF with PdfDocument. No bitmaps.
 *
 * The canvas is translated and scaled once by the plan's SheetPage, so everything is drawn in
 * the scanner's reference pixels and the two coordinate systems stay identical.
 */
class SheetPdfGenerator {

    fun write(options: SheetOptions, out: OutputStream, shading: KeyShading? = null) {
        val plan = SheetLayout.build(options)
        val doc = PdfDocument()
        try {
            val info = PdfDocument.PageInfo.Builder(plan.page.widthPt, plan.page.heightPt, 1).create()
            val page = doc.startPage(info)
            draw(page.canvas, plan, shading)
            doc.finishPage(page)
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }

    /** Call from a background dispatcher. [uri] comes from the CreateDocument picker. */
    fun writeTo(context: Context, uri: Uri, options: SheetOptions): Result<Unit> = runCatching {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Could not open the destination file.")
        stream.use { write(options, it) }
    }

    /** Draws the whole sheet in PDF points. The UI preview calls this too, so preview = print. */
    fun draw(canvas: Canvas, plan: SheetPlan, shading: KeyShading? = null) {
        val page = plan.page
        canvas.save()
        canvas.translate(page.offsetX.toFloat(), page.offsetY.toFloat())
        canvas.scale(page.scale.toFloat(), page.scale.toFloat())

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.BLACK
        }
        for (m in plan.markers) {
            val h = (m.size / 2).toFloat()
            val cx = m.centre.x.toFloat()
            val cy = m.centre.y.toFloat()
            canvas.drawRect(cx - h, cy - h, cx + h, cy + h, fill)
        }

        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        stroke.strokeWidth = plan.bubbleStroke.toFloat()
        stroke.color = gray(plan.bubbleGray)
        val outline = plan.bubbleOutlineRadius.toFloat()
        for (b in plan.bubbles) {
            canvas.drawCircle(b.centre.x.toFloat(), b.centre.y.toFloat(), outline, stroke)
        }

        // Answer key sheet: fill the key's bubbles.
        if (shading != null) {
            for (b in plan.bubbles) {
                val marked = when (b.kind) {
                    BubbleKind.ANSWER -> shading.isMarked(b.row, b.column)
                    BubbleKind.VERSION -> shading.versionIndex == b.row
                    BubbleKind.STUDENT_ID -> false
                }
                if (marked) canvas.drawCircle(b.centre.x.toFloat(), b.centre.y.toFloat(), outline * 0.92f, fill)
            }
        }

        for (r in plan.rects) {
            stroke.strokeWidth = r.strokeWidth.toFloat()
            stroke.color = gray(r.gray)
            val rf = RectF(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
            if (r.cornerRadius > 0) {
                val cr = r.cornerRadius.toFloat()
                canvas.drawRoundRect(rf, cr, cr, stroke)
            } else {
                canvas.drawRect(rf, stroke)
            }
        }
        for (l in plan.lines) {
            stroke.strokeWidth = l.strokeWidth.toFloat()
            stroke.color = gray(l.gray)
            canvas.drawLine(l.x1.toFloat(), l.y1.toFloat(), l.x2.toFloat(), l.y2.toFloat(), stroke)
        }

        val regular = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val bold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (t in plan.texts) drawText(canvas, textPaint, if (t.bold) bold else regular, t)

        canvas.restore()
    }

    private fun drawText(canvas: Canvas, paint: Paint, typeface: Typeface, t: TextShape) {
        paint.typeface = typeface
        paint.color = gray(t.gray)
        paint.letterSpacing = t.letterSpacing
        paint.textAlign = when (t.align) {
            SheetTextAlign.LEFT -> Paint.Align.LEFT
            SheetTextAlign.CENTER -> Paint.Align.CENTER
            SheetTextAlign.RIGHT -> Paint.Align.RIGHT
        }

        var size = t.size.toFloat()
        paint.textSize = size
        var text = t.text
        t.maxWidth?.let { limit ->
            val floor = size * 0.5f
            while (paint.measureText(text) > limit && size > floor) {
                size -= 0.5f
                paint.textSize = size
            }
            if (paint.measureText(text) > limit) {
                text = text.take(paint.breakText(text, true, limit.toFloat(), null))
            }
        }

        // t.y is the middle of the capital letters; cap height is about 0.71 em.
        val baseline = t.y.toFloat() + size * 0.355f
        canvas.drawText(text, t.x.toFloat(), baseline, paint)
    }

    private fun gray(v: Int): Int = Color.rgb(v, v, v)
}