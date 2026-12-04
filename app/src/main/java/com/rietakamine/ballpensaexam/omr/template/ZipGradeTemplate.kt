package com.rietakamine.ballpensaexam.omr.template

import com.rietakamine.ballpensaexam.domain.model.TemplateType

/**
 * PROPOSAL, not applied. Same spec as before, built from SheetTemplate so the scanner and
 * the sheet generator share one set of numbers.
 *
 * Reference space: the ~1700x2200 ZipGrade sheet (US Letter at 200 dpi).
 * Questions run in 10-row blocks: 1-10 bottom-left, 11-20 top-middle,
 * 21-30 bottom-middle, 31-40 top-right, 41-50 bottom-right.
 */
internal object ZipGradeTemplate {

    val spec = TemplateSpec(
        type = TemplateType.ZIPGRADE,
        corners = SheetTemplate.corners,
        markers = SheetTemplate.markers,
        markerSize = SheetTemplate.EDGE_MARKER_SIZE,
        bubbleRadius = SheetTemplate.BUBBLE_RADIUS,
        questions = List(SheetTemplate.MAX_QUESTIONS) { SheetTemplate.questionRow(it) },
        // ID grid: 5 columns, rows printed 1,2,...,9,0 top to bottom
        idColumns = List(SheetTemplate.ID_COLUMNS) { c ->
            List(SheetTemplate.ID_ROWS) { r -> SheetTemplate.idBubble(c, r) }
        },
        idRowDigits = SheetTemplate.ID_ROW_DIGITS,
        keyVersion = List(SheetTemplate.KEY_CHOICES) { SheetTemplate.versionBubble(it) },
    )
}