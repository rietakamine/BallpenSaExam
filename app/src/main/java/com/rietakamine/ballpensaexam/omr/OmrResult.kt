package com.rietakamine.ballpensaexam.omr

import android.graphics.Bitmap
import com.rietakamine.ballpensaexam.omr.template.WarpGeometry

class OmrResult(
    val studentId: String?,
    val answers: List<Int>,
    val needsAttention: Boolean,
    val warped: Bitmap,
    val geometry: WarpGeometry,
    val markersMatched: Int,
    val markersExpected: Int,
    /** The sheet's "Key Version" bubble (0 = A). Null if absent, blank or multiple. */
    val keyVersion: Int?,
    /** Located bubble centres, so the result view can draw its overlay without re-detecting. */
    val grid: ResolvedGrid,
    /** Per question: bitmask of every bubble read as marked (used to scan key sheets). */
    val marks: List<Int>,
    /** Every bubble read as shaded (answers, student ID, key version), for the review overlay. */
    val shaded: ShadedMarks,
)

/**
 * Which bubbles were physically shaded, as bitmasks (bit i = bubble i, A = bit 0 for answers).
 * Unlike the decided answers this keeps every shaded bubble, so the overlay can show exactly
 * what the student marked on a multiple-mark row or an unreadable ID column.
 */
class ShadedMarks(
    val questions: List<Int>,
    val idColumns: List<Int>,
    val keyVersion: Int,
) {
    companion object { val NONE = ShadedMarks(emptyList(), emptyList(), 0) }
}

/** A saved sheet image re-analysed for review: where the bubbles are and which are shaded. */
class SheetAnalysis(val grid: ResolvedGrid, val shaded: ShadedMarks)

sealed interface OmrOutcome {
    data object SheetNotFound : OmrOutcome
    class Success(val result: OmrResult) : OmrOutcome
}