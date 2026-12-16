package crosswordtime.appmagic

import org.junit.Assert.*
import org.junit.Test

class PlayClockTest {
    @Test fun pausesAndRestartsKeepOnlyActiveTime() {
        var time = 0L
        val clock = PlayClock(0) { time }
        clock.running(true)
        time += 120000
        clock.running(false)
        time += 600000
        assertFalse(clock.due)
        val restored = PlayClock(clock.savedMs) { time }
        restored.running(true)
        time += 119_999
        restored.running(false)
        assertFalse(restored.due)
        restored.running(true)
        time++
        restored.running(false)
        assertTrue(restored.due)
    }

    @Test fun noInterruptOrCatchUpAds() {
        var time = 0L
        val clock = PlayClock(0) { time }
        clock.running(true)
        time += 900000
        assertFalse(clock.due)
        clock.running(false)
        assertTrue(clock.due)
        clock.shown()
        assertFalse(clock.due)
        assertEquals(0L, clock.savedMs)
    }
}
