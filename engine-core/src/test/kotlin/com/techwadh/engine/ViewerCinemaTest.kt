package com.techwadh.engine

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class ViewerCinemaTest{
    @Test fun actualProjectedDirectionsCoverEightSectors(){
        val cycle=NestedCube.APPROACH+NestedCube.SEAT+0.5+NestedCube.ZOOM
        for(v in 0..4){
            val sectors=mutableSetOf<Int>()
            for(s in 0..255){
                val f=NestedCube.frame(s*cycle+0.02,v,0.5)
                val cam=ViewerCinema.camera(f,9.0/16)
                val center=cam.project(NestedCinema.V(f.x.toDouble(),0.0,f.z.toDouble()),9.0/16)
                val hole=cam.project(NestedCinema.V(0.0,0.0,0.0),9.0/16)
                val a=atan2(center.second-hole.second,center.first-hole.first)
                sectors.add(Math.floorMod(round(a*4/PI).toInt(),8))
            }
            assertEquals("variant "+v,8,sectors.size)
        }
    }
    @Test fun continuousPhaseAndGenerationCamera(){
        val dwell=0.5
        val cycle=NestedCube.APPROACH+NestedCube.SEAT+dwell+NestedCube.ZOOM
        for(v in 0..4)for(s in 0..31){
            for(t in listOf(NestedCube.APPROACH,NestedCube.APPROACH+NestedCube.SEAT,NestedCube.APPROACH+NestedCube.SEAT+dwell,cycle)){
                val a=NestedCube.frame(s*cycle+t-0.0000001,v,dwell)
                val b=NestedCube.frame(s*cycle+t+0.0000001,v,dwell)
                val ca=ViewerCinema.camera(a,9.0/16);val cb=ViewerCinema.camera(b,9.0/16)
                val r=if(t==cycle)NestedCube.RATIO.toDouble()else 1.0
                assertEquals(ca.eye.x/r,cb.eye.x,0.002)
                assertEquals(ca.eye.y/r,cb.eye.y,0.002)
                assertEquals(ca.eye.z/r,cb.eye.z,0.002)
            }
        }
    }
    @Test fun distantSuccessorDoesNotIntersectMain(){
        val cycle=NestedCube.APPROACH+NestedCube.SEAT+0.5+NestedCube.ZOOM
        for(v in 0..4)for(s in 0..63)for(i in 0..100){
            val f=NestedCube.frame((s+i/101.0)*cycle,v,0.5)
            if(f.phase=="Zoom")continue
            val b=ViewerCinema.successor(f)
            val dx=b.center.x-f.x;val dz=b.center.z-f.z
            assertTrue(hypot(dx,dz)>0.95)
        }
    }
}
