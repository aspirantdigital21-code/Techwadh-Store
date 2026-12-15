package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import kotlin.math.*
class TerraSceneTest {
    @Test fun catalogAndGeometry(){
        for(route in 0..5)for(size in 0..2)for(p in 0..4)for(round in 0..2){
            val d=TerraDesign(route=route,size=size);assertEquals(d,TerraDesign.decode(d.encode()))
            val t=TerraTrack.create(d,p,round)
            assertEquals(TerraDesign.lengths[p],t.modules.size);assertTrue(t.boxes.size<300)
            assertTrue(t.nativeBoxes().all{it.isFinite()})
            assertTrue(t.boxes.all{it.hx>0&&it.hy>0&&it.hz>0})
            for(j in 0..12){val a=FloatArray(t.moving.size*7);t.motion(j*.27,a);assertTrue(a.all{it.isFinite()})}
        }
    }
    @Test fun nativeRollingAndManualRelease(){
        val s=TerraScene();try{s.variant=TerraDesign(mode=0).encode();s.reset(0)
            s.input(0f,1f,true);repeat(110){s.step(it.toLong(),1.0/120)}
            val f=s.snapshot();assertTrue("Actual forward motion",f.ball[2]>3.5f)
            assertTrue("Actual rotation",abs(f.ball[3])>.01f||abs(f.ball[5])>.01f)
            s.input(0f,0f,false,true);repeat(120){s.step(it.toLong(),1.0/120)}
            assertTrue(s.snapshot().ball.all{it.isFinite()})
            val data=ByteArrayOutputStream();DataOutputStream(data).use{s.snapshot().write(it)}
            val g=DataInputStream(ByteArrayInputStream(data.toByteArray())).use{TerraFrame.read(it)}
            assertArrayEquals(s.snapshot().ball,g.ball,0f);assertEquals(s.snapshot().events,g.events)
        }finally{s.close()}
    }
    @Test fun actualNativeModuleTraversal(){
        val d=TerraDesign()
        val t=TerraTrack.create(d,3,0)
        for(module in t.modules){
            var success=false;var best=module.start;var attempts=0
            for(attempt in 0..2){
                if(success)break
                attempts++
                val h=TerraNative.create(t.nativeBoxes(),d.radius,TerraDesign.masses[d.mass]);assertTrue(h!=0L)
                val s=FloatArray(12);val motion=FloatArray(t.moving.size*7)
                try{
                    TerraNative.reset(h,0f,d.radius+.035f,module.start+2.5f,s)
                    // Wait in the safe entry zone with brake to vary hazard phase.
                    var time=0.0
                    repeat(attempt*150){
                        time+=1.0/120;t.motion(time,motion)
                        TerraNative.step(h,1f/120,0f,0f,motion,s)
                    }
                    for(i in 0 until 5400){
                        time+=1.0/120
                        val c=TerraPilot.command(t,d,s,time)
                        t.motion(time,motion);TerraNative.step(h,1f/120,c.ax,c.az,motion,s)
                        assertTrue(s.all{it.isFinite()})
                        best=max(best,s[2])
                        if(s[2]>=module.start+23f&&s[1]>-1f){success=true;break}
                        if(s[1]<-5f||abs(s[0])>10f)break
                    }
                }finally{TerraNative.destroy(h)}
            }
            assertTrue("Native module ${TerraTrack.names[module.type]} failed: best z=$best start=${module.start} attempts=$attempts",success)
        }
    }
    @Test fun nativeAutoProgressAndDeterminism(){
        val a=TerraScene();val b=TerraScene()
        try{a.parameter=0;b.parameter=0;a.reset(0);b.reset(0)
            var progress=0f;var airborne=false
            repeat(14400){i->a.step(i.toLong(),1.0/120);b.step(i.toLong(),1.0/120)
                if(i%60==0){val f=a.snapshot();val g=b.snapshot();assertTrue(f.ball.all{it.isFinite()});assertArrayEquals(f.ball,g.ball,1e-4f);assertEquals(f.attempts,g.attempts)
                    progress=max(progress,f.ball[2]);if(f.ball[10]<.5f&&f.ball[1]>1f)airborne=true}
            }
            assertTrue("Pilot must physically traverse the entire six-module classic course; z=$progress attempts=${a.snapshot().attempts} checkpoint=${a.snapshot().checkpoint}",a.snapshot().status==2)
            assertTrue("Native ramp must cause an airborne phase",airborne)
            println("Terra native pilot: maxZ=$progress attempts=${a.snapshot().attempts} checkpoint=${a.snapshot().checkpoint} airborne=$airborne status=${a.snapshot().status}")
        }finally{a.close();b.close()}
    }
}
