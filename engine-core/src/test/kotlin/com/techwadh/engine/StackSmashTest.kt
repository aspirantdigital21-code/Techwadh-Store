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
        assertTrue(bounced);assertTrue("height $height",height in .96..1.01)
        assertEquals(0,manual.snapshot().cleared)
        // Test the actual automatic behavior, not just the charge constant:
        // each profile must show a full rebound before fire and not fire early.
        for(v in 0..4){
            val auto=StackSmash();auto.variant=v;auto.parameter=2;auto.reset(0);auto.auto(true)
            var fired=false;var apex=0.0;var previousBounces=0L;var bounceLayer=-1
            var breaksAtFire=0
            var previous=auto.snapshot()
            var lastBreak=-10.0
            for(i in 0 until 120*25){
                auto.step(i.toLong(),1.0/120)
                val f=auto.snapshot()
                if(f.events[0]>previousBounces){previousBounces=f.events[0];bounceLayer=f.cleared}
                if(bounceLayer==f.cleared&&f.events[0]>0){
                    apex=maxOf(apex,f.cleared*StackDesign.SPACE-StackDesign.RADIUS-f.depth)
                    if(f.velocity<0)assertFalse(f.smashing)
                }
                // Before first fire, each fixed step applies decay only after
                // the grace period, then adds charge for a newly broken layer.
                // A count of 12 cleared layers is not a guarantee of 6 charge:
                // intervening hazard waits may have drained the meter.
                val delta=f.events[1]-previous.events[1]
                assertTrue(delta in 0L..1L)
                val decay=if(f.time-lastBreak>1.2)1.25/120 else 0.0
                val expected=(previous.charge-decay).coerceAtLeast(0.0)+delta*.5
                if(delta>0)lastBreak=f.time
                if(f.events[2]>0){
                    assertTrue("early fire v$v at ${f.time}",f.time>=3.0)
                    assertTrue("premature charge activation v$v",expected>=18.0-1e-7)
                    assertEquals(0.0,f.charge,1e-7)
                    assertTrue(f.cleared>=36);breaksAtFire=f.cleared;fired=true;break
                }
                assertTrue("missed activation v$v",expected<18.0+1e-7)
                assertEquals("charge v$v tick $i",expected,f.charge,1e-7)
                previous=f
            }
            assertTrue("no fire variant $v",fired)
            assertTrue("auto apex v$v $apex",apex in .96..1.01)
            println("Stack v$v: first fire after $breaksAtFire layers, apex $apex")
        }
    }
    @Test fun offlineAuto(){
        val s=StudioSession("stack-smash");s.configureExport(0,0,1.0);s.advanceOffline(120*20)
        val f=s.snapshot() as StackFrame;assertTrue(f.automatic);assertTrue(f.events[5]>0);s.close()
    }
}
