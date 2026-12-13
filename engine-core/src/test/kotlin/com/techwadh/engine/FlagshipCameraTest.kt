package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class FlagshipCameraTest {
    @Test fun citySightlinesAvoidHighRises(){
        // Exact high-rise footprint from generate-flagship.py, including roof/window trim.
        for(i in 0..6)for(side in listOf(-1,1)){
            val x=side*(9+2*sin(i*2.1));val z=12+i*5.0
            val h=6+9*(.5+.5*sin(i*1.7+side))
            for(j in 0..350)for(mode in FlagshipCamera.names.indices){
                val s=FlagshipCamera.shot(j/10.0,mode,.55)
                for(k in 0..20){
                    val t=k/20.0
                    val px=s.eye.x+(s.target.x-s.eye.x)*t
                    val py=s.eye.y+(s.target.y-s.eye.y)*t
                    val pz=s.eye.z+(s.target.z-s.eye.z)*t
                    assertFalse(abs(px-x)<2.25&&abs(pz-z)<2.25&&py>1&&py<1+h+.2)
                }
            }
        }
    }
    @Test fun finiteAndContinuousDirector(){
        var last=FlagshipCamera.shot(0.0,0,.55)
        for(i in 1..1660){
            val z=i/10.0
            val s=FlagshipCamera.shot(z,0,.55)
            assertTrue(listOf(s.eye.x,s.eye.y,s.eye.z,s.target.x,s.target.y,s.target.z).all{it.isFinite()})
            assertTrue(abs(s.eye.x-last.eye.x)+abs(s.eye.y-last.eye.y)+abs(s.eye.z-last.eye.z)<1.0)
            last=s
        }
    }
}
