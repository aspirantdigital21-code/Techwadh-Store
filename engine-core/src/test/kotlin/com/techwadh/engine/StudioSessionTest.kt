package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class StudioSessionTest {
    @Test fun switchResetAndPause(){
        val s=StudioSession();assertEquals(10,s.descriptors.size)
        s.advanceOffline(120);assertEquals(120L,s.tick)
        s.switchTo("multiplication-reactor");assertEquals(0L,s.tick)
        assertEquals(6,(s.snapshot() as ParticleFrame).count)
        s.playing=false;s.advanceOffline(100);assertEquals(0L,s.tick)
        s.switchTo("recursive-squares");assertEquals(1,(s.snapshot() as SquareFrame).count)
        s.close()
    }
    @Test fun deterministicGrowthAndBounds(){
        val a=ParticleReactor();val b=ParticleReactor();a.limit=128;b.limit=128;a.reset(4);b.reset(4)
        repeat(7200){a.step(it.toLong(),1.0/120);b.step(it.toLong(),1.0/120)}
        val f=a.snapshot();val g=b.snapshot()
        assertTrue(f.count>6);assertTrue(f.count<=128);assertTrue(f.hits>0)
        assertArrayEquals(f.packed,g.packed,0f);assertEquals(f.hits,g.hits)
        for(i in 0 until f.count){
            assertTrue(f.packed[i*3].isFinite() && f.packed[i*3+1].isFinite())
            assertTrue(hypot(f.packed[i*3].toDouble(),f.packed[i*3+1].toDouble())<=ParticleReactor.ARENA+0.001)
        }
        a.limit=8;assertEquals(8,a.snapshot().count)
        a.reset(4);assertEquals(6,a.snapshot().count)
    }
    @Test fun sharedOfflineClock(){
        val s=StudioSession("multiplication-reactor")
        s.speed=2.0;s.advanceOffline(240);assertEquals(240L,s.tick)
        val before=(s.snapshot() as ParticleFrame).packed
        s.reset();s.advanceOffline(240)
        assertArrayEquals(before,(s.snapshot() as ParticleFrame).packed,0f)
        s.close()
    }
    @Test fun unknownSceneDoesNotReplaceActive(){
        val s=StudioSession()
        try{s.switchTo("unknown");fail("expected rejection")}catch(_:IllegalArgumentException){}
        assertEquals("recursive-squares",s.id);s.close()
    }
}
