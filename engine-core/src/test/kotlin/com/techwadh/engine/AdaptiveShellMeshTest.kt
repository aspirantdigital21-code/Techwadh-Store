package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class AdaptiveShellMeshTest {
    @Test fun allShapePairsHaveClearanceAndCorrectSocket(){
        val shapes=ShapeNesting.Shape.entries
        for(outer in shapes)for(inner in shapes){
            val mesh=AdaptiveShellMesh.build(outer,inner,2)
            val floor=outer.height/2-inner.height*NestedCube.RATIO
            assertTrue(mesh.body.isNotEmpty())
            assertEquals(0,mesh.body.size%18)
            assertTrue(mesh.body.all{it.isFinite()})
            assertTrue((mesh.body.indices step 6).any{abs(mesh.body[it])<1e-7&&abs(mesh.body[it+2])<1e-7&&abs(mesh.body[it+1]-floor)<1e-6})
            for(a in AdaptiveShellMesh.angles(outer,inner)){
                val r=AdaptiveShellMesh.radius(inner,a)*NestedCube.RATIO
                assertTrue(r<AdaptiveShellMesh.radius(outer,a))
                assertTrue((mesh.body.indices step 6).any{abs(mesh.body[it]-r*cos(a))<1e-6&&abs(mesh.body[it+2]-r*sin(a))<1e-6&&abs(mesh.body[it+1]-floor)<1e-6})
            }
        }
    }
    @Test fun piecesStayWithinDisjointAngularSectors(){
        for(s in ShapeNesting.Shape.entries)for(part in 0..3){
            val m=AdaptiveShellMesh.build(s,s,0,part)
            assertTrue(m.body.isNotEmpty()&&m.panels.isNotEmpty())
            for(data in listOf(m.body,m.panels))for(i in data.indices step 6){
                val x=data[i].toDouble();val z=data[i+2].toDouble()
                if(hypot(x,z)<1e-7)continue
                val a=part*PI/2;val b=(part+1)*PI/2
                assertTrue(cos(a)*z-sin(a)*x>=-1e-6)
                assertTrue(x*sin(b)-z*cos(b)>=-1e-6)
            }
        }
    }
}
