package com.rietakamine.ballpensaexam.ui.scanner

import com.rietakamine.ballpensaexam.omr.template.Pt
import kotlin.math.hypot

/**
 * Decides when to fire the shutter automatically.
 *
 * The 4 sheet corners must stay within [motionTolerance] (a fraction of the frame width)
 * of where they were when the hold started, for [holdMillis]. Any movement restarts the
 * hold. After firing it stays quiet until the sheet leaves the frame.
 */
class AutoCapture(
    /** How long the sheet must stay still. Can be changed while scanning. */
    @Volatile var holdMillis: Long = 1_000,
    private val motionTolerance: Double = 0.015,
    /** Guards against firing on a single lucky frame when the hold time is very short. */
    private val minFrames: Int = 3,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    /** [progress] is 0..1 of the hold completed. */
    class Update(val fire: Boolean, val progress: Float)

    private var armed = true
    private var anchor: List<Pt>? = null
    private var since = 0L
    private var frames = 0

    /**
     * @param corners TL, TR, BR, BL in frame pixels, or null when no sheet is found
     * @param allowed false while a capture is running, a result is showing, or auto is off
     */
    @Synchronized
    fun onFrame(corners: List<Pt>?, frameWidth: Int, allowed: Boolean): Update {
        if (corners == null) {            // sheet left the frame: ready for the next one
            armed = true
            clearHold()
            return IDLE
        }
        if (!allowed || !armed) {
            clearHold()
            return IDLE
        }

        val now = clock()
        val reference = anchor
        if (reference == null || movement(reference, corners) > motionTolerance * frameWidth) {
            anchor = corners             // moved (or first frame): start counting again
            since = now
            frames = 1
        } else {
            frames++
        }

        val elapsed = now - since
        if (elapsed >= holdMillis && frames >= minFrames) {
            armed = false
            clearHold()
            return Update(fire = true, progress = 1f)
        }
        return Update(fire = false, progress = (elapsed.toFloat() / holdMillis).coerceIn(0f, 1f))
    }

    /** Call when a capture starts for any reason (including the shutter button). */
    @Synchronized
    fun fired() {
        armed = false
        clearHold()
    }

    /** Clears the hold but keeps waiting for the sheet to leave if it already fired. */
    @Synchronized
    fun reset() = clearHold()

    private fun clearHold() {
        anchor = null
        frames = 0
    }

    private fun movement(a: List<Pt>, b: List<Pt>): Double =
        a.indices.maxOf { hypot(a[it].x - b[it].x, a[it].y - b[it].y) }

    private companion object {
        val IDLE = Update(fire = false, progress = 0f)
    }
}