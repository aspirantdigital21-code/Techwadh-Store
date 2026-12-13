package com.techwadh.engine

import kotlin.math.*
import com.techwadh.engine.NestedCinema.V

/** A radial mesh with an exact, differently shaped next-generation socket.
 * All supported outlines are star-shaped about the origin. A shared angular
 * partition includes every vertex of both polygons, plus quadrant boundaries.
 * Intersecting each ray with original edges preserves the polygon geometry.
 * Optional sector parts are individually closed solids and tile the whole shell. */
object AdaptiveShellMesh {
    private const val EPS=1e-8
    private val tau=2*PI
    fun radius(shape:ShapeNesting.Shape,angle:Double):Double{
        val dx=cos(angle);val dz=sin(angle)
        var hit=Double.POSITIVE_INFINITY
        val points=shape.outline
        for(i in points.indices){
            val a=points[i];val b=points[(i+1)%points.size]
            val ex=b.x-a.x;val ez=b.z-a.z
            val den=dx*ez-dz*ex
            if(abs(den)<EPS)continue
            val distance=(a.x*ez-a.z*ex)/den
            val along=(a.x*dz-a.z*dx)/den
            if(distance>=-EPS&&along in -EPS..(1+EPS))hit=min(hit,distance)
        }
        check(hit.isFinite()&&hit>0){"Missing polygon ray intersection"}
        return hit
    }
    fun angles(outer:ShapeNesting.Shape,inner:ShapeNesting.Shape):List<Double>{
        val values=ArrayList<Double>()
        for(p in outer.outline+inner.outline){
            val a=atan2(p.z,p.x)
            values.add(if(a<0)a+tau else a)
        }
        for(i in 0..4)values.add(i*PI/2)
        val sorted=values.sorted()
        val distinct=ArrayList<Double>()
        for(a in sorted)if(distinct.isEmpty()||a-distinct.last()>EPS)distinct.add(a)
        return distinct
    }
    fun build(outer:ShapeNesting.Shape,inner:ShapeNesting.Shape,pattern:Int=0,sector:Int=-1):ShapeMesh.Mesh{
        require(sector in -1..3&&pattern in ShapeDesign.patterns.indices)
        val body=ArrayList<Float>();val panels=ArrayList<Float>()
        val top=outer.height/2;val bottom=-top
        val ratio=NestedCube.RATIO.toDouble();val floor=top-inner.height*ratio
        require(floor>bottom)
        val gap=if(pattern==2)0.0 else .0025*outer.height
        fun point(angle:Double,r:Double,y:Double)=V(cos(angle)*r,y,sin(angle)*r)
        fun o(angle:Double,y:Double)=point(angle,radius(outer,angle),y)
        fun i(angle:Double,y:Double)=point(angle,radius(inner,angle)*ratio,y)
        fun tri(out:MutableList<Float>,a:V,b:V,c:V,n:V){
            for(p in listOf(a,b,c)){out.add(p.x.toFloat());out.add(p.y.toFloat());out.add(p.z.toFloat());out.add(n.x.toFloat());out.add(n.y.toFloat());out.add(n.z.toFloat())}
        }
        fun quad(out:MutableList<Float>,a:V,b:V,c:V,d:V,n:V){tri(out,a,b,c,n);tri(out,a,c,d,n)}
        fun normal(a:V,b:V,sign:Double):V{
            val e=b-a;val l=hypot(e.x,e.z)
            check(l>EPS)
            return V(sign*e.z/l,0.0,-sign*e.x/l)
        }
        val up=V(0.0,1.0,0.0);val down=V(0.0,-1.0,0.0)
        val cuts=angles(outer,inner)
        for(k in 0 until cuts.lastIndex){
            val a=cuts[k];val b=cuts[k+1]
            if(sector>=0&&((a+b)/2<sector*PI/2||(a+b)/2>(sector+1)*PI/2))continue
            val oa=o(a,top-gap);val ob=o(b,top-gap);val ia=i(a,top-gap);val ib=i(b,top-gap)
            check(radius(outer,a)>ratio*radius(inner,a)&&radius(outer,b)>ratio*radius(inner,b))
            val n=normal(oa,ob,1.0)
            quad(body,o(a,bottom),o(b,bottom),ob,oa,n)
            tri(body,V(0.0,bottom,0.0),o(a,bottom),o(b,bottom),down)
            quad(body,ia,ib,ob,oa,up)
            quad(body,ia,ib,i(b,floor),i(a,floor),normal(ia,ib,-1.0))
            tri(body,V(0.0,floor,0.0),i(a,floor),i(b,floor),up)
            if(pattern!=2){
                val radial=when(pattern){1->2;3->1;4->9;5->8;else->4}
                val across=when(pattern){1->1;3->4;4->1;5->3;else->2}
                fun at(u:Double,v:Double):V{
                    val left=ia*(1-u)+ib*u;val right=oa*(1-u)+ob*u
                    val p=left*(1-v)+right*v
                    return V(p.x,top,p.z)
                }
                for(j in 0 until radial)for(m in 0 until across){
                    val u0=(m+.025)/across;val u1=(m+.975)/across
                    val t0=(j+.025)/radial;val t1=(j+.975)/radial
                    val p=at(u0,t0);val q=at(u1,t0);val rr=at(u1,t1);val ss=at(u0,t1)
                    quad(panels,p,q,rr,ss,up)
                    for((x,y) in listOf(p to q,q to rr,rr to ss,ss to p)){
                        val d=V(0.0,gap,0.0)
                        quad(panels,x-d,y-d,y,x,normal(x,y,-1.0))
                    }
                }
            }
        }
        if(sector>=0){
            // Close the two radial cuts: solid lower base and upper annulus.
            for(end in 0..1){
                val a=(sector+end)*PI/2
                val sign=if(end==0)1.0 else -1.0
                val n=V(sign*sin(a),0.0,-sign*cos(a))
                quad(body,V(0.0,bottom,0.0),o(a,bottom),o(a,floor),V(0.0,floor,0.0),n)
                quad(body,i(a,floor),o(a,floor),o(a,top-gap),i(a,top-gap),n)
            }
        }
        return ShapeMesh.Mesh(body.toFloatArray(),panels.toFloatArray())
    }
}
