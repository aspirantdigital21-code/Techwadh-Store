package com.techwadh.engine
import kotlin.math.*

/** Convex solid sectors shared by collision and rendering. Each preset has a
 * different outline, with a common guaranteed-safe ball track. */
object StackShape {
    val names=listOf("Classic ring · aligned bands","Hexagon · spiral gates","Square · pulsing rotation","Star crown · counter rotation","Turbine · narrow windows")
    private val radii=listOf(doubleArrayOf(1.72),doubleArrayOf(1.96,1.697),
        doubleArrayOf(2.02,1.479,1.479),doubleArrayOf(2.04,1.53),doubleArrayOf(2.02,1.56,1.78))
    val faces=arrayOf(intArrayOf(0,1,2,3),intArrayOf(4,7,6,5),intArrayOf(0,4,5,1),intArrayOf(1,5,6,2),intArrayOf(2,6,7,3),intArrayOf(3,7,4,0))
    val edges=arrayOf(intArrayOf(0,1),intArrayOf(1,2),intArrayOf(2,3),intArrayOf(3,0),intArrayOf(0,4))
    fun types(v:Int)=radii[v].size
    fun type(v:Int,sector:Int)=sector%types(v)
    fun outer(v:Int,boundary:Int):Double{val a=radii[v];return a[(boundary%a.size+a.size)%a.size]}
    fun vertices(v:Int,s:Int):List<RailVec>{
        val h=PI/StackDesign.SEGMENTS;val a=-h+.004;val b=h-.004
        fun p(r:Double,angle:Double,y:Double)=RailVec(r*cos(angle)-1.12,y,r*sin(angle))
        val bottom=-StackDesign.THICK*.5;val top=-bottom
        val left=outer(v,s);val right=outer(v,s+1)
        return listOf(p(StackDesign.INNER,a,bottom),p(left,a,bottom),p(right,b,bottom),p(StackDesign.INNER,b,bottom),
            p(StackDesign.INNER,a,top),p(left,a,top),p(right,b,top),p(StackDesign.INNER,b,top))
    }
    fun normal(points:List<RailVec>,face:IntArray):RailVec{
        var n=(points[face[1]]-points[face[0]]).cross(points[face[2]]-points[face[0]]).unit()
        val center=face.map{points[it]}.reduce{a,b->a+b}*(.25)
        if(n.dot(center)<0)n=n*(-1.0)
        return n
    }
    fun radialSupport(v:Int,sector:Int,angle:Double):Double{
        val h=PI/StackDesign.SEGMENTS-.004
        val a=RailVec(outer(v,sector)*cos(h),0.0,-outer(v,sector)*sin(h))
        val b=RailVec(outer(v,sector+1)*cos(h),0.0,outer(v,sector+1)*sin(h))
        val dir=RailVec(cos(angle),0.0,sin(angle));val edge=b-a
        return (a.x*edge.z-a.z*edge.x)/(dir.x*edge.z-dir.z*edge.x)
    }
}
