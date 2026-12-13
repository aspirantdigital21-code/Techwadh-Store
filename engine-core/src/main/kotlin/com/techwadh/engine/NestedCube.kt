package com.techwadh.engine

import kotlin.math.*

/** Each fitted shell has an actual central aperture of one third its outer width.
 * Coordinates are normalized to the current incoming cube's width. No shrinking
 * floating-point world coordinates or accumulating geometry across stages. */
object NestedCube {
    const val RATIO=1f/3f
    const val APPROACH=1.35
    const val SEAT=0.48
    const val ZOOM=1.35
    const val MAIN_ROLLS=3
    const val LEAD_ROLLS=4
    const val ROLLS_PER_STAGE=MAIN_ROLLS+LEAD_ROLLS
    data class Pose(val x:Float,val y:Float,val axisZ:Float,val degrees:Float,val completed:Int)
    fun direction(variant:Int,stage:Long):Int=when(variant){1->-1;2,4->if(stage%2L==0L)1 else -1;else->1}
    fun smooth(value:Double):Double {val x=value.coerceIn(0.0,1.0);return x*x*(3.0-2.0*x)}
    fun pose(start:Int,steps:Int,progress:Double,dir:Int):Pose{
        require(start>=steps&&steps>0&&abs(dir)==1)
        val t=progress.coerceIn(0.0,1.0)*steps
        if(t>=steps)return Pose((-dir*(start-steps)).toFloat(),0.5f,dir.toFloat(),(start-steps)*90f,steps)
        val i=floor(t).toInt()
        val angle=smooth(t-i)*PI/2.0
        val shift=0.5-0.5*cos(angle)+0.5*sin(angle)
        return Pose((dir*(-start+i+shift)).toFloat(),(0.5*(cos(angle)+sin(angle))).toFloat(),dir.toFloat(),((start-i)*90.0-angle*180/PI).toFloat(),i)
    }
    fun zoomScale(progress:Float):Float=RATIO.toDouble().pow(smooth(progress.toDouble())).toFloat()
    fun frame(time:Double,variant:Int,dwell:Double):CubeFrame{
        val duration=APPROACH+SEAT+dwell+ZOOM
        val stage=floor(time/duration).toLong()
        val local=(time-stage*duration).coerceAtLeast(0.0)
        val dir=NestedCinema.direction(variant,stage)
        val base=stage*(ROLLS_PER_STAGE+ViewerCinema.PRE_ROLLS)
        var p=Pose(0f,0.5f,1f,0f,MAIN_ROLLS)
        var phase="Rolling";var zoom=0f;var fits=stage;var rolls=base
        when {
            local<APPROACH->{zoom=(local/APPROACH).toFloat();p=pose(3,MAIN_ROLLS,local/APPROACH,1);rolls+=p.completed}
            local<APPROACH+SEAT->{phase="Fit";zoom=((local-APPROACH)/SEAT).toFloat();p=p.copy(y=(0.5-smooth((local-APPROACH)/SEAT)).toFloat());rolls+=MAIN_ROLLS}
            local<APPROACH+SEAT+dwell->{phase="Fitted";p=p.copy(y=-0.5f);fits++;rolls+=MAIN_ROLLS;zoom=((local-APPROACH-SEAT)/dwell).coerceIn(0.0,1.0).toFloat()}
            else->{phase="Zoom";p=p.copy(y=-0.5f);fits++;zoom=((local-APPROACH-SEAT-dwell)/ZOOM).coerceIn(0.0,1.0).toFloat();rolls+=MAIN_ROLLS+pose(7,LEAD_ROLLS,zoom.toDouble(),1).completed}
        }
        // trackD=-2 identifies viewer-space cinema; -1 and 0 retain earlier recorded shots.
        // Existing recorded orbit frames retain positive dimensions and old rendering.
        val f=CubeFrame(p.x*dir.x,p.y,p.x*dir.z,-dir.z.toFloat(),dir.x.toFloat(),p.degrees,variant,rolls,fits,phase,0,0,stage,0,-2,zoom,false)
        val lead=if(phase=="Zoom")ViewerCinema.PRE_ROLLS else floor(ViewerCinema.preProgress(ViewerCinema.phase(f))*ViewerCinema.PRE_ROLLS).toInt()
        return f.copy(rolls=f.rolls+lead)
    }
}
