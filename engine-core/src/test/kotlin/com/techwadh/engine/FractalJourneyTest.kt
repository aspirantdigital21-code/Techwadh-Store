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
    @Test fun cinematicPathsKeepMovingAndRevealDetail(){
        for(variant in 0..4){
            val a=FractalRoutes.shot(variant,32.0,2)
            val b=FractalRoutes.shot(variant,60.0,2)
            assertEquals(0L,b.chapter);assertTrue(b.current.depth>a.current.depth+10)
            for(d in listOf(6.0,12.0,20.0,26.0)){
                val v=FractalRoutes.view(variant,0,d)
                val counts=mutableSetOf<Int>()
                for(y in -7..7)for(x in -4..4)counts.add(FractalRoutes.escape(v,x/15.0,y/15.0))
                assertTrue("route $variant depth $d",counts.size>8)
            }
        }
        val a=FractalRoutes.shot(0,36.0,4)
        val b=FractalRoutes.shot(0,80.0,4)
        assertTrue(b.chapter>a.chapter)
        for(i in 0..1200){val s=FractalRoutes.shot(1,i/10.0,4);assertTrue(s.mix in 0.0..1.0);assertTrue(s.current.span>0)}
    }
    @Test fun differentFormulaFamilies(){
        assertEquals(listOf(0,0,0,1,2),FractalRoutes.routes.map{it.family})
        for(v in 3..4){
            val a=FractalRoutes.view(v,0,6.0,3)
            assertEquals(v,a.route);assertFalse(a.mirror)
            val b=FractalRoutes.view(v,0,20.0,3)
            val counts=mutableSetOf<Int>()
            for(y in -7..7)for(x in -4..4)counts.add(FractalRoutes.escape(b,x/15.0,y/15.0))
            assertTrue("new formula $v",counts.size>8)
            assertEquals(v,FractalRoutes.shot(v,80.0,4,3).current.route)
            assertTrue(FractalRoutes.view(v,0,20.0,2).route<3)
        }
    }
    @Test fun deterministicZoomAndLibrary(){
        val a=StudioSession("fractal-studio");val b=StudioSession("fractal-studio")
        assertFalse(a.descriptors.any{it.id=="marble-fountain"})
        for(s in listOf(a,b)){s.configureExport(2,1,1.0);s.advanceOffline(4800)}
        val f=a.snapshot() as FractalFrame
        assertEquals(f,b.snapshot());assertEquals(3,f.version)
        assertTrue(f.depth>14.0&&f.depth<24.0);a.close();b.close()
    }
}
