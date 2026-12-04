package com.rietakamine.ballpensaexam.omr.template

import com.rietakamine.ballpensaexam.domain.model.TemplateType

/**
 * PROPOSAL, not applied. Same spec as before, built from CompactSheetTemplate so the scanner
 * and the sheet generator share one set of numbers.
 *
 * Reference space: the ~551x640 EvalBee image.
 * Rows sit on a uniform 15.26 px "slot" grid starting at the top marker row;
 * every "A B C D" header consumes one slot.
 */
internal object EvalBeeTemplate {

    val spec = TemplateSpec(
        type = TemplateType.EVALBEE,
        corners = CompactSheetTemplate.corners,
        markers = CompactSheetTemplate.markers,
        markerSize = CompactSheetTemplate.MARKER_SIZE,
        bubbleRadius = CompactSheetTemplate.BUBBLE_RADIUS,
        questions = List(CompactSheetTemplate.MAX_QUESTIONS) { CompactSheetTemplate.questionRow(it) },
        // Roll no.: 5 columns, digits 0..9 top to bottom
        idColumns = List(CompactSheetTemplate.ID_COLUMNS) { c ->
            List(CompactSheetTemplate.ID_ROWS) { r -> CompactSheetTemplate.idBubble(c, r) }
        },
        idRowDigits = CompactSheetTemplate.ID_ROW_DIGITS,
    )
}