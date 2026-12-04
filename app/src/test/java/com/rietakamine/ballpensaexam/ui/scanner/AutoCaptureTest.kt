package com.rietakamine.ballpensaexam.ui.scanner

import com.rietakamine.ballpensaexam.omr.template.Pt
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoCaptureTest {
    private var now = 0L
    private val sheet = listOf(Pt(100.0, 100.0), Pt(900.0, 100.0), Pt(900.0, 1200.0), Pt(100.0, 1200.0))
    private fun moved(dx: Double) = sheet.map { Pt(it.x + dx, it.y) }
    private fun capture() = AutoCapture(holdMillis = 1_000, clock = { now })

    @Test fun `fires once the sheet has been still for the hold time`() {
        val c = capture()
        val updates = (0..5).map { c.onFrame(sheet, 1000, true).also { now += 200 } } // frames at t = 0..1000
        assertFalse(updates.take(5).any { it.fire })
        assertTrue(updates[5].fire)
    }

    @Test fun `movement restarts the hold`() {
        val c = capture()
        repeat(5) { c.onFrame(sheet, 1000, true); now += 200 }       // still for 800 ms
        assertFalse(c.onFrame(moved(50.0), 1000, true).fire)         // t = 1000: moved, restart
        repeat(4) {
            now += 200                                               // t = 1200..1800
            assertFalse(c.onFrame(moved(50.0), 1000, true).fire)
        }
        now += 200                                                   // t = 2000: 1000 ms since restart
        assertTrue(c.onFrame(moved(50.0), 1000, true).fire)
    }

    @Test fun `tiny jitter does not restart the hold`() {
        val c = capture()
        val updates = (0..5).map { i ->
            c.onFrame(moved(if (i % 2 == 0) 0.0 else 5.0), 1000, true).also { now += 200 }
        }
        assertTrue(updates.last().fire)
    }

    @Test fun `does not fire again until the sheet leaves the frame`() {
        val c = capture()
        repeat(6) { c.onFrame(sheet, 1000, true); now += 200 }       // fires at t = 1000
        repeat(15) {
            now += 200
            assertFalse(c.onFrame(sheet, 1000, true).fire)           // same sheet, still in view
        }
        c.onFrame(null, 1000, true)                                  // sheet removed
        val again = (0..5).map { c.onFrame(sheet, 1000, true).also { now += 200 } }
        assertTrue(again.last().fire)
    }

    @Test fun `progress rises toward 1 while holding`() {
        val c = capture()
        c.onFrame(sheet, 1000, true); now += 500
        val half = c.onFrame(sheet, 1000, true).progress
        assertTrue(half in 0.4f..0.6f)
    }
}