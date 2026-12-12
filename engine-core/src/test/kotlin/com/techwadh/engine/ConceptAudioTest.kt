package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
class ConceptAudioTest {
    @Test fun exactLengthAndSampleTiming(){
        val a=ConceptAudioTimeline(2,0.9f);a.event(500_000_000,2,false);a.event(520_000_000,2,true)
        val p=a.pcm();assertEquals(96000,p.size);assertEquals(1,a.events)
        assertTrue(p.take(24000).all{it==0.toShort()});assertTrue(p.drop(24000).any{it!=0.toShort()})
        assertTrue(p.drop(48000).all{it==0.toShort()})
    }
    @Test fun deterministicAndMuted(){
        val a=ConceptAudioTimeline(1,1f);val b=ConceptAudioTimeline(1,1f);val c=ConceptAudioTimeline(1,0f)
        for(x in listOf(a,b,c)){x.event(0,2,true);x.event(90_000_000,4,false);x.event(990_000_000,3,true)}
        assertArrayEquals(a.pcm(),b.pcm());assertEquals(3,a.events);assertTrue(c.pcm().all{it==0.toShort()})
    }
    @Test fun sceneEventsAreGenerated(){
        for(id in listOf("recursive-squares","multiplication-reactor")){
            val s=StudioSession(id);val a=ConceptAudioTimeline(10,0.9f)
            for(i in 0 until 300){if(i>0)s.advanceOffline(4);a.observe(s.snapshot(),i*1_000_000_000L/30)}
            assertTrue(id,a.events>0);assertTrue(a.pcm().any{it!=0.toShort()});s.close()
        }
    }
}
