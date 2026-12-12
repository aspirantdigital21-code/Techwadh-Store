package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class CubeContinuumTest {
    @Test fun allTracksClosedAndUnitSteps(){
        for(t in CubeContinuum.tracks){
            assertEquals(t.cells.size,t.cells.distinct().size)
            for(i in t.cells.indices){val a=t.cells[i];val b=t.cells[(i+1)%t.cells.size];assertEquals(1,abs(a.first-b.first)+abs(a.second-b.second))}
        }
    }
    @Test fun deterministicGroundContactAndSocket(){
        for(v in CubeContinuum.tracks.indices){
            val a=CubeContinuum();val b=CubeContinuum();a.variant=v;b.variant=v
            assertEquals(-0.5f,a.snapshot().y,0f)
            var seenRoll=false;var seenFit=false;var last=0L
            repeat(3600){
                a.step(it.toLong(),1.0/120);b.step(it.toLong(),1.0/120)
                val f=a.snapshot();assertEquals(f,b.snapshot());assertTrue(f.rolls>=last);last=f.rolls
                if(f.phase=="Rolling"){
                    seenRoll=true
                    val angle=f.degrees*PI/180
                    assertEquals(0.0,f.y-0.5*(abs(cos(angle))+abs(sin(angle))),0.00001)
                    assertEquals(1f,abs(f.axisX)+abs(f.axisZ),0f)
                }else if(f.phase=="Fit"||f.phase=="Fitted"){seenFit=true;assertEquals(0f,f.x,0f);assertEquals(0f,f.z,0f);assertTrue(f.y in -0.5f..0.5f)}
            }
            assertTrue(seenRoll&&seenFit);assertTrue(a.snapshot().fits>0)
            a.reset(1);assertEquals(0L,a.snapshot().rolls);assertEquals(-0.5f,a.snapshot().y,0f)
        }
    }
    @Test fun stagesEvolveAndClassicStaysStable(){
        val a=CubeContinuum();a.variant=1
        val stages=mutableSetOf<Pair<Int,Int>>();var prev=0L
        repeat(120*120){i->a.step(i.toLong(),1.0/120);val f=a.snapshot();stages.add(f.trackW to f.trackD);assertTrue(f.stage>=prev);prev=f.stage}
        assertTrue(stages.size>1);assertTrue(prev>10)
        a.variant=5;repeat(120*60){a.step(it.toLong(),1.0/120)}
        val f=a.snapshot();assertTrue(f.classic);assertEquals(2,f.trackW);assertEquals(2,f.trackD)
    }
    @Test fun sharedSessionAndAudio(){
        val s=StudioSession("cube-continuum");s.configureExport(4,3,1.0)
        val audio=ConceptAudioTimeline(10,0.9f)
        repeat(300){i->if(i>0)s.advanceOffline(4);audio.observe(s.snapshot(),i*1_000_000_000L/30)}
        assertEquals(3,(s.snapshot() as CubeFrame).variant);assertTrue(audio.events>0)
        assertTrue(audio.pcm().any{it!=0.toShort()});s.close()
    }
}
