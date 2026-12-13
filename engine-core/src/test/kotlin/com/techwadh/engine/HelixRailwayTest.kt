package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class HelixRailwayTest{
    @Test fun gradeAndArcLength(){
        for(p in HelixRailway.profiles){
            val a=HelixRailway.point(p,0.0);val b=HelixRailway.point(p,p.turnLength)
            assertEquals(a.x,b.x,1e-9);assertEquals(a.z,b.z,1e-9);assertEquals(p.pitch,a.y-b.y,1e-9)
            for(i in 0..100){
                val s=i*p.turnLength/100;val t=HelixRailway.tangent(p,s)
                assertEquals(1.0,t.norm(),1e-9)
                val d=(HelixRailway.point(p,s+1e-4)-HelixRailway.point(p,s-1e-4))*(5000.0)
                assertEquals(0.0,(t-d).norm(),1e-7)
            }
        }
    }
    @Test fun bogiesAndSpacing(){
        for(p in HelixRailway.profiles)for(i in 0..100){
            val s=i*1.92;val c=HelixRailway.car(p,s)
            val a=HelixRailway.point(p,s-HelixRailway.BOGIE_OFFSET);val b=HelixRailway.point(p,s+HelixRailway.BOGIE_OFFSET)
            assertEquals(0.0,(c.center-(a+b)*.5).norm(),1e-8)
            assertEquals(0.0,c.right.dot(c.forward),1e-8);assertEquals(0.0,c.up.dot(c.forward),1e-8)
            assertEquals(1.0,c.up.y,0.15)
            val next=HelixRailway.car(p,s+HelixRailway.CAR_SPACING)
            assertTrue((next.center-c.center).norm()>HelixRailway.CAR_LENGTH)
        }
    }
    @Test fun deterministicGovernorAndLongRun(){
        for(v in 0..4){
            val a=HelixRailway();val b=HelixRailway();a.variant=v;b.variant=v;a.lengthIndex=4;b.lengthIndex=4
            var last=0.0;var joints=0L
            repeat(120*180){i->a.step(i.toLong(),1.0/120);b.step(i.toLong(),1.0/120)
                val f=a.snapshot();assertEquals(f,b.snapshot());assertTrue(f.distance>=last);assertTrue(f.joints>=joints)
                assertTrue(f.velocity<=f.profile.cruise*1.12+1e-9);last=f.distance;joints=f.joints}
            val f=a.snapshot();assertTrue(f.turns>5);assertTrue(f.velocity>f.profile.cruise*.7)
            assertEquals(48,f.wagons);assertTrue(f.localDistance in 0.0..f.profile.turnLength)
        }
    }
    @Test fun originRebaseCameraContinuity(){
        for(v in 0..4){
            val p=HelixRailway.profiles[v];val a=RailFrame(v,48,p.turnLength-1e-5,5.0,23);val b=a.copy(distance=p.turnLength+1e-5,joints=24)
            val ca=HelixRailway.camera(a,9.0/16);val cb=HelixRailway.camera(b,9.0/16)
            val shift=RailVec(0.0,p.pitch,0.0)
            assertTrue((ca.eye+shift-cb.eye).norm()<.001);assertTrue((ca.target+shift-cb.target).norm()<.001)
        }
    }
    @Test fun premiumDesigns(){
        for(env in 0..9)for(length in 0..2)for(stock in 0..2){
            val d=RailDesign(env,length,stock);assertEquals(d,RailDesign.decode(d.encode()))
            val s=StudioSession("helix-railway");s.configureExport(4,d.encode(),1.0)
            val f=s.snapshot() as RailFrame
            for(i in 0 until f.wagons){
                val a=HelixRailway.car(f.profile,HelixRailway.carDistance(f,i),f.bogieOffset)
                val b=HelixRailway.car(f.profile,HelixRailway.carDistance(f,i+1),f.bogieOffset)
                assertTrue((a.center-b.center).norm()>f.bodyLength+.25)
            }
            s.close()
        }
    }
    @Test fun dedicatedRailAudio(){
        val s=StudioSession("helix-railway");s.configureExport(2,RailDesign().encode(),1.0)
        val a=ConceptAudioTimeline(3,.8f);val b=ConceptAudioTimeline(3,0f)
        repeat(90){i->s.advanceOffline(4);a.observe(s.snapshot(),i*1_000_000_000L/30);b.observe(s.snapshot(),i*1_000_000_000L/30)}
        val pcm=a.pcm();assertTrue(pcm.any{it!=0.toShort()});assertTrue(b.pcm().all{it==0.toShort()})
        assertArrayEquals(pcm.copyOfRange(10000,14000),a.block(10000,4000))
        s.close()
    }
    @Test fun sessionAndAudio(){
        val s=StudioSession("helix-railway");s.configureExport(4,2,1.0)
        val audio=ConceptAudioTimeline(10,.7f)
        repeat(300){i->s.advanceOffline(4);audio.observe(s.snapshot(),i*1_000_000_000L/30)}
        val f=s.snapshot() as RailFrame;assertEquals(48,f.wagons);assertEquals(2,f.variant);assertTrue(audio.events>0);assertTrue(audio.pcm().any{it!=0.toShort()})
        s.switchTo("cube-continuum");assertTrue(s.snapshot() is CubeFrame);s.close()
    }
}
