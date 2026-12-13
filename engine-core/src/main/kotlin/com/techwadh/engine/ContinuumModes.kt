package com.techwadh.engine

import kotlin.math.*

/** Pure deterministic mode adapter, serialized through the existing CubeFrame fields.
 * Reverse is a time reversal of the real nesting path, not negative scale.
 * Double uses two independently timed viewports. Fusion uses four radial sectors. */
object ContinuumModes {
    fun duration(dwell:Double)=NestedCube.APPROACH+NestedCube.SEAT+dwell+NestedCube.ZOOM
    fun frame(time:Double,variant:Int,dwellIndex:Int):CubeFrame{
        val d=ShapeDesign.decode(variant);val dwell=CubeContinuum.dwells[dwellIndex]
        val f=ShapeNesting.frame(if(d.mode==3)-time else time,variant,dwell,true)
        val normal=if(d.mode==3)f.copy(rolls=-f.rolls,fits=-f.fits) else f
        if(d.mode==2){
            val pieces=(0..3).count{fusionLift(f,it)<=1e-8}
            return normal.copy(rolls=f.stage*4+pieces,targetX=dwellIndex)
        }
        return normal.copy(targetX=dwellIndex)
    }
    fun time(f:CubeFrame):Double{
        val dwell=CubeContinuum.dwells[f.targetX.coerceIn(0,4)]
        val local=when(f.phase){
            "Rolling"->NestedCube.APPROACH*f.local
            "Fit"->NestedCube.APPROACH+NestedCube.SEAT*f.local
            "Fitted"->NestedCube.APPROACH+NestedCube.SEAT+dwell*f.local
            else->NestedCube.APPROACH+NestedCube.SEAT+dwell+NestedCube.ZOOM*f.local
        }
        return f.stage*duration(dwell)+local
    }
    fun second(f:CubeFrame):CubeFrame{
        val d=ShapeDesign.decode(f.variant)
        val index=ShapeDesign.shapePresets.indexOf(if(d.preset in 0..4)0 else d.preset).coerceAtLeast(0)
        val other=d.copy(preset=ShapeDesign.shapePresets[(index+3)%9],mode=0,movement=0)
        return frame(time(f)*0.79+0.91,other.encode(),f.targetX.coerceIn(0,4))
    }
    fun fusionCamera(f:CubeFrame,aspect:Double):NestedCinema.Camera{
        val start=max(9.0,6.2/aspect)
        val q=if(f.phase=="Zoom")NestedCube.smooth(f.local.toDouble())else 0.0
        val dist=start*NestedCube.RATIO.toDouble().pow(q)
        return NestedCinema.Camera(NestedCinema.V(0.0,0.0,0.0),0.24,dist)
    }
    // Four disjoint radial sectors descend vertically in a staggered but overlapping
    // sequence. They share boundaries only, so insertion does not overlap volumes.
    fun fusionLift(f:CubeFrame,part:Int):Double{
        require(part in 0..3)
        val h=ShapeNesting.shapeAt(f.variant,f.stage).height
        val p=when(f.phase){
            "Rolling"->0.70*f.local
            "Fit"->0.70+0.30*f.local
            else->1.0
        }
        val q=((p-part*0.09)/0.73).coerceIn(0.0,1.0)
        return h*2.4*(1-ShapeNesting.seatEase(q,0.85))
    }
}
