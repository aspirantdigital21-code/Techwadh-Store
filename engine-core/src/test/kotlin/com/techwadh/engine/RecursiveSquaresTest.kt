package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test

class RecursiveSquaresTest {
    @Test fun exactCounts() {
        assertEquals(listOf(1,9,81,729,6561), (0..4).map { RecursiveSquares.side(it).let { n -> n*n } })
    }
    @Test fun deterministicReplay() {
        val a = RecursiveSquares(); val b = RecursiveSquares()
        a.reset(42); b.reset(42)
        repeat(10000) { a.step(it.toLong(), 1.0/120); b.step(it.toLong(), 1.0/120); assertEquals(a.snapshot(),b.snapshot()) }
    }
    @Test fun pauseSeekAndDepthClamp() {
        val s = RecursiveSquares(); s.playing = false; s.seek(4)
        s.step(0, 1.0/120); assertEquals(6561,s.snapshot().count)
        s.maxDepth = 2; assertEquals(81,s.snapshot().count)
        s.reset(-1); assertEquals(SquareFrame(0,1f,2),s.snapshot())
    }
    @Test fun cycleRemainsBounded() {
        val s = RecursiveSquares(); s.maxDepth = 1; s.speed = 2.0
        repeat(1000) { s.step(it.toLong(),1.0/120); val f=s.snapshot(); assertTrue(f.depth in 0..1); assertTrue(f.fraction in 0f..1f) }
    }
}
