package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class DominoJourneyTest{
    @Test fun continuousScaleAndLoop(){
        for(path in 0..4)for(dir in 0..1){
            val j=DominoJourney(DominoDesign(path=path,direction=dir),64)
            val poses=j.poses(0.0)
            assertEquals(64,poses.size)
            assertTrue(poses.any{it.angle< -1.0})
            assertTrue(poses.any{abs(it.angle)<1e-8})
            assertTrue(poses.all{it.piece.size>0&&it.piece.x.isFinite()&&it.piece.z.isFinite()})
            assertEquals(poses,j.poses(DominoJourney.PERIOD))
            assertEquals(j.view(0.0),j.view(DominoJourney.PERIOD))
            // Boundary taper changes size intentionally; check contiguous,
            // fully weighted lattice samples rather than filtering by size.
            val mid=poses.subList(4,poses.size-4)
            for((a,b) in mid.zipWithNext()){
                assertEquals(1.15,b.piece.size/a.piece.size,1e-6)
            }
            // Lattice reindexing preserves positions, angles and colors at a step boundary.
            val a=j.poses(DominoJourney.STEP-1e-7);val b=j.poses(DominoJourney.STEP+1e-7)
            for(i in 6 until 57){
                val k=if(dir==0)i-1 else i+1
                assertEquals(a[i].piece.x,b[k].piece.x,1e-5)
                assertEquals(a[i].piece.z,b[k].piece.z,1e-5)
                assertEquals(a[i].angle,b[k].angle,1e-5)
                assertEquals(a[i].colorIndex,b[k].colorIndex)
            }
        }
    }
    @Test fun growthAndBoundaryTaperAcrossPresets(){
        val eps=1e-7
        val step=DominoJourney.STEP
        val period=DominoJourney.PERIOD
        for(count in DominoDesign.counts)for(scale in DominoDesign.growth.indices)for(dir in 0..1){
            val design=DominoDesign(scale=scale,direction=dir)
            val j=DominoJourney(design,count)
            val growth=DominoDesign.growth[scale]
            val start=j.poses(0.0)
            // At zero phase the first and last weights are smoothstep(.25)
            // and the minimum positive taper, respectively.
            assertEquals(.15625,start.first().piece.size/growth.pow(18-count),1e-6)
            assertEquals(.00001,start.last().piece.size/growth.pow(17),1e-6)
            for(t in listOf(0.0,.25*step,.75*step,step-eps,step+eps,period-eps,period)){
                val poses=j.poses(t)
                assertTrue(poses.all{it.piece.size.isFinite()&&it.piece.size>0})
                for((a,b) in poses.subList(4,count-4).zipWithNext()){
                    assertEquals("count=$count scale=$scale dir=$dir t=$t",growth,b.piece.size/a.piece.size,1e-6)
                }
            }
            for(boundary in listOf(step,period)){
                val a=j.poses(boundary-eps)
                val b=j.poses(boundary+eps)
                for(i in 5 until count-5){
                    val k=i+if(dir==0)-1 else 1
                    assertEquals(1.0,a[i].piece.size/b[k].piece.size,1e-6)
                    assertEquals(a[i].colorIndex,b[k].colorIndex)
                }
            }
        }
    }
    @Test fun audioNeverRewinds(){
        val j=DominoJourney(DominoDesign(),64)
        var n=-1L
        repeat(1200){val (hits,tone)=j.contacts(it/30.0);assertTrue(hits>=n);assertTrue(tone in 0..4);n=hits}
        assertTrue(n>60)
    }
}
