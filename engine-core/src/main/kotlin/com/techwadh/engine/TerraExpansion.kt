package com.techwadh.engine

import kotlin.math.*

/** New deterministic stunt sectors; retained sector geometry reconstructs
 * exactly after native world rebasing and during offline frame rendering. */
object TerraExpansion {
    val names=listOf("Dragon fang gauntlet","Titan double fist","Thunder serpent","Spider web sweep",
        "Sky vault","Lava chasm","Frozen ravine","Floating stone crossing",
        "Razor crown","Twin scissor blades","Falling obelisk","Shifting temple",
        "Fire arch","Meteor barricade","Crystal needle field","Cyber pulse gate",
        "Banked serpentine","Wave crest","Retracting bridge","Oscillating deck",
        "Giant hammer vault","Dragon breath canyon","Triple rune hurdle","Summit leap")
    fun geometry(type:Int,s:Float,phase:Float):List<TerraBox>{
        require(type in 40..63)
        val b=ArrayList<TerraBox>()
        fun box(x:Float,y:Float,z:Float,hx:Float,hy:Float,hz:Float,mat:Int=0,motion:Int=0,amp:Float=0f,rate:Float=1f,qx:Float=0f,qy:Float=0f,qz:Float=0f,qw:Float=1f,friction:Float=.9f){
            b.add(TerraBox(TerraPose(x,y,s+z,qx,qy,qz,qw),hx,hy,hz,mat,motion,phase,amp,rate,friction))
        }
        fun deck(a:Float,z:Float,w:Float=3.65f,y:Float=0f,mat:Int=0,friction:Float=.9f)=box(0f,y-.2f,(a+z)*.5f,w,.2f,(z-a)*.5f,mat,friction=friction)
        fun slope(a:Float,z:Float,y0:Float,y1:Float){
            val angle=atan2(y1-y0,z-a);val half=hypot(z-a,y1-y0)*.5f
            box(0f,(y0+y1)*.5f-.2f*cos(angle),(a+z)*.5f+.2f*sin(angle),3.65f,.2f,half,qx=-sin(angle*.5f),qw=cos(angle*.5f))
        }
        fun hurdle(z:Float,height:Float,mat:Int=7,motion:Int=0,amp:Float=0f,rate:Float=1f)=box(0f,height*.5f,z,3.5f,height*.5f,.40f,mat,motion,amp,rate)
        when(type){
            40->{deck(0f,48f);hurdle(23f,1.35f,10,6,.35f,1.2f);hurdle(26f,1.35f,18,6,.25f,1.4f)}
            41->{deck(0f,48f);box(-.8f,.8f,23f,1.25f,.8f,.65f,11,5,.3f,1.25f);box(-.7f,.85f,26f,1.3f,.85f,.65f,11,5,.35f,1.5f)}
            42->{deck(0f,48f);hurdle(23f,1.25f,12,6,.48f,1.5f);hurdle(26f,.95f,12)}
            43->{deck(0f,48f);box(-.65f,.9f,23f,1.35f,.9f,.7f,13,1,.45f,1.1f);box(-.9f,.75f,26f,1.1f,.75f,.55f,13)}
            44->{deck(0f,48f);hurdle(24f,3.0f)}
            45->{deck(0f,21f);deck(29f,48f)}
            46->{deck(0f,6f);deck(6f,21f,mat=8,friction=.38f);deck(28f,48f)}
            47->{deck(0f,21f);deck(28f,34f,2.2f);deck(34f,48f)}
            48->{deck(0f,48f);hurdle(24f,1.5f,14,7,1.7f,1.3f)}
            49->{deck(0f,48f);hurdle(22f,.9f,14,7,1.2f,1.4f);hurdle(26f,.9f,14,7,1.5f,1.7f)}
            50->{deck(0f,48f);box(-.65f,1.1f,24f,1.55f,1.1f,.75f,15,5,.45f,1.35f)}
            51->{deck(0f,48f);box(-.75f,.9f,22f,1.35f,.9f,.5f,15,1,.4f);box(-.65f,.8f,27f,1.25f,.8f,.5f,16,1,.35f)}
            52->{deck(0f,48f);hurdle(24f,1.6f,10,6,.35f,1.8f);for(side in listOf(-1f,1f))box(side*3.1f,2.5f,24f,.35f,2.5f,.6f,15)}
            53->{deck(0f,48f);hurdle(22f,1.4f,15);hurdle(26f,1.2f,15,5,.18f,2f)}
            54->{deck(0f,48f);for(z in listOf(22f,24f,26f))hurdle(z,1.1f,16)}
            55->{deck(0f,48f);hurdle(22f,.7f,17,6,.2f,2f);hurdle(26f,1.4f,17,5,.2f,1.7f)}
            56->{deck(0f,10f);for(j in 0..11){val z=11f+2*j;val a=j/11f*2*PI.toFloat();val x=.8f*sin(a);val bank=.065f*cos(a);box(x,-.18f,z,3.2f,.23f,1.20f,0,qz=sin(bank),qw=cos(bank))};deck(34f,48f)}
            57->{deck(0f,12f);slope(12f,20f,0f,1.5f);slope(20f,28f,1.5f,0f);deck(28f,48f)}
            58->{deck(0f,21f);box(0f,-.2f,24.5f,3.6f,.2f,3.5f,5,8,2.5f,.75f);deck(28f,48f)}
            59->{deck(0f,48f);box(0f,.55f,24f,3.5f,.55f,.45f,16,5,.35f,1.4f)}
            60->{deck(0f,48f);hurdle(24f,2.2f,11,5,.3f,.9f)}
            61->{deck(0f,21f);deck(28f,48f);box(-3.3f,1.1f,25f,.4f,1.1f,1f,10,6,.2f,1.4f)}
            62->{deck(0f,48f);for(z in listOf(22f,24.5f,27f))hurdle(z,1.2f,7)}
            63->{deck(0f,15f);slope(15f,21f,0f,1.2f);deck(29f,48f)}
        }
        return b
    }
    private val gaps=setOf(45,46,47,58,61,63)
    private val dodges=setOf(41,43,50,51)
    private val high=setOf(44,48,52,53,60,62)
    fun command(track:TerraTrack,d:TerraDesign,s:FloatArray,t:Double,score:Long):TerraCommand{
        val m=track.module(s[2]);val local=s[2]-m.start;val type=m.type
        val gap=type in gaps;val dodge=type in dodges;val roll=type==56||type==57
        val desired=if(local<5f||local>39f)TerraChaos.speed(score,d.chaos,true,d.finalCourse) else min(TerraChaos.speed(score,d.chaos,true,d.finalCourse),if(roll)15f else if(gap)12f else 12.8f)
        val v=if(type in high)11.5f else if(type==63)8.5f else if(gap)9.8f else 9.2f
        val mark=if(gap)21f else 23f
        // Compute launch lead from measured approach speed and ballistic apex.
        // Large jumps begin sufficiently early for a grounded impulse, not an
        // animation timer; low-speed fallback keeps the takeoff on the deck.
        val lead=if(gap)2f else max(3.2f,s[9]*v/9.81f*.64f)
        val delta=mark-local
        val jump=!dodge&&!roll&&s[9]>4f&&delta in (lead-.70f)..(lead+.70f)
        val lane=if(dodge&&local in 6f..30f)forecastLane(track,m,s,t,d.radius) else 0f
        return TerraCommand(((lane-s[0])*14f-s[7]*6f).coerceIn(-18f,18f),((desired-s[9])*5f).coerceIn(-18f,20f),jump,v)
    }
    /** Three candidate lanes, with time-shifted kinematic clearance estimates.
     * This is a bounded analytic planner, not a scripted position trajectory. */
    private fun forecastLane(track:TerraTrack,m:TerraModule,s:FloatArray,t:Double,r:Float):Float{
        var best=2.05f;var merit=-100f
        for(lane in floatArrayOf(2.05f,2.35f,2.65f)){
            var clearance=3f
            for(o in track.boxes){
                if(o.material !in 10..18||o.base.z !in (m.start+18f)..(m.start+30f))continue
                val eta=max(0f,o.base.z-s[2])/max(5f,s[9])
                for(offset in listOf(-.20,0.0,.20)){
                    val p=o.pose(t+eta+offset)
                    clearance=min(clearance,abs(lane-p.x)-o.hx-r)
                }
            }
            val value=min(clearance,1.3f)-abs(lane-s[0])*.10f-abs(lane-2.05f)*.25f
            if(value>merit){merit=value;best=lane}
        }
        return best
    }
    /** Conservative sphere-to-oriented-box proximity, including kinematic pose.
     * Only non-intersecting side/overhead encounters qualify for near-miss credit. */
    fun nearMiss(track:TerraTrack,s:FloatArray,t:Double,r:Float):Boolean{
        if(s[9]<5f)return false
        for(o in track.boxes){
            if((o.material!=7&&o.material !in 10..18)||abs(o.base.z-s[2])>5f)continue
            val p=o.pose(t);val x=s[0]-p.x;val y=s[1]-p.y;val z=s[2]-p.z
            val tx=2f*(-p.qy*z+p.qz*y);val ty=2f*(-p.qz*x+p.qx*z);val tz=2f*(-p.qx*y+p.qy*x)
            val lx=x+p.qw*tx+(-p.qy*tz+p.qz*ty)
            val ly=y+p.qw*ty+(-p.qz*tx+p.qx*tz)
            val lz=z+p.qw*tz+(-p.qx*ty+p.qy*tx)
            val dx=max(0f,abs(lx)-o.hx);val dy=max(0f,abs(ly)-o.hy);val dz=max(0f,abs(lz)-o.hz)
            val clearance=sqrt(dx*dx+dy*dy+dz*dz)-r
            if(clearance in .06f.. .32f)return true
        }
        return false
    }
}
