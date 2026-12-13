package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
class ShapeDesignTest{
    @Test fun packedConfigurationAndLegacyIds(){
        for(p in 0..13)if(p!=5)for(m in ShapeDesign.materials.indices)for(t in ShapeDesign.patterns.indices)for(d in ShapeDesign.directions.indices){
            val a=ShapeDesign(p,m,t,d,true);assertEquals(a,ShapeDesign.decode(a.encode()))
        }
        for(p in 0..13)assertEquals(p,ShapeDesign.decode(p).preset)
        assertFalse(ShapeDesign.valid(-1));assertFalse(ShapeDesign.valid(5 or 16))
    }
    @Test fun materialAndPatternDoNotResetScene(){
        val s=CubeContinuum();repeat(600){s.step(it.toLong(),1.0/120)}
        val a=s.snapshot();s.variant=ShapeDesign(0,3,4).encode()
        val b=s.snapshot();assertEquals(a,b.copy(variant=a.variant))
        assertEquals(3,ShapeDesign.decode(b.variant).material)
    }
    @Test fun customDirectionsAndMeshPatterns(){
        val v=ShapeDesign(12,movement=5).encode()
        assertEquals(NestedCinema.Direction(1,0),ShapeNesting.dir(v,0))
        assertEquals(NestedCinema.Direction(-1,0),ShapeNesting.dir(v,1))
        for(s in ShapeNesting.Shape.entries)for(p in ShapeDesign.patterns.indices){
            val m=ShapeMesh.build(s,p);assertTrue(m.body.all{it.isFinite()});assertTrue(m.panels.all{it.isFinite()})
            if(p==2)assertEquals(0,m.panels.size) else assertTrue(m.panels.isNotEmpty())
        }
    }
}
