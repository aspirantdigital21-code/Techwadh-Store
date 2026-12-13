package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class StackRigidTest{
    @Test fun shapesCoverTrackAndAreDistinct(){
        for(v in 0..4)for(s in 0..11){
            val vertices=StackShape.vertices(v,s)
            assertEquals(8,vertices.size)
            for(k in -12..12)assertTrue(StackShape.radialSupport(v,s,k*.02)>StackDesign.TRACK+StackDesign.RADIUS)
            for(face in StackShape.faces){
                val n=StackShape.normal(vertices,face);val p=vertices[face[0]]
                for(q in vertices)assertTrue(n.dot(q-p)<1e-7)
            }
        }
        assertEquals(5,(0..4).map{v->(0..11).map{StackShape.outer(v,it)}}.toSet().size)
    }
    @Test fun convexContactAndMomentum(){
        val a=StackRigid.create(0,0,0.0,0.0,2.0,0.0,0.0,0f,false)
        val b=StackRigid.create(0,0,0.0,0.0,-1.0,0.0,0.0,0f,false)
        a.p=RailVec(-.48,0.0,0.0);b.p=RailVec(.48,0.0,0.0)
        assertTrue(StackRigid.resolve(a,b))
        assertEquals(1.0,a.v.x+b.v.x,1e-8)
        assertTrue(a.v.x<2&&b.v.x> -1)
        b.p=RailVec(8.0,0.0,0.0);assertFalse(StackRigid.resolve(a,b))
    }
    @Test fun rotationRemainsOrthonormal(){
        val p=StackRigid.create(4,1,.4,0.0,0.0,1.0,6.0,0f,false)
        val l=mutableListOf(p)
        repeat(100){StackRigid.advance(l,1.0/120,50.0)}
        assertEquals(1.0,p.x.norm(),1e-7);assertEquals(1.0,p.y.norm(),1e-7)
        assertEquals(0.0,p.x.dot(p.y),1e-7);assertTrue(p.x.cross(p.y).dot(p.z)>.9999)
    }
}
