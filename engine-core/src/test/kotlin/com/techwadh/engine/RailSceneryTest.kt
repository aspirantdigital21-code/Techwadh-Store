package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class RailSceneryTest{
    @Test fun tenDistinctLandscapesAndBoundedCore(){
        val hashes=HashSet<Int>()
        for(v in 0..9){
            val p=HelixRailway.profiles[v]
            val mesh=RailScenery.landscape(v,p)
            assertTrue(mesh.size>10000&&mesh.size<1000000&&mesh.size%27==0)
            assertTrue(mesh.all{it.isFinite()});assertTrue(hashes.add(mesh.contentHashCode()))
            val c=RailScenery.core(v,p,0)
            assertEquals(v in listOf(3,4,6,9),c.isEmpty())
            for(i in c.indices step 9)assertTrue(hypot(c[i].toDouble(),c[i+2].toDouble())<p.radius-1.7)
        }
    }
    @Test fun deterministicRebaseSurface(){
        val p=HelixRailway.profiles[0];val a=RailScenery.core(0,p,0);val b=RailScenery.core(0,p,1)
        val stride=48*6*9
        // All shared strips retain x/z/color; y shifts by one pitch.
        for(i in stride*6 until stride*7 step 9){
            val j=i-stride*6
            assertEquals(a[i],b[j],.0001f);assertEquals(a[i+2],b[j+2],.0001f)
            assertEquals(a[i+1]+p.pitch.toFloat(),b[j+1],.0001f)
            for(k in 6..8)assertEquals(a[i+k],b[j+k],.0001f)
        }
    }
}
