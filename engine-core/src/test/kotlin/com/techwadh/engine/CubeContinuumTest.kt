package com.techwadh.engine

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class CubeContinuumTest {
    @Test fun nestedSequenceSeatsAndNeverLifts(){
        for(v in 0..4){
            val a=CubeContinuum();val b=CubeContinuum();a.variant=v;b.variant=v
            var fits=0L;var rolls=0L;var stage=0L
            val seen=mutableSetOf<String>()
            repeat(120*120){i->
                a.step(i.toLong(),1.0/120);b.step(i.toLong(),1.0/120)
                val f=a.snapshot();assertEquals(f,b.snapshot())
                assertEquals(0,f.trackW);assertEquals(ShapeNesting.MOTION_V2,f.trackD);assertFalse(f.classic)
                assertTrue(f.fits>=fits&&f.rolls>=rolls&&f.stage>=stage);fits=f.fits;rolls=f.rolls;stage=f.stage
                assertTrue(f.local in 0f..1f);seen.add(f.phase)
                if(f.phase=="Fit"||f.phase=="Fitted"||f.phase=="Zoom"){assertEquals(0f,f.x,0f);assertEquals(0f,f.z,0f);assertEquals(0f,f.degrees,0f)}
                if(f.phase=="Fitted"||f.phase=="Zoom"){assertEquals(-0.5f,f.y,0f);assertEquals(f.stage+1,f.fits)}
                if(f.phase=="Rolling"){val angle=f.degrees*PI/180;assertEquals(0.0,f.y-0.5*(abs(cos(angle))+abs(sin(angle))),0.00001)}
            }
            assertEquals(setOf("Rolling","Fit","Fitted","Zoom"),seen);assertTrue(fits>20)
        }
    }
    @Test fun successorAndCameraHandoffMatch(){
        val r=NestedCube.RATIO
        assertEquals(r,NestedCube.zoomScale(1f),0.000001f)
        assertEquals(1f,NestedCube.zoomScale(0f),0f)
        for(v in 0..4)for(s in 0L..12L){
            val d=NestedCube.direction(v,s+1)
            val end=NestedCube.pose(7,4,1.0,d);val start=NestedCube.pose(3,3,0.0,d)
            assertEquals(start.x,end.x,0f);assertEquals(start.y,end.y,0f);assertEquals(start.degrees,end.degrees,0f);assertEquals(start.axisZ,end.axisZ,0f)
            assertEquals(1f,3f*r,0.000001f)
            val cycle=NestedCube.APPROACH+NestedCube.SEAT+0.5+NestedCube.ZOOM
            val before=NestedCube.frame((s+1)*cycle-0.000001,v,0.5)
            val after=NestedCube.frame((s+1)*cycle+0.000001,v,0.5)
            assertEquals(before.fits,after.fits);assertEquals(before.stage+1,after.stage)
            assertTrue(after.rolls-before.rolls in 0L..1L)
        }
    }
    @Test fun classicPreserved(){
        val a=CubeContinuum();a.variant=5
        assertEquals(-0.5f,a.snapshot().y,0f)
        repeat(120*30){a.step(it.toLong(),1.0/120)}
        val f=a.snapshot();assertTrue(f.classic);assertEquals(2,f.trackW);assertEquals(2,f.trackD);assertTrue(f.fits>0)
    }
    @Test fun sharedSessionAndAudio(){
        val s=StudioSession("cube-continuum");s.configureExport(4,3,1.0)
        val audio=ConceptAudioTimeline(10,0.9f)
        repeat(300){i->if(i>0)s.advanceOffline(4);audio.observe(s.snapshot(),i*1_000_000_000L/30)}
        assertEquals(3,(s.snapshot() as CubeFrame).variant);assertTrue(audio.events>0)
        assertTrue(audio.pcm().any{it!=0.toShort()});s.close()
    }
}
