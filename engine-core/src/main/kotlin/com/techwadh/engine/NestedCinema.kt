package com.techwadh.engine

import kotlin.math.*

/** Direction and camera are derived from stage, not wall-clock randomness.
 * Thus saved render states, live preview and offline export agree. */
object NestedCinema {
    data class V(val x:Double,val y:Double,val z:Double){
        operator fun plus(v:V)=V(x+v.x,y+v.y,z+v.z)
        operator fun minus(v:V)=V(x-v.x,y-v.y,z-v.z)
        operator fun times(s:Double)=V(x*s,y*s,z*s)
        fun dot(v:V)=x*v.x+y*v.y+z*v.z
    }
    data class Direction(val x:Int,val z:Int)
    fun direction(variant:Int,stage:Long):Direction{
        var n=stage+(-7046029254386353131L)*(variant+1L)
        n=(n xor (n ushr 30))*-4658895280553007687L
        n=(n xor (n ushr 27))*-7723592293110705685L
        val i=((n xor (n ushr 31)) and 3L).toInt()
        return when(i){0->Direction(1,0);1->Direction(0,1);2->Direction(-1,0);else->Direction(0,-1)}
    }
    data class Incoming(val center:V,val axisX:Float,val axisZ:Float,val angle:Float,val size:Double)
    fun incoming(variant:Int,stage:Long,start:Int,steps:Int,progress:Double,size:Double):Incoming{
        val d=direction(variant,stage);val p=NestedCube.pose(start,steps,progress,1)
        return Incoming(V(p.x*d.x*size,p.y*size,p.x*d.z*size),-d.z.toFloat(),d.x.toFloat(),p.degrees,size)
    }
    data class Camera(val target:V,val azimuth:Double,val distance:Double){
        val elevation=46.0*PI/180
        val back get()=V(sin(azimuth)*cos(elevation),sin(elevation),cos(azimuth)*cos(elevation))
        val right get()=V(cos(azimuth),0.0,-sin(azimuth))
        val up get()=V(-sin(azimuth)*sin(elevation),cos(elevation),-cos(azimuth)*sin(elevation))
        val eye get()=target+back*distance
        fun project(point:V,aspect:Double):Pair<Double,Double>{
            val d=point-target;val depth=distance-d.dot(back)
            return d.dot(right)/(depth*TAN*aspect) to d.dot(up)/(depth*TAN)
        }
    }
    val TAN=tan(43.0*PI/360)
    private fun azimuth(v:Int,s:Long):Double{
        val d=direction(v,s)
        // Slight off-axis view reveals both vertical side faces.
        val offset=(if(v%2==0)18.0 else -18.0)*PI/180
        return atan2(d.x.toDouble(),d.z.toDouble())+offset
    }
    private fun angleMix(a:Double,b:Double,t:Double):Double=a+atan2(sin(b-a),cos(b-a))*t
    fun bounds(cube:Incoming,cavitySize:Double):List<V>{
        val p=ArrayList<V>(12)
        val radius=0.708* cube.size
        // Conservative nominal cube envelope covers all intermediate roll angles.
        for(x in listOf(-radius,radius))for(y in listOf(-radius,radius))for(z in listOf(-radius,radius))
            p.add(cube.center+V(x,y,z))
        val r=cavitySize*0.5
        for(x in listOf(-r,r))for(z in listOf(-r,r))p.add(V(x,0.0,z))
        return p
    }
    private fun fit(cube:Incoming,cavity:Double,az:Double,scale:Double,aspect:Double):Camera{
        val target=V(cube.center.x*0.42,0.0,cube.center.z*0.42)
        val basis=Camera(target,az,1.0)
        var distance=4.15*scale
        for(p in bounds(cube,cavity)){
            val d=p-target
            distance=max(distance,d.dot(basis.back)+max(abs(d.dot(basis.right))/(TAN*aspect*0.83),abs(d.dot(basis.up))/(TAN*0.83)))
        }
        return Camera(target,az,distance)
    }
    fun active(f:CubeFrame)=Incoming(V(f.x.toDouble(),f.y.toDouble(),f.z.toDouble()),f.axisX,f.axisZ,f.degrees,1.0)
    fun next(f:CubeFrame,p:Double)=incoming(f.variant,f.stage+1,7,NestedCube.LEAD_ROLLS,p,NestedCube.RATIO.toDouble())
    fun camera(f:CubeFrame,aspect:Double):Camera{
        if(f.trackD==-2)return ViewerCinema.camera(f,aspect)
        require(aspect>0.0)
        val a=azimuth(f.variant,f.stage);val b=azimuth(f.variant,f.stage+1)
        val current=fit(active(f),1.0,a,1.0,aspect)
        if(f.phase=="Fitted"){
            val t=NestedCube.smooth(f.local.toDouble())
            val n=next(f,0.0)
            // Reframe during the seated hold, before the successor starts rolling.
            val target=fit(n,NestedCube.RATIO.toDouble(),b,1.0,aspect)
            val az=angleMix(a,b,t)
            val center=current.target*(1-t)+target.target*t
            val basis=Camera(center,az,1.0)
            var distance=current.distance*(1-t)+target.distance*t
            for(p in bounds(active(f),NestedCube.RATIO.toDouble())){
                val d=p-center
                distance=max(distance,d.dot(basis.back)+max(abs(d.dot(basis.right))/(TAN*aspect*0.83),abs(d.dot(basis.up))/(TAN*0.83)))
            }
            return Camera(center,az,distance)
        }
        if(f.phase=="Zoom"){
            return fit(next(f,f.local.toDouble()),NestedCube.RATIO.toDouble(),b,NestedCube.zoomScale(f.local).toDouble(),aspect)
        }
        return current
    }
}
