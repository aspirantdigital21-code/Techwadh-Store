package com.techwadh.engine

import kotlin.math.*

data class CubeTrack(val name:String,val w:Int,val d:Int){
    val cells:List<Pair<Int,Int>> = buildList {
        for(x in 0 until w)add(x to 0)
        for(z in 0 until d)add(w to z)
        for(x in w downTo 1)add(x to d)
        for(z in d downTo 1)add(0 to z)
    }
}
data class CubeFrame(val x:Float,val y:Float,val z:Float,val axisX:Float,val axisZ:Float,val degrees:Float,
    val variant:Int,val rolls:Long,val fits:Long,val phase:String,val targetX:Int,val targetZ:Int,
    val stage:Long=0,val trackW:Int=2,val trackD:Int=2,val local:Float=0f,val classic:Boolean=false)
class CubeContinuum:Scene<CubeFrame>{
    override val descriptor=SceneDescriptor("cube-continuum","Cube Continuum",1)
    private var time=0.0
    var variant=0
        set(v){require(ShapeDesign.valid(v));val change=ShapeDesign.decode(field);val next=ShapeDesign.decode(v);field=v;if(change.preset!=next.preset||change.movement!=next.movement||change.mode!=next.mode)reset(0)}
    var dwellIndex=2
        set(v){require(v in 0..4);field=v;reset(0)}
    private val track get()=tracks[ShapeDesign.decode(variant).preset]
    private var cachedStage=-1L;private var cachedVariant=-1;private var cachedTrack:CubeTrack?=null
    private fun stageTrack(stage:Long):CubeTrack {
        if(variant==5)return track
        if(cachedStage==stage&&cachedVariant==variant)return checkNotNull(cachedTrack)
        val sum=track.w+track.d;val choices=sum-3
        val w=if(stage==0L)track.w else 2+Math.floorMod(stage+stage/5+variant,choices.toLong()).toInt()
        val result=CubeTrack(track.name,w,sum-w);cachedStage=stage;cachedVariant=variant;cachedTrack=result;return result
    }
    private val dwell get()=dwells[dwellIndex]
    val cycleSeconds get()=if(variant==5)dwell+2*LIFT+track.cells.size*ROLL else NestedCube.APPROACH+NestedCube.SEAT+dwell+NestedCube.ZOOM
    override fun reset(seed:Long){time=0.0}
    override fun step(tick:Long,dtSeconds:Double){require(dtSeconds.isFinite()&&dtSeconds in 0.0..0.05);time+=dtSeconds}
    override fun snapshot():CubeFrame {
        if(variant!=5)return ContinuumModes.frame(time,variant,dwellIndex)
        val cycles=floor(time/cycleSeconds).toLong()
        val stageTrack=stageTrack(cycles);val cells=stageTrack.cells
        val local=(time-cycles*cycleSeconds).coerceAtLeast(0.0)
        fun frame(x:Float,y:Float,z:Float,ax:Float,az:Float,deg:Float,v:Int,rolls:Long,fits:Long,phase:String,tx:Int,tz:Int)=CubeFrame(x,y,z,ax,az,deg,v,rolls,fits,phase,tx,tz,cycles,stageTrack.w,stageTrack.d,(local/cycleSeconds).toFloat(),variant==5)
        val rollingTime=local-dwell-LIFT
        val baseRolls=cycles*cells.size
        if(local<dwell)return frame(0f,-0.5f,0f,0f,1f,0f,variant,baseRolls,cycles,"Fitted",0,0)
        if(rollingTime<0){
            val f=smooth((local-dwell)/LIFT)
            return frame(0f,(-0.5+f).toFloat(),0f,0f,1f,0f,variant,baseRolls,cycles,"Lift",0,0)
        }
        if(rollingTime>=cells.size*ROLL){
            val f=smooth((rollingTime-cells.size*ROLL)/LIFT)
            return frame(0f,(0.5-f).toFloat(),0f,0f,1f,0f,variant,baseRolls+cells.size,cycles,"Fit",0,0)
        }
        val i=floor(rollingTime/ROLL).toInt().coerceIn(cells.indices)
        val a=cells[i];val b=cells[(i+1)%cells.size];val dx=b.first-a.first;val dz=b.second-a.second
        val angle=smooth((rollingTime-i*ROLL)/ROLL)*PI/2
        val shift=0.5-0.5*cos(angle)+0.5*sin(angle)
        return frame((a.first+dx*shift).toFloat(),(0.5*(cos(angle)+sin(angle))).toFloat(),
            (a.second+dz*shift).toFloat(),dz.toFloat(),-dx.toFloat(),(angle*180/PI).toFloat(),
            variant,baseRolls+i,cycles,"Rolling",b.first,b.second)
    }
    override fun close(){time=0.0}
    companion object {
        const val LIFT=0.48;const val ROLL=0.48
        val dwells=listOf(0.15,0.3,0.5,0.8,1.2)
        val tracks=listOf(CubeTrack("Recursive Prism",3,3),CubeTrack("Mirror Nest",4,2),CubeTrack("Alternating Nest",2,4),CubeTrack("Ceramic Cascade",4,4),CubeTrack("Chromatic Depth",5,3),CubeTrack("Classic loop",2,2),CubeTrack("Hexagonal Prism · Honeycomb",2,2),CubeTrack("Triangular Prism · Mosaic",2,2),CubeTrack("Circular Disc · Concentric",2,2),CubeTrack("Octagonal Prism · Faceted",2,2),CubeTrack("Diamond Prism",2,2),CubeTrack("Pentagonal Prism",2,2),CubeTrack("Star Prism",2,2),CubeTrack("Cross Block",2,2))
        private fun smooth(t:Double):Double{val x=t.coerceIn(0.0,1.0);return x*x*(3-2*x)}
    }
}
