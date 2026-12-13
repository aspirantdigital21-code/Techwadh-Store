package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class RailRoutesTest{
    @Test fun settingsRoundTrip(){
        for(r in RailDesign.routes.indices)for(c in RailDesign.cameras.indices)for(e in RailDesign.engines.indices){
            val d=RailDesign(5,2,1,r,c,e)
            assertEquals(d,RailDesign.decode(d.encode()))
        }
    }
    @Test fun longitudinalArcAndTwoLanes(){
        for(r in 1..4){
            val len=RailRoutes.length(r)
            assertTrue(len>=180)
            for(i in -100..100){
                val s=i*len/100
                val p=RailRoutes.point(r,s)
                val q=RailRoutes.point(r,s+len)
                assertEquals(180.0,q.z-p.z,.00001)
                assertEquals(p.x,q.x,.00001);assertEquals(p.y,q.y,.00001)
                assertEquals(3.6,(RailRoutes.point(r,s,3.6)-p).norm(),.00001)
                assertEquals(1.0,(RailRoutes.point(r,s+.01)-RailRoutes.point(r,s-.01)).norm()/.02,.005)
                val a=RailRoutes.bogie(r,s,0,1);val b=RailRoutes.bogie(r,s,1,-1)
                assertTrue(a.forward.dot(b.forward)<-.97)
                val car=RailRoutes.car(r,s,1.02)
                val next=RailRoutes.car(r,s+3.78,1.02)
                assertTrue((car.center-next.center).norm()>3.2)
            }
        }
    }
    @Test fun landscapesAndCameras(){
        val hashes=HashSet<Int>()
        for(r in 1..4){
            val mesh=RailScenery.routeLandscape(r,5)
            assertTrue(mesh.isNotEmpty()&&mesh.size%27==0&&mesh.all{it.isFinite()})
            assertTrue(hashes.add(mesh.contentHashCode()))
            for(c in RailDesign.cameras.indices){
                val f=RailFrame(RailDesign(5,2,1,r,c,0).encode(),48,80.0,6.0,32)
                val cam=HelixRailway.camera(f,9.0/16)
                assertTrue((cam.eye-cam.target).norm()>1.0)
            }
        }
    }
}
