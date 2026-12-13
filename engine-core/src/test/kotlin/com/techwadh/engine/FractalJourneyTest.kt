package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
class FractalJourneyTest{
    @Test fun exactPeriodicTargetsAndDeepDetail(){
        for(v in FractalDesign.targets.indices){
            val o=FractalDesign.orbit(v);assertTrue(o.size in 4..5)
            for(depth in listOf(0.0,4.0,12.0,24.0)){
                val span=FractalDesign.span(depth)
                val off=FractalDesign.centerOffset(v,depth)
                val counts=mutableSetOf<Int>()
                for(y in -8..8)for(x in -5..5)counts.add(FractalDesign.escape(v,(x/18.0+off.first)*span,(y/18.0+off.second)*span))
                assertTrue("target "+v+" depth "+depth,counts.size>=5)
            }
        }
    }
    @Test fun deterministicZoomAndLibrary(){
        val a=StudioSession("fractal-studio");val b=StudioSession("fractal-studio")
        assertFalse(a.descriptors.any{it.id=="marble-fountain"})
        for(s in listOf(a,b)){s.configureExport(2,1,1.0);s.advanceOffline(4800)}
        val f=a.snapshot() as FractalFrame
        assertEquals(f,b.snapshot());assertEquals(24.0,f.depth,0.0)
        assertTrue(f.span<1e-23);a.close();b.close()
    }
}
