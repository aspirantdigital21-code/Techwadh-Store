package com.techwadh.engine

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import kotlin.math.*

class TerraContinuousTest {
    @Test fun everyFamilyClearsWorstCaseObstacleEnvelope(){
        for(seed in 0..5)for(global in 0 until 38){
            val type=TerraContinuous.type(global,seed)
            val boxes=TerraContinuous.geometry(type,0f,global,.7f)
            for(i in 0..1920){
                val z=i*.025f
                val p=TerraContinuous.path(type,global,z,.55f)
                for(b in boxes){
                    val clear=TerraContinuous.clearance(p,b,.55f)
                    // Top of the deck is an intentional sphere contact; no
                    // other solid or moving envelope may be touched.
                    if(b.material==0||b.material==8)assertTrue("Deck penetration type=$type z=$z clearance=$clear",clear>=-.002f)
                    else assertTrue("Obstacle type=$type z=$z material=${b.material} clearance=$clear",clear>.10f)
                }
                if(p.y<.551f)assertTrue("Unsupported ground type=$type z=$z",boxes.any{(it.material==0||it.material==8)&&abs(p.x-it.base.x)+.55f<=it.hx+.001f&&abs(z-it.base.z)<=it.hz+.001f})
            }
        }
    }
    @Test fun eachBlockIncludesAllFamiliesAndWindowsMatch(){
        val d=TerraContinuous.normalize(TerraDesign())
        for(seed in 0..5){
            for(block in 0..7)assertEquals(TerraContinuous.families.toSet(),(0 until 19).map{TerraContinuous.type(block*19+it,seed)}.toSet())
            for(origin in 0..90 step 3){
                val a=TerraTrack.create(d.copy(route=seed),0,0,origin,true,true)
                val b=TerraTrack.create(d.copy(route=seed),0,0,origin+3,true,true)
                assertEquals(a.modules.drop(3).map{it.type},b.modules.take(3).map{it.type})
                val old=a.boxes.filter{it.base.z>=144f}.map{it.copy(base=it.base.copy(z=it.base.z-144f))}
                assertEquals(old,b.boxes.filter{it.base.z<144f})
            }
        }
    }
    @Test fun twoHoursNonstopNoResetNoReverseNoDiscontinuity(){
        val s=TerraContinuousScene()
        try{
            s.reset(0);var previous=s.snapshot();var last=previous.ball[2].toDouble()
            var prevSpeed=previous.ball[9];var prevScore=previous.score
            var rebases=0
            repeat(864000){i->
                s.step(i.toLong(),1.0/120)
                if(i%12==0){
                    val f=s.snapshot();val position=f.streamStart*48.0+f.ball[2]
                    assertTrue(position>last);assertTrue(f.ball[9]>=prevSpeed-1e-5f)
                    assertTrue(f.score>=prevScore&&f.status==0&&f.attempts==1&&f.automatic&&f.continuous)
                    assertTrue(f.ball.all{it.isFinite()}&&f.camera.all{it.isFinite()})
                    assertTrue(f.ball[2] in 0f..288f)
                    assertEquals(1f,sqrt((3..6).sumOf{(f.ball[it]*f.ball[it]).toDouble()}).toFloat(),.001f)
                    if(f.streamStart!=previous.streamStart){rebases++;assertTrue(position-last<3f)}
                    if(i%120==0)assertTrue(abs(f.camera[2]-f.ball[2])<5f)
                    last=position;prevSpeed=f.ball[9];prevScore=f.score;previous=f
                }
            }
            val f=s.snapshot();assertTrue(rebases>100&&f.distance>100000&&f.jumps>100&&f.coins>1000)
            assertTrue(f.ball[9]>25f&&f.ball[9]<=26.001f)
            val buf=ByteArrayOutputStream();DataOutputStream(buf).use{f.writeUltimate(it)}
            val restored=DataInputStream(ByteArrayInputStream(buf.toByteArray())).use{TerraFrame.readContinuous(it)}
            assertTrue(restored.continuous);assertEquals(f.score,restored.score);assertArrayEquals(f.ball,restored.ball,0f)
        }finally{s.close()}
    }
    @Test fun studioOnlyUsesOneRunAndPresentationDoesNotReset(){
        val s=StudioSession("terra-roll")
        try{
            s.advanceOffline(1200);val a=s.snapshot() as TerraFrame
            s.variant(TerraDesign(course=0,mode=0,studio=3,quality=0,skin=3,camera=4).encode())
            s.parameter(4);s.speed=2.0;s.terraRetry();s.terraJump();s.terraInput(1f,-1f,true,true)
            val b=s.snapshot() as TerraFrame
            assertTrue(b.continuous&&b.automatic&&b.design.course==2&&b.design.camera==0)
            assertEquals(1.0,s.speed,0.0);assertEquals(a.distance,b.distance);assertEquals(a.score,b.score)
            assertEquals(0,b.parameter);assertEquals(3,b.design.skin)
            s.advanceOffline(120);assertTrue((s.snapshot() as TerraFrame).distance>b.distance)
        }finally{s.close()}
    }
}
