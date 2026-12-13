package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class ContinuumModesTest {
    @Test fun nonzeroSeatEntryAndExactFinish(){
        for(v in ShapeDesign.shapePresets)for(stage in 0L..12L){
            val slope=ShapeNesting.seatSlope(v,stage,ShapeNesting.stageSteps(v))
            assertTrue(slope>0.0)
            assertTrue(ShapeNesting.contactEase(0.0001)>0.00005)
            assertEquals(0.0,ShapeNesting.seatEase(0.0,slope),0.0)
            assertEquals(1.0,ShapeNesting.seatEase(1.0,slope),0.0)
            assertTrue(ShapeNesting.seatEase(.01,slope)>0.002)
            val f=ContinuumModes.frame(stage*ContinuumModes.duration(.5)+NestedCube.APPROACH+0.001,v,2)
            assertTrue(f.y<ShapeNesting.shapeAt(v,stage).height/2)
        }
    }
    @Test fun mixedCameraAndPoseScaleHandoff(){
        val d=ContinuumModes.duration(.5)
        for(mode in listOf(0,1,5))for(s in 0L..18L){
            val v=ShapeDesign(12,mode=mode).encode()
            val before=ContinuumModes.frame((s+1)*d-1e-7,v,2).copy(local=1f)
            val after=ContinuumModes.frame((s+1)*d+1e-7,v,2)
            val next=ShapeNesting.successor(before)
            val r=NestedCube.RATIO.toDouble()
            assertEquals(next.center.x/r,after.x.toDouble(),.0001)
            assertEquals(next.center.y/r,after.y.toDouble(),.0001)
            assertEquals(next.center.z/r,after.z.toDouble(),.0001)
            val a=ShapeNesting.camera(before,9.0/16);val b=ShapeNesting.camera(after,9.0/16)
            assertEquals(a.eye.x/r,b.eye.x,.004);assertEquals(a.eye.y/r,b.eye.y,.004);assertEquals(a.eye.z/r,b.eye.z,.004)
        }
    }
    @Test fun deterministicMixedAndReverse(){
        val mixed=ShapeDesign(mode=1).encode()
        assertEquals(9,(0L..8L).map{ShapeNesting.shapeAt(mixed,it)}.toSet().size)
        val random=ShapeDesign(mode=5,evolution=true).encode()
        assertEquals(9,(0L..8L).map{ShapeNesting.shapeAt(random,it)}.toSet().size)
        var rolls=0L;var fits=0L
        val v=ShapeDesign(mode=3).encode()
        repeat(1000){i->val f=ContinuumModes.frame(i/30.0,v,2);assertTrue(f.rolls>=rolls&&f.fits>=fits);rolls=f.rolls;fits=f.fits}
        assertTrue(fits>0)
    }
    @Test fun modeEncodingAndSecondaryClock(){
        for(m in 0..5){val d=ShapeDesign(12,3,5,7,true,m);assertEquals(d,ShapeDesign.decode(d.encode()))}
        val f=ContinuumModes.frame(10.0,ShapeDesign(mode=4).encode(),2)
        val b=ContinuumModes.second(f);assertNotEquals(f.variant,b.variant);assertEquals(8.81,ContinuumModes.time(b),.001)
    }
    @Test fun fusionSectorsFinishTogether(){
        val v=ShapeDesign(13,mode=2).encode()
        for(part in 0..3){var last=Double.POSITIVE_INFINITY
            repeat(180){i->val f=ContinuumModes.frame(i/100.0,v,2);val y=ContinuumModes.fusionLift(f,part);assertTrue(y<=last+1e-5);last=y}
            assertEquals(0.0,ContinuumModes.fusionLift(ContinuumModes.frame(2.0,v,2),part),1e-8)
        }
    }
}
