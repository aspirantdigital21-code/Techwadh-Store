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
    val variant:Int,val rolls:Long,val fits:Long,val phase:String,val targetX:Int,val targetZ:Int)
class CubeContinuum:Scene<CubeFrame>{
    override val descriptor=SceneDescriptor("cube-continuum","Cube Continuum",1)
    private var time=0.0
    var variant=0
        set(v){require(v in tracks.indices);field=v;reset(0)}
    var dwellIndex=2
        set(v){require(v in 0..4);field=v;reset(0)}
    private val track get()=tracks[variant]
    private val dwell get()=dwells[dwellIndex]
    val cycleSeconds get()=dwell+2*LIFT+track.cells.size*ROLL
    override fun reset(seed:Long){time=0.0}
    override fun step(tick:Long,dtSeconds:Double){require(dtSeconds.isFinite()&&dtSeconds in 0.0..0.05);time+=dtSeconds}
    override fun snapshot():CubeFrame {
        val cells=track.cells
        val cycles=floor(time/cycleSeconds).toLong()
        val local=(time-cycles*cycleSeconds).coerceAtLeast(0.0)
        val rollingTime=local-dwell-LIFT
        val baseRolls=cycles*cells.size
        if(local<dwell)return CubeFrame(0f,-0.5f,0f,0f,1f,0f,variant,baseRolls,cycles,"Fitted",0,0)
        if(rollingTime<0){
            val f=smooth((local-dwell)/LIFT)
            return CubeFrame(0f,(-0.5+f).toFloat(),0f,0f,1f,0f,variant,baseRolls,cycles,"Lift",0,0)
        }
        if(rollingTime>=cells.size*ROLL){
            val f=smooth((rollingTime-cells.size*ROLL)/LIFT)
            return CubeFrame(0f,(0.5-f).toFloat(),0f,0f,1f,0f,variant,baseRolls+cells.size,cycles,"Fit",0,0)
        }
        val i=floor(rollingTime/ROLL).toInt().coerceIn(cells.indices)
        val a=cells[i];val b=cells[(i+1)%cells.size];val dx=b.first-a.first;val dz=b.second-a.second
        val angle=smooth((rollingTime-i*ROLL)/ROLL)*PI/2
        val shift=0.5-0.5*cos(angle)+0.5*sin(angle)
        return CubeFrame((a.first+dx*shift).toFloat(),(0.5*(cos(angle)+sin(angle))).toFloat(),
            (a.second+dz*shift).toFloat(),dz.toFloat(),-dx.toFloat(),(angle*180/PI).toFloat(),
            variant,baseRolls+i,cycles,"Rolling",b.first,b.second)
    }
    override fun close(){time=0.0}
    companion object {
        const val LIFT=0.48;const val ROLL=0.48
        val dwells=listOf(0.15,0.3,0.5,0.8,1.2)
        val tracks=listOf(CubeTrack("Courtyard",2,2),CubeTrack("Wide circuit",4,2),CubeTrack("Tall circuit",2,4),CubeTrack("Grand square",4,4),CubeTrack("Gallery loop",5,3))
        private fun smooth(t:Double):Double{val x=t.coerceIn(0.0,1.0);return x*x*(3-2*x)}
    }
}
