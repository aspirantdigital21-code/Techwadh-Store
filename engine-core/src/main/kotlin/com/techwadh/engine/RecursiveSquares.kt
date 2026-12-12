package com.techwadh.engine

import kotlin.math.abs

data class SquareFrame(val depth: Int, val fraction: Float, val palette: Int) {
    val side: Int get() = RecursiveSquares.side(depth)
    val count: Int get() = side * side
}

/** A self-contained deterministic procedural scene. Each parent subdivides into nine.
 * Ping-pong cycle: one second per level, with a smooth reversible transition.
 */
class RecursiveSquares : Scene<SquareFrame> {
    override val descriptor = SceneDescriptor("recursive-squares", "Recursive Squares", 1)
    var maxDepth: Int = 4
        set(value) { require(value in 0..4); field = value; position = position.coerceIn(0.0, value.toDouble()) }
    var speed: Double = 1.0
        set(value) { require(value in 0.25..2.0); field = value }
    var playing = true
    private var position = 0.0
    private var direction = 1
    private var palette = 0
    override fun reset(seed: Long) {
        position = 0.0
        direction = 1
        palette = Math.floorMod(seed, 3L).toInt()
    }
    fun seek(depth: Int) {
        require(depth in 0..maxDepth)
        position = depth.toDouble()
        direction = if (depth == maxDepth) -1 else 1
    }
    override fun step(tick: Long, dtSeconds: Double) {
        require(dtSeconds.isFinite() && dtSeconds in 0.0..0.25)
        if (!playing || maxDepth == 0) return
        position += direction * dtSeconds * speed
        if (position >= maxDepth) { position = 2 * maxDepth - position; direction = -1 }
        if (position <= 0) { position = abs(position); direction = 1 }
        position = position.coerceIn(0.0, maxDepth.toDouble())
    }
    override fun snapshot(): SquareFrame {
        val lower = position.toInt()
        val f = (position - lower).toFloat()
        return if (f < 0.000001f || lower == maxDepth) SquareFrame(lower, 1f, palette)
        else SquareFrame(lower + 1, f, palette)
    }
    override fun close() = Unit
    companion object {
        fun side(depth: Int): Int { require(depth in 0..4); return intArrayOf(1, 3, 9, 27, 81)[depth] }
    }
}
