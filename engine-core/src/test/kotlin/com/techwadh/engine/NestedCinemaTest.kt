package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class NestedCinemaTest {
    @Test fun allDirectionsAndNonFixedSequence(){
        for(v in 0..4){
            val seq=(0L..127L).map{NestedCinema.direction(v,it)}
            assertEquals(4,seq.toSet().size)
            assertTrue(seq.zipWithNext().any{it.first==it.second})
            assertTrue(seq.all{abs(it.x)+abs(it.z)==1})
            assertEquals(seq,(0L..127L).map{NestedCinema.direction(v,it)})
        }
    }
    @Test fun projectedCubeAndSocketStayWithinPortrait(){
        val cycle=NestedCube.APPROACH+NestedCube.SEAT+0.5+NestedCube.ZOOM
        for(v in 0..4)for(s in 0..31)for(i in 0..75){
            val f=NestedCube.frame((s+i/76.0)*cycle,v,0.5)
            for(aspect in listOf(0.45,9.0/16.0,0.75)){
                val cam=NestedCinema.camera(f,aspect)
                val a=if(f.phase=="Zoom")NestedCinema.next(f,f.local.toDouble())else NestedCinema.active(f)
                val cavity=if(f.phase=="Zoom"||f.phase=="Fitted")NestedCube.RATIO.toDouble() else 1.0
                for(p in NestedCinema.bounds(a,cavity)){
                    val (x,y)=cam.project(p,aspect)
                    assertTrue("stage "+s+" phase "+f.phase+" x "+x+" y "+y,abs(x)<=0.831&&abs(y)<=0.831)
                }
            }
        }
    }
    @Test fun normalizedCameraAndSuccessorHandoff(){
        val r=NestedCube.RATIO.toDouble()
        val cycle=NestedCube.APPROACH+NestedCube.SEAT+0.5+NestedCube.ZOOM
        for(v in 0..4)for(s in 0..31){
            val old=NestedCube.frame((s+1)*cycle-0.00000001,v,0.5).copy(local=1f)
            val next=NestedCube.frame((s+1)*cycle+0.00000001,v,0.5)
            val a=NestedCinema.camera(old,9.0/16);val b=NestedCinema.camera(next,9.0/16)
            assertEquals(a.eye.x/r,b.eye.x,0.0001);assertEquals(a.eye.y/r,b.eye.y,0.0001);assertEquals(a.eye.z/r,b.eye.z,0.0001)
            val p=NestedCinema.next(old,1.0);val q=NestedCinema.active(next)
            assertEquals(p.center.x/r,q.center.x,0.0001);assertEquals(p.center.z/r,q.center.z,0.0001)
            assertEquals(p.angle,q.angle,0.0001f);assertEquals(p.axisX,q.axisX,0f);assertEquals(p.axisZ,q.axisZ,0f)
        }
    }
}
