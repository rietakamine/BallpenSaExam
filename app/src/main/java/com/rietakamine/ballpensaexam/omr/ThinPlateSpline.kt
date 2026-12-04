package com.rietakamine.ballpensaexam.omr

import com.rietakamine.ballpensaexam.omr.template.Pt
import kotlin.math.abs
import kotlin.math.ln

/**
 * Smooth 2-D warp through control points: this is what lays a curled page flat.
 * Fit it with the shift needed at each registration square; ask it for the shift anywhere.
 */
class ThinPlateSpline(
    points: List<Pt>,
    shiftX: List<Double>,
    shiftY: List<Double>,
    private val norm: Double,
    smoothing: Double,
) {
    private val n = points.size
    private val px = DoubleArray(n) { points[it].x / norm }
    private val py = DoubleArray(n) { points[it].y / norm }
    private val coefX: DoubleArray
    private val coefY: DoubleArray

    init {
        val m = n + 3
        val a = Array(m) { DoubleArray(m + 2) } // two right-hand sides: x shifts, y shifts
        for (i in 0 until n) {
            for (j in 0 until n) {
                a[i][j] = if (i == j) smoothing else kernel(px[i] - px[j], py[i] - py[j])
            }
            a[i][n] = 1.0; a[i][n + 1] = px[i]; a[i][n + 2] = py[i]
            a[n][i] = 1.0; a[n + 1][i] = px[i]; a[n + 2][i] = py[i]
            a[i][m] = shiftX[i]
            a[i][m + 1] = shiftY[i]
        }
        gaussJordan(a, m)
        coefX = DoubleArray(m) { a[it][m] }
        coefY = DoubleArray(m) { a[it][m + 1] }
    }

    fun shiftX(x: Double, y: Double) = eval(coefX, x / norm, y / norm)
    fun shiftY(x: Double, y: Double) = eval(coefY, x / norm, y / norm)

    private fun eval(c: DoubleArray, x: Double, y: Double): Double {
        var s = c[n] + c[n + 1] * x + c[n + 2] * y
        for (i in 0 until n) s += c[i] * kernel(x - px[i], y - py[i])
        return s
    }
}

/** r^2 * ln(r), written with r^2 so no square root is needed. */
private fun kernel(dx: Double, dy: Double): Double {
    val r2 = dx * dx + dy * dy
    return if (r2 < 1e-18) 0.0 else 0.5 * r2 * ln(r2)
}

private fun gaussJordan(a: Array<DoubleArray>, m: Int) {
    for (col in 0 until m) {
        var pivot = col
        for (r in col + 1 until m) if (abs(a[r][col]) > abs(a[pivot][col])) pivot = r
        require(abs(a[pivot][col]) > 1e-12) { "Singular system" }
        val tmp = a[col]; a[col] = a[pivot]; a[pivot] = tmp
        val d = a[col][col]
        for (c in col until m + 2) a[col][c] /= d
        for (r in 0 until m) {
            if (r == col) continue
            val f = a[r][col]
            if (f == 0.0) continue
            for (c in col until m + 2) a[r][c] -= f * a[col][c]
        }
    }
}