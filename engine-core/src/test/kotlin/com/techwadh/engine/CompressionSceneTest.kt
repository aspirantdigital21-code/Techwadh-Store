package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import kotlin.math.*

class CompressionSceneTest{
    @Test fun optionRoundTripAndGrowth(){
        val d=CompressionDesign();assertEquals(d,CompressionDesign.decode(d.encode()))
        var extreme=d
        for(i in CompressionDesign.choices.indices){for(v in CompressionDesign.choices[i].indices){val q=d.option(i,v);assertEquals(v,CompressionDesign.decode(q.encode()).values()[i])};extreme=extreme.option(i,CompressionDesign.choices[i].lastIndex)}
        assertEquals(extreme,CompressionDesign.decode(extreme.encode()))
        assertArrayEquals(longArrayOf(3,9,27,81,243),d.strengths(5))
        assertArrayEquals(longArrayOf(1,2,3,5,8),d.copy(progression=2).strengths(5))
        assertTrue(d.copy(factor=3).strengths(24).all{it in 1..CompressionDesign.MAX_HEALTH})
    }
    @Test fun deterministicAndBounded(){
        for(mode in 0..4)for(size in 0..3){
            val d=CompressionDesign(mode=mode,size=size,balls=3,speed=3,gravity=2,ceiling=3)
            val a=CompressionScene();val b=CompressionScene();a.variant=d.encode();b.variant=d.encode()
            a.parameter=4;b.parameter=4;a.reset(71);b.reset(71)
            repeat(2400){tick->
                a.step(tick.toLong(),1.0/120);b.step(tick.toLong(),1.0/120)
                if(tick%37==0){val f=a.snapshot();val g=b.snapshot()
                    assertArrayEquals(f.health,g.health);assertArrayEquals(f.balls,g.balls,0f);assertEquals(f.hits,g.hits);assertEquals(f.breaks,g.breaks)
                    assertTrue(f.bursts.size<=CompressionScene.MAX_BURSTS)
                    if(!f.finished){val r=d.radius;val floor=CompressionScene.layerY(f.health.size,f.cleared)
                        for(i in f.balls.indices step 2){assertTrue(f.balls[i].toDouble() in (r-1e-5)..(1-r+1e-5));assertTrue(f.balls[i+1].toDouble() in (f.ceiling+r-1e-5)..(floor-r+1e-5))}
                    }
                    assertTrue(f.health.all{it>=0});assertTrue(f.health.take(f.cleared).all{it==0L})
                }
            }
        }
    }
    @Test fun physicalCompressionAndReplay(){
        val a=CompressionScene();a.variant=CompressionDesign(ceiling=3,factor=3).encode()
        repeat(2400){a.step(it.toLong(),1.0/120)}
        val f=a.snapshot();assertTrue(f.finished);assertEquals(11,f.cleared);assertEquals(11L,f.breaks)
        val bytes=ByteArrayOutputStream();DataOutputStream(bytes).use{f.write(it)}
        val g=DataInputStream(ByteArrayInputStream(bytes.toByteArray())).use{CompressionFrame.read(it)}
        assertEquals(f.variant,g.variant);assertEquals(f.breaks,g.breaks);assertEquals(f.ceiling,g.ceiling,0f);assertArrayEquals(f.health,g.health);assertArrayEquals(f.balls,g.balls,0f);assertArrayEquals(f.trail,g.trail,0f);assertEquals(f.bursts,g.bursts)
        val pure=CompressionScene();pure.variant=CompressionDesign(mode=1).encode()
        repeat(600){pure.step(it.toLong(),1.0/120)}
        assertEquals(CompressionScene.START_CEILING.toFloat(),pure.snapshot().ceiling,0f);assertTrue(pure.snapshot().hits>0)
    }
    @Test fun visualOptionsDoNotResetSimulation(){
        val s=CompressionScene();repeat(120){s.step(it.toLong(),1.0/120)}
        val before=s.snapshot();s.variant=before.design.copy(material=5,trail=0,palette=1,audio=3).encode()
        val after=s.snapshot();assertEquals(before.seconds,after.seconds,0.0);assertEquals(before.hits,after.hits)
        assertArrayEquals(before.health,after.health);assertArrayEquals(before.balls,after.balls,0f);assertEquals(0,after.trail.size)
    }
    @Test fun infiniteAndAudio(){
        val s=CompressionScene();s.variant=CompressionDesign(mode=4,ceiling=3).encode();s.parameter=0
        repeat(3600){s.step(it.toLong(),1.0/120)}
        assertTrue(s.snapshot().round>0);assertTrue(s.snapshot().breaks>=5)
        for(i in 0..15){val p=CompressionAudio.pcm(i);assertTrue(p.any{it.toInt()!=0});assertTrue(p.all{abs(it.toInt())<=30000})}
    }
}
