package com.rietakamine.ballpensaexam.omr

data class OmrConfig(
    val detectWidth: Int = 1000,
    /** Must stay divisible by 20 (the flatten grid step). */
    val warpWidth: Int = 1000,

    // Corner / marker detection (fractions of the frame area)
    val minMarkerAreaFrac: Double = 0.0001,
    val maxMarkerAreaFrac: Double = 0.004,
    val minSheetAreaFrac: Double = 0.20,
    val aspectTolerance: Double = 0.20,

    // Flattening
    /** How far (fraction of sheet width) a square may sit from its expected spot and still match. */
    val markerMatchTolFrac: Double = 0.04,
    /** Fewer matched squares than this = perspective only, and the scan is flagged. */
    val flattenMinMatches: Int = 6,
    val tpsSmoothing: Double = 1e-3,

    // Bubble centring
    /** Search radius around the expected centre, in bubble radii. */
    val snapMaxOffsetFactor: Double = 1.1,
    /** A located bubble this far (in radii) from its row's typical offset is ignored. */
    val snapOutlierFactor: Double = 0.5,

    // Bubble reading
    val innerRadiusFactor: Double = 0.6,
    val thresholdC: Double = 15.0,
    val markMinFill: Double = 0.45,
    val dominanceGap: Double = 0.25,
)