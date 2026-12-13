package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class MarbleFountainTest{
    @Test fun energyAndHeight(){
        val p=FountainDesign.profiles[0].plates[0]
        val low=FountainDesign.dropSpeed(1.5);val high=FountainDesign.dropSpeed(6.5)
        assertTrue(high>low)
        val v=FountainDesign.normalBounce(0.0,-high,p)
        assertTrue(v.first>0&&v.second>0)
        assertTrue(hypot(v.first,v.second)<=high)
        fun apex(index:Int):Float{val f=MarbleFountain();f.heightIndex=index;f.reset(0);repeat(1800){f.step(it.toLong(),1.0/120)};return f.snapshot().apex}
        assertTrue(apex(4)>apex(0))
    }
    @Test fun allDesignsDeterministicAndBounded(){
        for(v in FountainDesign.profiles.indices)for(h in FountainDesign.heights.indices){
            val a=MarbleFountain();val b=MarbleFountain()
            a.variant=v;b.variant=v;a.heightIndex=h;b.heightIndex=h;a.reset(7);b.reset(7)
            repeat(2400){a.step(it.toLong(),1.0/120);b.step(it.toLong(),1.0/120)}
            val f=a.snapshot();val g=b.snapshot()
            assertTrue(f.impacts>0);assertTrue(f.count in 1..FountainDesign.CAPACITY)
            assertEquals(f.impacts,g.impacts);assertArrayEquals(f.packed,g.packed,0f)
            assertTrue(f.mechanical);assertTrue(f.launches>0);assertEquals(f.launches,g.launches)
            assertArrayEquals(f.depth,g.depth,0f);assertArrayEquals(f.levers,g.levers,0f)
            for(i in 0 until f.count){assertTrue(f.packed[i*3] in -4.05f..4.05f);assertTrue(f.packed[i*3+1] in 0f..12f)}
        }
    }
    @Test fun studioIntegrationAndAudio(){
        val s=StudioSession("marble-fountain");s.configureExport(4,3,1.0)
        val a=ConceptAudioTimeline(4,.8f)
        repeat(120){i->s.advanceOffline(4);a.observe(s.snapshot(),i*1_000_000_000L/30)}
        val f=s.snapshot() as FountainFrame
        assertEquals(3,f.variant);assertEquals(4,f.heightIndex);assertTrue(f.impacts>0);assertTrue(a.pcm().any{it!=0.toShort()})
        s.close()
    }
}
