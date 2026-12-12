package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test

class FixedStepClockTest {
    @Test fun rationalClockNoDrift() {
        val clock = FixedStepClock(maxLiveSteps = 32)
        repeat(100) { clock.advanceLive(10_000_000) { _, _ -> } }
        assertEquals(120L, clock.tick)
        assertEquals(0.0, clock.alpha, 0.0)
    }
    @Test fun overloadAndOffline() {
        val clock = FixedStepClock()
        assertEquals(8, clock.advanceLive(1_000_000_000) { _, _ -> })
        clock.advanceOffline(120) { tick, dt -> assertEquals(tick, clock.tick); assertEquals(1.0 / 120, dt, 0.0) }
        assertEquals(128L, clock.tick)
        clock.reset()
        assertEquals(0L, clock.tick)
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeElapsed() { FixedStepClock().advanceLive(-1) { _, _ -> } }
}
