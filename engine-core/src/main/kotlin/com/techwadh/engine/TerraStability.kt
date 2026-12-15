package com.techwadh.engine

import kotlin.math.*

/** Build-52 revision: original capture geometry stays unchanged. Creature bodies
 * are moved outside the rolling corridor into conservative solid bounds, and
 * attack visuals stay inside the actual moving box. */
object TerraStability {
    val dodges=setOf(25,27,32,41,43,50,51)
    private val gaps=setOf(28,33,36,39,45,46,47,58,61,63)
    private val rolls=setOf(56,57)
    fun geometry(boxes:List<TerraBox>,global:Int):List<TerraBox>{
        val out=ArrayList<TerraBox>(boxes.size+2)
        out.addAll(boxes)
        val creature=boxes.firstOrNull{it.material in 10..13||it.material==18}
        if(creature!=null){
            val side=if(global%2==0)1f else -1f
            val material=when(creature.material){11->22;12->23;13->24;else->21}
            // All decorative limbs are bounded by this solid hull, outside
            // the deck. Stable global sector parity survives every rebase.
            out.add(TerraBox(TerraPose(side*7.7f,3.6f,creature.base.z+1.5f),3.25f,1.95f,3.1f,material))
        }
        return out
    }
    /** Calculate a ballistic launch window from actual speed, obstacle envelope
     * and impulse. Keep the last chance open until the physical takeoff margin;
     * the scene's one-jump-per-encounter latch prevents repeated impulses. */
    fun launchLead(speed:Float,impulse:Float,height:Float,span:Float):Float{
        val g=9.81f
        val rise=(impulse-sqrt(max(0f,impulse*impulse-2*g*height)))/g
        val apex=impulse/g
        return max(3f,speed*(rise+apex)*.5f+span*.25f)
    }
    fun command(track:TerraTrack,d:TerraDesign,s:FloatArray,t:Double,score:Long):TerraCommand{
        val m=track.module(s[2]);val local=s[2]-m.start;val type=m.type
        if(type in 64..67)return TerraUltimate.command(track,d,s,score)
        val target=TerraChaos.speed(score,d.chaos,d.expanded,d.finalCourse)
        val gap=type in gaps;val dodge=type in dodges;val roll=type in rolls
        val high=type==44||type==29||type==60
        val cap=if(gap)11.8f else if(high)10.5f else if(roll)12f else if(dodge)12f else 11.4f
        // Brake before the hazard, not after entering its collider.
        val desired=if(local in 2f..37f)min(target,cap)else target
        val speed=max(4.5f,s[9])
        val impulse=if(type==44)11.8f else if(type==29||type==60)11.2f else if(gap)if(type==39||type==63)8.5f else 9.6f else 9.6f
        var first=48f;var last=0f;var top=0f
        val hazards=track.sectorHazards[(m.start/track.length).toInt()]
        for(o in hazards){
            first=min(first,o.base.z-m.start-o.hz)
            last=max(last,o.base.z-m.start+o.hz)
            top=max(top,o.base.y+o.hy+if(o.motion==5)abs(o.amplitude)else if(o.motion==6).12f else 0f)
        }
        val edge=if(gap){if(type in 45..47||type==58||type==61||type==63)21f else 22f}else if(first<48f)first else 24f
        val span=(last-first).coerceAtLeast(0f)
        val lead=if(gap)2.3f else launchLead(speed,impulse,top+d.radius+.25f,span)
        val delta=edge-local
        val jump=!dodge&&!roll&&s[9]>3.2f&&delta<=lead+.45f&&delta>=(if(gap).7f else 1.0f)
        var lane=0f
        if(dodge&&local in 5f..31f){
            var merit=-Float.MAX_VALUE
            for(candidate in floatArrayOf(-2.35f,2.35f,-2.7f,2.7f)){
                var clear=5f
                for(o in hazards){
                    if(o.base.z !in (m.start+16f)..(m.start+32f))continue
                    // Entire x-sweep envelope rather than instantaneous center.
                    val sweep=if(o.motion==1||o.motion==6)abs(o.amplitude)else 0f
                    clear=min(clear,abs(candidate-o.base.x)-o.hx-sweep-d.radius)
                }
                val value=clear-abs(candidate-s[0])*.045f
                if(value>merit){merit=value;lane=candidate}
            }
        }
        return TerraCommand(((lane-s[0])*14f-s[7]*6f).coerceIn(-18f,18f),((desired-s[9])*5f).coerceIn(-19f,20f),jump,impulse)
    }
}
