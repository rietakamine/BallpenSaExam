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
)

sealed interface OmrOutcome {
    data object SheetNotFound : OmrOutcome
    class Success(val result: OmrResult) : OmrOutcome
}