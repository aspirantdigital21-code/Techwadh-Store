package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class DominoCascadeTest{
    @Test fun presetsRoundTrip(){
        for(p in 0..4)for(m in 0..5)for(c in 0..3)for(mode in 0..1){
            val d=DominoDesign(p,m,c,mode,1,4,2,1)
            assertEquals(d,DominoDesign.decode(d.encode()))
        }
    }
    @Test fun geometryAndSeam(){
        for(p in 0..4)for(dir in 0..1){
            val l=DominoLayout(DominoDesign(path=p,direction=dir),64)
            assertEquals(20.0,l.pieces.last().size/l.pieces.first().size,1e-8)
            assertTrue(l.pieces.zipWithNext().all{(a,b)->hypot(a.x-b.x,a.z-b.z)>0})
            assertEquals(l.poses(0.0),l.poses(l.period))
            assertEquals(l.view(0.0),l.view(l.period))
            assertTrue(l.poses(l.pass*.5).any{abs(it.angle)>.1})
            assertTrue(l.poses(l.pass*.5).any{abs(it.angle)<.01})
            assertTrue(l.view(l.pass*.5).span>0)
        }
    }
    @Test fun gravityAndAudio(){
        val l=DominoLayout(DominoDesign(mode=1),32)
        val a=l.poses(l.pass*.5);assertTrue(a.any{abs(it.angle)>.1})
        assertTrue(a.all{abs(it.angle)<=1.42})
        val s=DominoCascade();s.reset(0)
        val audio=ConceptAudioTimeline(5,1f);val mute=ConceptAudioTimeline(5,0f)
        repeat(150){i->val f=s.snapshot();audio.observe(f,i*1_000_000_000L/30);mute.observe(f,i*1_000_000_000L/30);repeat(4){s.step(0,1.0/120)}}
        assertTrue(s.snapshot().impacts>0);assertTrue(audio.pcm().any{it!=0.toShort()});assertTrue(mute.pcm().all{it==0.toShort()})
    }
}
