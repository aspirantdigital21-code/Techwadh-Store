package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class ReactorProfileTest {
    @Test fun variantsHaveBoundedGeometryAndGrowth(){
        for((i,p) in ReactorProfile.variants.withIndex()){
            val a=ParticleReactor();a.variant=i;a.limit=256;a.reset(9)
            repeat(2400){a.step(it.toLong(),1.0/120)}
            val f=a.snapshot();assertEquals(i,f.variant);assertTrue(f.count in 7..256)
            for(j in 0 until f.count){
                val x=f.packed[j*3].toDouble();val y=f.packed[j*3+1].toDouble()
                assertTrue(x.isFinite()&&y.isFinite())
                assertTrue(hypot(x,y)<=p.outer(atan2(y,x))+0.006)
            }
        }
    }
    @Test fun capSelectionAndProfileReset(){
        val s=StudioSession("multiplication-reactor");s.parameter(6)
        assertEquals(4096,(s.snapshot() as ParticleFrame).limit)
        s.advanceOffline(120);s.variant(4)
        val f=s.snapshot() as ParticleFrame;assertEquals(4,f.variant);assertEquals(6,f.count);assertEquals(4096,f.limit);assertEquals(0L,s.tick)
        s.close()
    }
}
