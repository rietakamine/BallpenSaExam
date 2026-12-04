package com.rietakamine.ballpensaexam.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

/** The only exam-wide scoring option. Everything else is per question in the answer key. */
data class ScoringRules(val floorAtZero: Boolean = false) {
    /** Applied to every reported score: 2 decimals, half-up, optional floor at 0. */
    fun finish(raw: Double): Double {
        val rounded = BigDecimal.valueOf(raw).setScale(2, RoundingMode.HALF_UP).toDouble()
        val v = if (floorAtZero) maxOf(0.0, rounded) else rounded
        return v + 0.0 // turns -0.0 into 0.0
    }
}

/** 10.0 -> "10", 0.5 -> "0.5", 7.25 -> "7.25" */
fun Double.formatPoints(): String =
    BigDecimal.valueOf(this).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** "2", "0.5", "0,5", "-0.25" -> number. Null if it isn't a plain number. */
fun String.toPointsOrNull(): Double? =
    trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }