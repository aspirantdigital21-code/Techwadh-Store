package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class ShapeNestingTest{
    private val variants=listOf(0,1,2,3,4,6,7,8,9,10,11,12,13)
    @Test fun contactAndExactSeat(){
        for(v in variants)for(stage in 0L..15L){
            val steps=ShapeNesting.mainSteps(v)
            var x=0.0
            for(i in 0..100){
                val p=ShapeNesting.pose(v,stage,steps,steps,i/100.0).incoming
                assertEquals("v=$v stage=$stage i=$i",0.0,ShapeNesting.corners(v,p).minOf{it.y},0.00001)
                val d=hypot(p.center.x,p.center.z)
                if(i>0)assertTrue(d<=x+0.00001)
                x=d
            }
            val end=ShapeNesting.pose(v,stage,steps,steps,1.0).incoming
            assertEquals(0.0,end.center.x,0.00001);assertEquals(0.0,end.center.z,0.00001);assertEquals(0f,end.angle,0f)
            val shape=ShapeNesting.shape(v)
            assertEquals(shape.height/2,end.center.y,0.00001)
        }
    }
    @Test fun successorMatchesNextStageAndCountsExcludeDistantRolls(){
        val duration=NestedCube.APPROACH+NestedCube.SEAT+0.5+NestedCube.ZOOM
        for(v in variants)for(s in 0..30){
            val a=ShapeNesting.frame((s+1)*duration-0.00000001,v,0.5).copy(local=1f)
            val b=ShapeNesting.frame((s+1)*duration+0.00000001,v,0.5)
            val next=ShapeNesting.successor(a);val r=NestedCube.RATIO.toDouble()
            assertEquals(next.center.x/r,b.x.toDouble(),0.00001);assertEquals(next.center.y/r,b.y.toDouble(),0.00001);assertEquals(next.center.z/r,b.z.toDouble(),0.00001)
            assertEquals(next.angle,b.degrees,0.0001f)
            assertEquals((s+1L)*(ShapeNesting.mainSteps(v)+ShapeNesting.LEAD),b.rolls)
            assertEquals(a.fits,b.fits)
            val ca=ShapeNesting.camera(a,9.0/16);val cb=ShapeNesting.camera(b,9.0/16)
            assertEquals(ca.eye.x/r,cb.eye.x,0.003);assertEquals(ca.eye.y/r,cb.eye.y,0.003);assertEquals(ca.eye.z/r,cb.eye.z,0.003)
        }
    }
    @Test fun realMeshAndCavity(){
        for(s in ShapeNesting.Shape.entries){
            val mesh=ShapeMesh.build(s);assertTrue(mesh.body.size>0&&mesh.panels.size>0)
            assertEquals(0,mesh.body.size%18);assertEquals(0,mesh.panels.size%18)
            assertTrue(mesh.body.all{it.isFinite()}&&mesh.panels.all{it.isFinite()})
            val h=s.height/2;val floor=h-s.height*NestedCube.RATIO
            assertTrue((mesh.body.indices step 6).any{abs(mesh.body[it])<1e-6&&abs(mesh.body[it+2])<1e-6&&abs(mesh.body[it+1]-floor)<1e-6})
            assertTrue((mesh.panels.indices step 6).all{hypot(mesh.panels[it].toDouble(),mesh.panels[it+2].toDouble())>0.05})
        }
    }
    @Test fun allNewVariantsAvailableInSession(){
        val session=StudioSession("cube-continuum")
        for(v in variants){session.configureExport(2,v,1.0);session.advanceOffline(120);val f=session.snapshot() as CubeFrame;assertEquals(v,f.variant);assertEquals(ShapeNesting.MOTION_V2,f.trackD)}
        session.close()
    }
}
