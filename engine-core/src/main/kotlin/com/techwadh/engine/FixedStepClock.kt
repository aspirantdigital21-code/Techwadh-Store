package com.techwadh.engine

/** Single-thread-owned clock. Input elapsed time is monotonic nanoseconds.
 * Rational accumulator avoids integer nanosecond drift at 120 Hz.
 * Live overload discards whole wall-time steps, not simulated tick IDs.
 * Offline export advances explicit ticks without wall-clock dropping.
 */
class FixedStepClock(val hz: Int = 120, private val maxLiveSteps: Int = 8) {
    init { require(hz in 1..1000 && maxLiveSteps in 1..1000) }
    var tick: Long = 0
        private set
    private var remainder = 0L
    val dtSeconds: Double get() = 1.0 / hz
    val alpha: Double get() = remainder / 1_000_000_000.0
    fun reset() { tick = 0; remainder = 0 }
    fun advanceLive(elapsedNs: Long, onStep: (Long, Double) -> Unit): Int = advanceLive(elapsedNs,onStep,maxLiveSteps)
    fun advanceLive(elapsedNs: Long, onStep: (Long, Double) -> Unit, stepLimit:Int): Int {
        require(elapsedNs >= 0)
        val boundedNs = elapsedNs.coerceAtMost(250_000_000L)
        remainder += boundedNs * hz
        val steps = (remainder / 1_000_000_000L).toInt().coerceAtMost(stepLimit.coerceIn(1,1000))
        remainder %= 1_000_000_000L
        repeat(steps) { step(onStep) }
        return steps
    }
    fun advanceOffline(steps: Int, onStep: (Long, Double) -> Unit) {
        require(steps >= 0)
        repeat(steps) { step(onStep) }
    }
    private fun step(onStep: (Long, Double) -> Unit) {
        onStep(tick, dtSeconds)
        tick++
    }
}
