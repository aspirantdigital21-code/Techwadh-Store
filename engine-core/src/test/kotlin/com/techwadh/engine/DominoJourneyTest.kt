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
            val mid=poses.filter{it.piece.size in .1..2.0}
            assertTrue(mid.size>=10)
            val q=mid.zipWithNext().map{(a,b)->b.piece.size/a.piece.size}
            assertTrue(q.all{abs(it-1.15)<1e-6})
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
    @Test fun audioNeverRewinds(){
        val j=DominoJourney(DominoDesign(),64)
        var n=-1L
        repeat(1200){val (hits,tone)=j.contacts(it/30.0);assertTrue(hits>=n);assertTrue(tone in 0..4);n=hits}
        assertTrue(n>60)
    }
}
