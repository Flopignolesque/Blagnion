package fr.scodocprime.app.ui

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ElasticRibbonTest {
    private fun ribbon() = ElasticRibbon(8, 36).apply {
        for (s in 0 until 8) for (j in 0..36) setRest(s, j, j * 30f, 500f + s * 20f)
    }

    @Test fun followsTheFingerThenBouncesBack() {
        val r = ribbon()
        assertTrue(r.tryGrab(540f, 570f, 40f))
        repeat(60) { r.step(1 / 60f, 540f, 970f) }
        val pulled = r.y(4, r.grabbed) - 580f
        assertTrue(pulled in 340f..420f, "étirement $pulled")
        val node = r.grabbed
        r.release()
        var low = 0f
        repeat(90) { r.step(1 / 60f, 0f, 0f); low = minOf(low, r.y(4, node) - 580f) }
        assertTrue(low < -60f, "rebond $low")
        repeat(600) { r.step(1 / 60f, 0f, 0f) }
        assertEquals(0f, r.stretch, 1f)
    }

    @Test fun onlyCatchesWhatIsUnderTheFinger() {
        val r = ribbon()
        assertFalse(r.tryGrab(540f, 900f, 40f))
        assertEquals(-1, r.grabbed)
    }

    @Test fun staysStableAfterALongPauseAndHardPulls() {
        val r = ribbon()
        r.tryGrab(540f, 570f, 40f)
        repeat(300) { i -> r.step(if (i % 50 == 0) 5f else 1 / 60f, if (i % 2 == 0) 0f else 1080f, if (i % 3 == 0) 0f else 2400f) }
        r.release()
        repeat(40) { r.pluck(500f, 560f, 200f, 900f); r.step(1 / 60f, 0f, 0f) }
        repeat(900) { r.step(1 / 60f, 0f, 0f) }
        assertTrue(abs(r.x(3, 18) - 540f) < 1f && abs(r.y(3, 18) - 560f) < 1f)
    }
}
