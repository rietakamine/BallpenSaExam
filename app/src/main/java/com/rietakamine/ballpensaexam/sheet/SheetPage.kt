package com.rietakamine.ballpensaexam.sheet

import com.rietakamine.ballpensaexam.omr.template.Pt
import kotlin.math.floor
import kotlin.math.min

/** The rectangle, in reference pixels, that holds everything printed on a sheet. */
class ContentBox(val left: Double, val top: Double, val right: Double, val bottom: Double) {
    val width: Double get() = right - left
    val height: Double get() = bottom - top
    fun contains(x: Double, y: Double): Boolean = x in left..right && y in top..bottom
}

/**
 * Maps a template's reference pixels onto a PDF page: one uniform scale plus an offset.
 * Uniform scaling keeps the marker squares' aspect ratio, which is what the scanner checks,
 * so the scanner's coordinates never change; only the print size does.
 */
class SheetPage(
    val widthPt: Int,
    val heightPt: Int,
    /** Points per reference pixel. */
    val scale: Double,
    val offsetX: Double,
    val offsetY: Double,
) {
    fun toPage(p: Pt): Pt = Pt(p.x * scale + offsetX, p.y * scale + offsetY)

    fun toRef(p: Pt): Pt = Pt((p.x - offsetX) / scale, (p.y - offsetY) / scale)

    companion object {
        /** A4 is 210 x 297 mm, which is 595.28 x 841.89 pt. PdfDocument needs whole points. */
        const val A4_WIDTH_PT = 595
        const val A4_HEIGHT_PT = 842

        /** Clear space kept on every side, about 10 mm. Most printers cannot reach the edge. */
        const val MARGIN_PT = 28.0

        /** Largest scale that keeps [box] inside the margins, rounded down, centred on the page. */
        fun a4(box: ContentBox): SheetPage {
            val fit = min(
                (A4_WIDTH_PT - 2 * MARGIN_PT) / box.width,
                (A4_HEIGHT_PT - 2 * MARGIN_PT) / box.height,
            )
            val scale = floor(fit * 1000) / 1000
            return SheetPage(
                widthPt = A4_WIDTH_PT,
                heightPt = A4_HEIGHT_PT,
                scale = scale,
                offsetX = A4_WIDTH_PT / 2.0 - scale * (box.left + box.right) / 2,
                offsetY = A4_HEIGHT_PT / 2.0 - scale * (box.top + box.bottom) / 2,
            )
        }
    }
}