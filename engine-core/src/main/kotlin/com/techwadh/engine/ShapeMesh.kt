package com.techwadh.engine

import kotlin.math.*
import com.techwadh.engine.NestedCinema.V

/** Interleaved XYZ/normal mesh. Closed base, outer wall, real recessed inner wall,
 * annular top with individually inset mosaic panels. No dark decal pretending to be a hole. */
object ShapeMesh {
    data class Mesh(val body:FloatArray,val panels:FloatArray)
    fun build(shape:ShapeNesting.Shape,pattern:Int=0):Mesh{
        val body=ArrayList<Float>();val panels=ArrayList<Float>()
        val top=shape.height/2;val bottom=-top;val r=NestedCube.RATIO.toDouble();val floor=top-shape.height*r
        val outline=shape.outline
        fun point(i:Int,s:Double,y:Double):V{val p=outline[Math.floorMod(i,outline.size)];return V(p.x*s,y,p.z*s)}
        fun tri(out:MutableList<Float>,a:V,b:V,c:V,n:V){
            for(p in listOf(a,b,c)){out.add(p.x.toFloat());out.add(p.y.toFloat());out.add(p.z.toFloat());out.add(n.x.toFloat());out.add(n.y.toFloat());out.add(n.z.toFloat())}
        }
        fun quad(out:MutableList<Float>,a:V,b:V,c:V,d:V,n:V){tri(out,a,b,c,n);tri(out,a,c,d,n)}
        val up=V(0.0,1.0,0.0);val down=V(0.0,-1.0,0.0)
        for(i in outline.indices){
            val a=point(i,1.0,top);val b=point(i+1,1.0,top)
            val e=b-a;val l=hypot(e.x,e.z);val n=V(e.z/l,0.0,-e.x/l)
            val gap=if(pattern==2)0.0 else 0.0025*shape.height
            val rimA=point(i,0.994,top-gap);val rimB=point(i+1,0.994,top-gap)
            val wallA=point(i,1.0,top-2*gap);val wallB=point(i+1,1.0,top-2*gap)
            quad(body,point(i,1.0,bottom),point(i+1,1.0,bottom),wallB,wallA,n)
            val bevel=V(n.x*0.70710678,0.70710678,n.z*0.70710678)
            quad(body,wallA,wallB,rimB,rimA,bevel)
            tri(body,V(0.0,bottom,0.0),point(i,1.0,bottom),point(i+1,1.0,bottom),down)
            val c=point(i+1,r,top);val d=point(i,r,top)
            // Recessed top substrate, so inset panels produce genuine thin seams.
            quad(body,rimA,rimB,c-V(0.0,gap,0.0),d-V(0.0,gap,0.0),up)
            quad(body,d-V(0.0,gap,0.0),c-V(0.0,gap,0.0),point(i+1,r,floor),point(i,r,floor),n*(-1.0))
            tri(body,V(0.0,floor,0.0),point(i,r,floor),point(i+1,r,floor),up)
            val radial=when(pattern){1->2;2->1;3->1;4->9;5->8;else->if(shape==ShapeNesting.Shape.DISC)3 else 4}
            val across=when(pattern){1->2;2,4->1;3->if(shape==ShapeNesting.Shape.DISC)1 else 12;5->if(shape==ShapeNesting.Shape.DISC)2 else 12;else->when(shape){ShapeNesting.Shape.DISC->1;ShapeNesting.Shape.TRIANGLE->9;else->6}}
            fun at(u:Double,t:Double,y:Double):V{val outer=a*(1-u)+b*u;val s=r+(0.994-r)*t;return V(outer.x*s,y,outer.z*s)}
            if(pattern!=2)for(j in 0 until radial)for(k in 0 until across){
                val u0=(k+0.022)/across;val u1=(k+0.978)/across
                val t0=(j+0.022)/radial;val t1=(j+0.978)/radial
                val p0=at(u0,t0,top);val p1=at(u1,t0,top);val p2=at(u1,t1,top);val p3=at(u0,t1,top)
                quad(panels,p0,p1,p2,p3,up)
                // A thin raised edge gives a small real highlight and shadow seam.
                for((p,q) in listOf(p0 to p1,p1 to p2,p2 to p3,p3 to p0)){
                    val edge=q-p;val len=hypot(edge.x,edge.z)
                    val normal=V(-edge.z/len,0.0,edge.x/len)
                    quad(panels,p-V(0.0,gap,0.0),q-V(0.0,gap,0.0),q,p,normal)
                }
            }
        }
        return Mesh(body.toFloatArray(),panels.toFloatArray())
    }
}
