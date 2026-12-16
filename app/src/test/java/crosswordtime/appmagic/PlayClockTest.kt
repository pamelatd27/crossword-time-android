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

    @Test fun readingTimeDoesNotChangeEligibility() {
        var time = 0L
        val clock = PlayClock(0) { time }
        assertEquals(240_000L, clock.remainingMs)
        clock.running(true)
        time += 61_000
        assertEquals(179_000L, clock.remainingMs)
        clock.running(false)
        time += 60_000
        assertEquals(179_000L, clock.remainingMs)
        clock.running(true)
        time += 180_000
        assertEquals(0L, clock.remainingMs)
        assertFalse(clock.due)
        clock.running(false)
        assertTrue(clock.due)
        clock.shown()
        assertEquals(240_000L, clock.remainingMs)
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
