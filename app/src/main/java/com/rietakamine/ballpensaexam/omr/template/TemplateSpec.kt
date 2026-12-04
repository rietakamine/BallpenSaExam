package com.rietakamine.ballpensaexam.omr.template

import com.rietakamine.ballpensaexam.domain.model.TemplateType
import kotlin.math.roundToInt

data class Pt(val x: Double, val y: Double)

/** Everything the detector needs to know about one printed sheet. Pure data. */
class TemplateSpec(
    val type: TemplateType,
    /** Corner marker centres in reference-image pixels: TL, TR, BR, BL. */
    val corners: List<Pt>,
    /** EVERY black registration square on the sheet, corners included. */
    val markers: List<Pt>,
    /** Side length of one registration square, in reference pixels. */
    val markerSize: Double,
    val bubbleRadius: Double,
    val questions: List<List<Pt>>,
    val idColumns: List<List<Pt>>,
    val idRowDigits: List<Int>,
    val keyVersion: List<Pt> = emptyList(),
    /** Flattened-image width this sheet wants (multiple of 20). Null = OmrConfig.warpWidth. */
    val warpWidth: Int? = null,
    /** Shortest roll ID accepted. Below idColumns.size, blank columns at either end are allowed. */
    val idMinDigits: Int = idColumns.size,
) {
    val markerWidth: Double get() = corners[1].x - corners[0].x
    val markerHeight: Double get() = corners[3].y - corners[0].y
    val aspect: Double get() = markerWidth / markerHeight
}

/**
 * Maps reference coordinates to pixels of the flattened (warped) image.
 * The Phase 4 overlay uses the same class, so detection and drawing always agree.
 */
class WarpGeometry(private val spec: TemplateSpec, targetWidth: Int) {
    private val margin = spec.markerWidth * 0.03
    private val originX = spec.corners[0].x - margin
    private val originY = spec.corners[0].y - margin

    val scale: Double = targetWidth / (spec.markerWidth + 2 * margin)
    val width: Int = targetWidth
    val height: Int = ((spec.markerHeight + 2 * margin) * scale).roundToInt()
    val bubbleRadius: Double = spec.bubbleRadius * scale

    fun map(p: Pt) = Pt((p.x - originX) * scale, (p.y - originY) * scale)
    val warpedCorners: List<Pt> get() = spec.corners.map(::map)
}

internal fun bubbleRow(x0: Double, pitch: Double, count: Int, y: Double): List<Pt> =
    List(count) { Pt(x0 + it * pitch, y) }