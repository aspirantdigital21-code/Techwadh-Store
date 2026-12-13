package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class StackDebrisTest{
    private fun body(x:Double,v:Double)=StackDebris.Piece(x,0.0,0.0,v,0.0,0.0,0.0,0.0,0.0,0f,false)
    @Test fun collisionTransfersMomentum(){
        val a=body(-.48,2.0);val b=body(.48,-1.0)
        assertTrue(StackDebris.resolve(a,b))
        assertEquals(1.0,a.vx+b.vx,1e-8)
        assertTrue(a.vx<2.0&&b.vx> -1.0)
        assertTrue(a.x<-.48&&b.x>.48)
        assertTrue(a.vx*a.vx+b.vx*b.vx<=5.00001)
    }
    @Test fun distantPiecesDoNotInteract(){
        val a=body(-3.0,2.0);val b=body(3.0,-1.0)
        assertFalse(StackDebris.resolve(a,b));assertEquals(2.0,a.vx,0.0)
    }
    @Test fun shaftAndTopRebound(){
        val a=body(.76,-2.0);val b=body(1.5,0.0);b.y=-.31;b.vy=4.0
        StackDebris.advance(mutableListOf(a),1.0/120,0.0);StackDebris.advance(mutableListOf(b),1.0/120,0.0)
        assertTrue(a.x>=.78-1e-8&&a.vx>0)
        assertTrue(b.vy<0)
    }
    @Test fun shockwaveOriginCaptured(){
        val s=StackSmash();s.parameter=2;s.reset(9);s.auto(true)
        var seen=false
        repeat(3600){s.step(it.toLong(),1.0/120);val f=s.snapshot()
            if(f.power>2.0){seen=true;assertTrue(f.waveDepth.isFinite());assertTrue(f.depth>=f.waveDepth-1e-6)}
            assertTrue(f.debris.all{it.isFinite()})
        }
        assertTrue(seen)
    }
}
