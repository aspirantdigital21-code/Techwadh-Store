package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
class StackSmashTest{
    @Test fun manualAndHazardRules(){
        val s=StackSmash();s.reset(0)
        repeat(240){s.step(it.toLong(),1.0/120)}
        assertEquals(0,s.snapshot().cleared);assertTrue(s.snapshot().events[0]>0)
        s.input(true)
        repeat(1200){s.step(it.toLong(),1.0/120)}
        val f=s.snapshot();assertTrue(f.cleared>0||f.status==1)
        if(f.status==1){s.input(false);s.input(true);assertEquals(0,s.snapshot().status);assertEquals(0,s.snapshot().cleared)}
    }
    @Test fun autoDeterministicAndCompletes(){
        for(v in 0..4){
            val a=StackSmash();val b=StackSmash()
            a.variant=v;b.variant=v;a.parameter=0;b.parameter=0;a.reset(5);b.reset(5);a.auto(true);b.auto(true)
            repeat(120*45){a.step(it.toLong(),1.0/120);b.step(it.toLong(),1.0/120)}
            val f=a.snapshot();val g=b.snapshot()
            assertTrue("variant $v",f.events[5]>0);assertEquals(0L,f.events[4]);assertTrue(f.events[2]>0||v==4)
            assertEquals(f.score,g.score);assertArrayEquals(f.debris,g.debris,0f);assertArrayEquals(f.rigid,g.rigid,0f);assertArrayEquals(f.events,g.events)
            assertEquals(2,f.geometry);assertTrue(f.rigid.all{it.isFinite()})
            assertTrue(f.depth.isFinite());assertTrue(f.debris.size<=StackDesign.MAX_DEBRIS*7)
        }
    }
    @Test fun audioAndMute(){
        val s=StackSmash();s.parameter=0;s.reset(4);s.auto(true)
        val audio=ConceptAudioTimeline(4,1f);val mute=ConceptAudioTimeline(4,0f)
        repeat(120){i->val f=s.snapshot();val ns=i*1_000_000_000L/30;audio.observe(f,ns);mute.observe(f,ns);repeat(4){s.step(0,1.0/120)}}
        assertTrue(audio.events>0);assertTrue(audio.pcm().any{it!=0.toShort()});assertTrue(mute.pcm().all{it==0.toShort()})
    }
    @Test fun denseFireBurstRetainsFragments(){
        val s=StackSmash();s.parameter=4;s.reset(21);s.auto(true)
        var peak=0;var fire=false
        val start=System.nanoTime()
        repeat(120*18){i->
            s.step(i.toLong(),1.0/120)
            if(i%4==0){val f=s.snapshot();peak=maxOf(peak,f.debris.size/7);fire=fire||f.power>0
                assertTrue(f.rigid.all{it.isFinite()});assertTrue(f.debris.all{it.isFinite()})}
        }
        assertTrue(fire);assertTrue("peak $peak",peak>=180);assertTrue(peak<=StackDesign.MAX_DEBRIS)
        println("Stack burst: peak $peak pieces, 2160 steps in "+(System.nanoTime()-start)/1e6+" ms on test host")
    }
    @Test fun tallerBounceAndSlowerCharge(){
        val manual=StackSmash();manual.reset(0)
        val contact=-StackDesign.RADIUS
        var height=0.0;var bounced=false
        repeat(240){i->
            manual.step(i.toLong(),1.0/120)
            val f=manual.snapshot()
            if(f.events[0]>0){bounced=true;height=maxOf(height,contact-f.depth)}
        }
        assertTrue(bounced);assertTrue("height $height",height in .64.. .72)
        assertEquals(0,manual.snapshot().cleared)
        val auto=StackSmash();auto.parameter=4;auto.reset(0);auto.auto(true)
        var fired=false
        for(i in 0 until 600){
            auto.step(i.toLong(),1.0/120)
            val f=auto.snapshot()
            if(f.events[2]>0){assertEquals(23,f.cleared);fired=true;break}
            assertTrue(f.charge<StackDesign.CHARGE)
            if(f.cleared==18)assertEquals(14.4,f.charge,1e-7)
        }
        assertTrue(fired)
    }
    @Test fun offlineAuto(){
        val s=StudioSession("stack-smash");s.configureExport(0,0,1.0);s.advanceOffline(120*20)
        val f=s.snapshot() as StackFrame;assertTrue(f.automatic);assertTrue(f.events[5]>0);s.close()
    }
}
