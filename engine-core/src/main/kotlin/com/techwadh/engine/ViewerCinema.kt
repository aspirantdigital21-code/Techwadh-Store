package com.techwadh.engine

import kotlin.math.*
import com.techwadh.engine.NestedCinema.Camera
import com.techwadh.engine.NestedCinema.Incoming
import com.techwadh.engine.NestedCinema.V

/** Viewer-oriented camera. The azimuth is independent of the arrival direction.
 * A continuous bounded pan retains left/right/depth/oblique motion in the image.
 * All distances are normalized to the current aperture; no per-frame orbit. */
object ViewerCinema {
    const val PRE_START=36
    const val PRE_ROLLS=PRE_START-7
    private const val PAN=0.46
    fun phase(f:CubeFrame):Double=when(f.phase){
        "Rolling"->0.35*f.local
        "Fit"->0.35+0.13*f.local
        "Fitted"->0.48+0.12*f.local
        else->0.60+0.40*f.local
    }
    fun preProgress(p:Double):Double{
        val x=(p/0.60).coerceIn(0.0,1.0)
        // Distant portion moves faster; approach decelerates before the close shot.
        return 1.0-(1.0-x)*(1.0-x)
    }
    fun successor(f:CubeFrame):Incoming{
        val size=NestedCube.RATIO.toDouble()
        return if(f.phase=="Zoom")NestedCinema.incoming(f.variant,f.stage+1,7,NestedCube.LEAD_ROLLS,f.local.toDouble(),size)
        else NestedCinema.incoming(f.variant,f.stage+1,PRE_START,PRE_ROLLS,preProgress(phase(f)),size)
    }
    fun azimuth(v:Int,s:Long,p:Double):Double {
        // Global bounded shot orientation, never aligned to direction().
        val t=(s%11L).toDouble()+p
        // Periodic argument with exact stage-wrap continuity.
        return ((v-2)*3.0+32.0*sin(t*2.0*PI/11.0))*PI/180.0
    }
    private fun safety(target:V,az:Double,dist:Double,points:List<V>,aspect:Double):Camera{
        val basis=Camera(target,az,1.0)
        var d=dist
        for(p in points){
            val q=p-target
            d=max(d,q.dot(basis.back)+max(abs(q.dot(basis.right))/(NestedCinema.TAN*aspect*0.83),abs(q.dot(basis.up))/(NestedCinema.TAN*0.83)))
        }
        return Camera(target,az,d)
    }
    fun camera(f:CubeFrame,aspect:Double):Camera{
        require(aspect>0.0)
        val p=phase(f);val az=azimuth(f.variant,f.stage,p)
        val main=NestedCinema.active(f);val next=successor(f)
        val start=max(10.0,7.5/aspect);val middle=start*0.86
        val mainTarget=V(main.center.x*PAN,0.0,main.center.z*PAN)
        val nextTarget=V(next.center.x*PAN,0.0,next.center.z*PAN)
        val target:V
        val distance:Double
        when(f.phase){
            "Rolling"->{target=mainTarget;distance=start+(middle-start)*NestedCube.smooth(f.local.toDouble())}
            "Fit"->{target=mainTarget;distance=middle}
            "Fitted"->{target=mainTarget+(nextTarget-mainTarget)*NestedCube.smooth(f.local.toDouble());distance=middle}
            else->{target=nextTarget;distance=middle*(start/(3.0*middle)).pow(NestedCube.smooth(f.local.toDouble()))}
        }
        // Only the focused incoming cube is guaranteed within the safe rectangle.
        // A distant successor may naturally enter at the frame edge.
        val focus=if(f.phase=="Zoom")next else main
        val cavity=if(f.phase=="Zoom"||f.phase=="Fitted")NestedCube.RATIO.toDouble() else 1.0
        val bounds=NestedCinema.bounds(focus,cavity)
        val points=if(f.phase=="Fitted")bounds+NestedCinema.bounds(next,NestedCube.RATIO.toDouble()).filter{
            // Do not pull back for the distant successor until its approach reaches the shot.
            abs(next.center.x)+abs(next.center.z)<=2.34
        }else bounds
        return safety(target,az,distance,points,aspect)
    }
}
