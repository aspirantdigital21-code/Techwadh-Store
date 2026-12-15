package com.techwadh.engine

import kotlin.math.*
import kotlin.random.Random

/** Original fantasy sectors. Geometry is deterministic by seed and sector so
 * captured frames and streamed overlaps reconstruct identical colliders. */
object TerraChaos {
    val worlds=listOf("Enchanted Forest","Dragon Kingdom","Volcanic Realm","Frozen Peaks","Ancient Ruins","Cyber Realm","Cosmic Expanse")
    fun realm(sector:Long)=((sector/6)%worlds.size).toInt().coerceAtLeast(0)
    fun speed(score:Long,profile:Int,expanded:Boolean=false,ultimate:Boolean=false):Float{
        val base=when(profile){2->10f;3->8.5f;4->10.5f;6->8f;else->9f}
        val limit=if(ultimate)30.5f else if(expanded)27f else 21.5f
        return (base+(limit-base)*(1-exp(-score.coerceAtLeast(0).toDouble()/18000.0)).toFloat()).coerceAtMost(limit)
    }
    fun type(global:Int,profile:Int,seed:Int,expanded:Boolean=false,ultimate:Boolean=false):Int{
        if(ultimate){if(global in 0..7)return listOf(64,66,65,67,44,40,63,29)[global];val rng=Random(global*16777619+seed*997+profile*31);return if(rng.nextInt(4)==0)64+rng.nextInt(4) else 24+rng.nextInt(40)}
        if(expanded&&global>=0){if(global<8)return listOf(40,41,44,49,24,29,52,63)[global];val rng=Random(global*16777619+seed*997+profile*31);return if(rng.nextInt(5)==0)24+rng.nextInt(16) else 40+rng.nextInt(24)}
        if(global<6)return listOf(24,29,25,28,31,26)[global.coerceAtLeast(0)]
        val random=Random(global*16777619+seed*997+profile*31)
        val pool=when(profile){3->listOf(28,29,30,33,36,39,24,37);2->listOf(24,25,30,31,32,35,37,38);else->(24..39).toList()}
        val advanced=pool.filter{it in listOf(28,29,30,31,33,36,37,39)}
        val pressure=(.20+global.coerceAtLeast(0)*.008).coerceAtMost(.78)
        val selected=if(advanced.isNotEmpty()&&random.nextDouble()<pressure)advanced else pool
        return selected[random.nextInt(selected.size)]
    }
    fun geometry(type:Int,s:Float,phase:Float):List<TerraBox>{
        if(type==66)return TerraUltimate.bridge(s)
        if(type>=40)return TerraExpansion.geometry(type,s,phase)
        val b=ArrayList<TerraBox>()
        fun box(x:Float,y:Float,z:Float,hx:Float,hy:Float,hz:Float,mat:Int=0,motion:Int=0,amp:Float=0f,rate:Float=.9f,friction:Float=.9f,qx:Float=0f,qw:Float=1f){
            b.add(TerraBox(TerraPose(x,y,s+z,qx=qx,qw=qw),hx,hy,hz,mat,motion,phase,amp,rate,friction))
        }
        fun deck(a:Float,z:Float,w:Float=3.4f,y:Float=0f,mat:Int=0,friction:Float=.9f){box(0f,y-.2f,(a+z)/2,w,.2f,(z-a)/2,mat,friction=friction)}
        fun ramp(a:Float,z:Float,y0:Float,y1:Float){
            val angle=atan2((y1-y0).toDouble(),(z-a).toDouble());val half=hypot((z-a).toDouble(),(y1-y0).toDouble()).toFloat()/2
            box(0f,(y0+y1)/2-.2f*cos(angle).toFloat(),(a+z)/2+.2f*sin(angle).toFloat(),3.4f,.2f,half,qx=-sin(angle/2).toFloat(),qw=cos(angle/2).toFloat())
        }
        when(type){
            24->{deck(0f,48f);box(0f,.40f,24f,2.8f,.4f,.45f,10,6,.48f,1.1f)}
            25->{deck(0f,48f);box(0f,.8f,24f,1.15f,.8f,.75f,11,5,.26f,1.2f)}
            26->{deck(0f,48f);box(0f,.48f,24f,2.8f,.48f,.42f,12,6,.4f,1.4f)}
            27->{deck(0f,48f);box(0f,.9f,24f,1.25f,.9f,.7f,13,1,.38f,1.2f)}
            28->{deck(0f,22f);deck(27f,48f)}
            29->{deck(0f,48f);box(0f,1.05f,24f,3.25f,1.05f,.38f,7)}
            30->{deck(0f,48f);for(z in listOf(22f,25f,28f))box(0f,.55f,z,3.25f,.55f,.30f,7)}
            31->{deck(0f,48f);box(0f,.64f,24f,2.9f,.20f,.35f,14,7,1f,1.4f)}
            32->{deck(0f,48f);box(0f,.75f,24f,1.4f,.75f,.7f,15,5,.3f,1.25f)}
            33->{deck(0f,8f);deck(8f,22f,mat=8,friction=.32f);deck(28f,48f)}
            34->{deck(0f,48f);box(0f,.55f,24f,3.15f,.55f,.5f,16,5,.25f,1.1f)}
            35->{deck(0f,48f);box(0f,.50f,24f,3.1f,.25f,.20f,17,6,.25f,1.8f)}
            36->{deck(0f,22f);deck(27f,34f,2.05f);deck(34f,48f)}
            37->{deck(0f,48f);box(0f,.60f,24f,3.0f,.6f,.45f,18,6,.22f,1.3f)}
            38->{deck(0f,48f);box(-2.0f,1.1f,22f,.9f,1.1f,.5f,15);box(2.0f,1.1f,26f,.9f,1.1f,.5f,15);box(0f,.4f,24f,1.0f,.4f,.3f,7)}
            39->{deck(0f,17f);ramp(17f,22f,0f,1.1f);deck(27f,48f)}
            else->error("Unknown fantasy sector")
        }
        return b
    }
    fun command(track:TerraTrack,d:TerraDesign,s:FloatArray,t:Double,score:Long):TerraCommand{
        val m=track.module(s[2]);val local=s[2]-m.start;val vz=s[9];val vx=s[7]
        if(m.type in 64..67)return TerraUltimate.command(track,d,s,score)
        if(m.type>=40)return TerraExpansion.command(track,d,s,t,score)
        val target=speed(score,d.chaos,d.expanded,d.finalCourse)
        val gap=m.type in listOf(28,33,36,39)
        val dodge=m.type in listOf(25,27,32)
        val high=m.type in listOf(29,30,33,39)
        val v=if(high)9.2f else if(gap)7.5f else 7.8f
        // High jumps need sufficient landing runway; approach speed is
        // constrained separately from the ever-increasing cruise target.
        val cap=if(high)13.5f else if(gap)15f else if(dodge)17f else 16f
        val desired=if(local in 5f..36f)min(target,cap) else target
        val lane=if(dodge&&local in 7f..30f)2.25f else 0f
        val mark=when(m.type){28,33,36,39->22f;30->22f;else->24f}
        val lead=if(gap)2.0f else max(2.8f,max(vz,5f)*(if(high).65f else .47f))
        val delta=mark-local
        val jump=!dodge&&delta in (lead-.75f)..(lead+.75f)&&vz>4f
        val ax=((lane-s[0])*14f-vx*6f).coerceIn(-18f,18f)
        val az=((desired-vz)*5f).coerceIn(-16f,19f)
        return TerraCommand(ax,az,jump,v)
    }
}
