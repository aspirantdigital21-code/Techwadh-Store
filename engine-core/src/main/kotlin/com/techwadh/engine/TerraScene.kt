package com.techwadh.engine

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.*
import kotlin.random.Random

/** No fallback/spline movement: Jolt owns the ball pose and contacts. */
internal object TerraNative {
    init { System.loadLibrary("terraroll") }
    external fun create(boxes:FloatArray,radius:Float,mass:Float):Long
    external fun jump(handle:Long,velocity:Float):Boolean
    external fun rebase(handle:Long,boxes:FloatArray,shift:Float,out:FloatArray):Boolean
    external fun createAdvanced(boxes:FloatArray,triangles:FloatArray,radius:Float,mass:Float):Long
    external fun rebaseAdvanced(handle:Long,boxes:FloatArray,triangles:FloatArray,shift:Float,out:FloatArray):Boolean
    external fun guidedStep(handle:Long,dt:Float,ax:Float,ay:Float,az:Float,motion:FloatArray,out:FloatArray)
    external fun bridgePoses(handle:Long,out:FloatArray)
    external fun probe(handle:Long,x:Float,y:Float,z:Float,dx:Float,dy:Float,dz:Float,radius:Float):Float
    external fun destroy(handle:Long)
    external fun reset(handle:Long,x:Float,y:Float,z:Float,out:FloatArray)
    external fun step(handle:Long,dt:Float,ax:Float,az:Float,motion:FloatArray,out:FloatArray)
}
data class TerraDesign(val world:Int=0,val mode:Int=1,val camera:Int=0,val skin:Int=0,val size:Int=1,
    val mass:Int=1,val personality:Int=0,val quality:Int=1,val sound:Int=0,val route:Int=0,val course:Int=0,val difficulty:Int=0,val controls:Int=0,val chaos:Int=0,val studio:Int=0,val ultimate:Boolean=false){
    companion object {
        val titles=listOf("World","Controller","Camera","Ball skin","Radius","Mass","Pilot personality","Quality","Sound","Course seed","Course type","Difficulty","Controls","Auto experience","Studio presentation")
        val choices=listOf(listOf("Tulip Valley","Blossom Forest","Tropical Islands","Alpine Peaks","Desert Canyon","Cyber City","Floating Kingdom","Cosmic Expedition"),
            listOf("Adventure manual","Auto Pilot","Assisted play","Cinematic cruise","Procedural rounds"),
            listOf("Chase","Aerial","Side cinematic","Front reverse","Director"),
            listOf("Carbon lime","Chrome","Amber","Azure","Pearl","Custom"),
            listOf("Small","Standard","Large"),listOf("Light","Standard","Heavy"),
            listOf("Smooth","Cautious","Aggressive","Speed"),
            listOf("Performance","Balanced","High"),listOf("Original effects","Quiet","Off"),
            listOf("Classic","Amber","Jade","Azure","Violet","Gold"),listOf("Classic adventure","Stunt challenge","True endless"),listOf("Normal","Easy","Expert"),listOf("Drag joystick","Tilt steering"),listOf("Legacy studio","Auto Adventure","Hyper Rush","Mega Stunt","Impossible Track","Infinite Chaos","Cinematic Auto"),listOf("Original fantasy","Director HUD","Minimal HUD","Clean footage"))
        val radii=floatArrayOf(.46f,.55f,.64f);val masses=floatArrayOf(1f,2f,4f)
        val lengths=intArrayOf(6,8,10,12,14)
        private val limit=choices.fold(1L){a,b->a*b.size}
        fun valid(v:Int)=(v and Int.MAX_VALUE).toLong()<limit
        fun decode(v:Int):TerraDesign{require(valid(v));var k=v and Int.MAX_VALUE;val a=IntArray(choices.size){i->val q=k%choices[i].size;k/=choices[i].size;q};return TerraDesign(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9],a[10],a[11],a[12],a[13],a[14],v<0)}
    }
    fun values()=intArrayOf(world,mode,camera,skin,size,mass,personality,quality,sound,route,course,difficulty,controls,chaos,studio)
    init{require(values().withIndex().all{(i,v)->v in choices[i].indices})}
    fun encode():Int{var n=0L;var s=1L;for((i,v) in values().withIndex()){n+=v*s;s*=choices[i].size};return n.toInt() or (if(ultimate)Int.MIN_VALUE else 0)}
    fun option(i:Int,v:Int):TerraDesign{require(i in choices.indices&&v in choices[i].indices);val a=values();a[i]=v;var n=0L;var s=1L;for((j,q) in a.withIndex()){n+=q*s;s*=choices[j].size};return decode(n.toInt() or (if(ultimate)Int.MIN_VALUE else 0))}
    val radius get()=radii[size]
    val fantasy get()=chaos>0&&course==2
    val expanded get()=fantasy&&studio>0
    val finalCourse get()=expanded&&ultimate
}
data class TerraPose(val x:Float,val y:Float,val z:Float,val qx:Float=0f,val qy:Float=0f,val qz:Float=0f,val qw:Float=1f)
data class TerraBox(val base:TerraPose,val hx:Float,val hy:Float,val hz:Float,val material:Int,
    val motion:Int=0,val phase:Float=0f,val amplitude:Float=0f,val rate:Float=.9f,val friction:Float=.85f){
    val moving get()=motion!=0
    fun pose(t:Double):TerraPose{
        val a=t*rate+phase
        return when(motion){
            1->base.copy(x=base.x+amplitude*sin(a).toFloat())
            2->{val angle=amplitude*sin(a);base.copy(qy=sin(angle*.5).toFloat(),qw=cos(angle*.5).toFloat())}
            3,4->{val angle=amplitude*sin(a);val length=if(motion==3)2.25 else 1.125
                val p=base.copy(x=base.x+length.toFloat()*sin(angle).toFloat(),y=base.y-length.toFloat()*cos(angle).toFloat(),qz=sin(angle*.5).toFloat(),qw=cos(angle*.5).toFloat());p}
            5->base.copy(y=base.y+amplitude*sin(a).toFloat())
            6->base.copy(x=base.x+amplitude*sin(a).toFloat(),y=base.y+.12f*sin(a*2).toFloat())
            7->base.copy(qy=sin(a*.5).toFloat(),qw=cos(a*.5).toFloat())
            8->base.copy(y=base.y-amplitude*(.5+.5*sin(a)).toFloat())
            else->base
        }
    }
}
data class TerraModule(val type:Int,val start:Float,val phase:Float)
class TerraTrack private constructor(val modules:List<TerraModule>,val boxes:List<TerraBox>,val streamStart:Int,val length:Float,val ribbons:List<TerraRibbon>,val stable:Boolean,val continuous:Boolean){
    companion object{
        const val LENGTH=24f
        fun sectorLength(d:TerraDesign)=if(d.fantasy)48f else LENGTH
        val names=listOf("Slalom","Pendulum","Downhill / uphill","Twin rails","Moving bridge","Launch gap","Rotating bridge","Sliding gate","Narrow path","Lift transfer","Banked deck","Finish approach","Jump hurdle","Twin hurdles","Wide leap","Moving hurdle","Ice deck","Rough climb","Speed strip","S-bend deck","High bridge","Stepping gap","Swing gate","Banked slalom","Dragon fire sweep","Titan stomp","Serpent strike","Spider gate","Twin lava jumps","Mega high hurdle","Triple staggered wall","Rotating blade","Falling pillars","Ice canyon leap","Rising platform gate","Cyber laser sweep","Twin narrow islands","Dragon tail","Ancient arch maze","Volcanic mega ramp")+TerraExpansion.names+TerraUltimate.names
        fun create(d:TerraDesign,parameter:Int,round:Int,streamStart:Int=0,stable:Boolean=false,continuous:Boolean=false):TerraTrack{
            require(parameter in TerraDesign.lengths.indices)
            val count=TerraDesign.lengths[parameter];val length=sectorLength(d)
            val rng=Random(d.route*887+round*127)
            val types=if(d.course==1){if(d.route==0)(12..23).toList()+listOf(5,0) else (12..23).shuffled(rng)+listOf(5,0)} else if(d.route==0&&round==0)listOf(0,1,2,3,4,5,6,7,8,9,10,11,0,5) else (0..11).shuffled(rng)+listOf(0,5)
            val m=ArrayList<TerraModule>();val b=ArrayList<TerraBox>();val ribbons=ArrayList<TerraRibbon>()
            fun box(x:Float,y:Float,z:Float,hx:Float,hy:Float,hz:Float,mat:Int=0,motion:Int=0,phase:Float=0f,amp:Float=0f,rate:Float=.9f,friction:Float=.85f,qx:Float=0f,qy:Float=0f,qz:Float=0f,qw:Float=1f){
                b.add(TerraBox(TerraPose(x,y,z,qx,qy,qz,qw),hx,hy,hz,mat,motion,phase,amp,rate,friction))
            }
            fun flat(start:Float,end:Float,width:Float=2.45f,y:Float=0f,mat:Int=0){box(0f,y-.20f,(start+end)*.5f,width,.20f,(end-start)*.5f,mat)}
            fun ramp(start:Float,end:Float,y0:Float,y1:Float,width:Float=2.45f){
                val angle=atan2((y1-y0).toDouble(),(end-start).toDouble());val half=hypot((end-start).toDouble(),(y1-y0).toDouble()).toFloat()*.5f
                box(0f,(y0+y1)*.5f-.2f*cos(angle).toFloat(),(start+end)*.5f+.2f*sin(angle).toFloat(),width,.2f,half,0,qx=-sin(angle*.5).toFloat(),qw=cos(angle*.5).toFloat())
            }
            for(i in 0 until count){
                val s=i*length;val global=streamStart+i
                val localRng=Random(d.route*887+global*16777619)
                val type=if(continuous)TerraContinuous.type(global,d.route) else if(d.fantasy)TerraChaos.type(global,d.chaos,d.route,d.expanded,d.finalCourse) else if(d.course==2){if(global==0)11 else if(global<3)listOf(12,18)[global-1] else if(global<6)listOf(0,16,5)[global-3] else localRng.nextInt(if(d.difficulty==2)24 else 22)}else types[i]
                val phase=if(d.course==2)localRng.nextFloat()*6.28f else if(d.route==0&&round==0)0f else rng.nextFloat()*6.28f
                m.add(TerraModule(type,s,phase))
                if(continuous){b.addAll(TerraContinuous.geometry(type,s,global,phase));continue}
                if(type in listOf(64,65,67)){ribbons.add(TerraUltimate.ribbon(type,s));continue}
                if(d.fantasy){val geometry=TerraChaos.geometry(type,s,phase);b.addAll(if(stable)TerraStability.geometry(geometry,global)else geometry);continue}
                when(type){
                    0->{flat(s,s+24);for(j in 0..1){val side=if(j==0)-1 else 1;box(side*.92f,.56f,s+9+j*8, .90f,.56f,.34f,1)}}
                    1->{flat(s,s+24);for(j in 0..1){val z=s+10+j*8;val p=phase+j*1.9f;box(0f,2.93f,z,.52f,.42f,.44f,2,3,p,1.05f,.83f);box(0f,2.93f,z,.085f,1.125f,.085f,3,4,p,1.05f,.83f)}}
                    2->{flat(s,s+6);ramp(s+6,s+12,0f,-1.35f);ramp(s+12,s+19,-1.35f,0f);flat(s+19,s+24)}
                    3->{flat(s,s+7);flat(s+18,s+24);val spacing=d.radius*.69f;for(side in listOf(-1,1)){box(side*spacing,-.16f,s+12.5f,.105f,.16f,5.5f,4,friction=.96f)}}
                    4->{flat(s,s+8);flat(s+16,s+24);box(0f,-.20f,s+12,1.55f,.20f,4.05f,5,1,phase,.52f,.78f)}
                    5->{flat(s,s+7);ramp(s+7,s+11,0f,1.25f);flat(s+13,s+24)}
                    6->{flat(s,s+8);flat(s+16,s+24);box(0f,-.20f,s+12,1.68f,.20f,4.25f,5,2,phase,.14f,.85f)}
                    7->{flat(s,s+24);box(0f,.6f,s+12,.64f,.6f,.38f,2,1,phase,1.30f,.83f)}
                    8->{flat(s,s+7);flat(s+7,s+18,1.12f);flat(s+18,s+24)}
                    9->{flat(s,s+8);flat(s+16,s+24);box(0f,-.2f,s+12,1.8f,.2f,4.05f,5,5,phase,.10f,.9f)}
                    10->{flat(s,s+7);box(0f,-.17f,s+12.5f,2.45f,.20f,5.5f,0,qz=sin(.065f),qw=cos(.065f));flat(s+18,s+24)}
                    12->{flat(s,s+24);box(0f,.23f,s+12,2.42f,.23f,.25f,7)}
                    13->{flat(s,s+24);for(z in listOf(9f,17f))box(0f,.20f,s+z,2.42f,.20f,.22f,7)}
                    14->{flat(s,s+10);flat(s+12.5f,s+24)}
                    15->{flat(s,s+24);box(0f,.24f,s+12,1.85f,.24f,.28f,7,1,phase,.52f,.85f)}
                    16->{flat(s,s+6);box(0f,-.2f,s+12,2.45f,.2f,6f,8,friction=.16f);flat(s+18,s+24)}
                    17->{flat(s,s+5);ramp(s+5,s+10,0f,.72f);ramp(s+10,s+15,.72f,0f);flat(s+15,s+24)}
                    18->{flat(s,s+6);flat(s+6,s+15,mat=9);flat(s+15,s+24)}
                    19->{flat(s,s+6);for(j in 0..5){val z=7f+j*2f;val a=2*PI*j/5;val x=.85f*sin(a).toFloat();val yaw=atan(.85*2*PI/10*cos(a));box(x,-.2f,s+z,1.65f,.2f,1.24f,0,qy=sin(yaw*.5).toFloat(),qw=cos(yaw*.5).toFloat())};flat(s+18,s+24)}
                    20->{flat(s,s+5);ramp(s+5,s+9,0f,1f,1.6f);flat(s+9,s+15,1.6f,1f);ramp(s+15,s+19,1f,0f,1.6f);flat(s+19,s+24)}
                    21->{flat(s,s+8);flat(s+9.5f,s+15);flat(s+16.5f,s+24)}
                    22->{flat(s,s+24);box(0f,.50f,s+12,.55f,.50f,.35f,2,1,phase,1.35f,.88f)}
                    23->{flat(s,s+6);box(0f,-.17f,s+12,2.45f,.2f,6f,0,qz=.05f,qw=sqrt(1f-.05f*.05f));box(-.90f,.48f,s+10,.85f,.48f,.30f,1);box(.90f,.48f,s+15,.85f,.48f,.30f,1);flat(s+18,s+24)}
                    else->flat(s,s+24)
                }
            }
            if(d.course!=2)flat(count*LENGTH,count*LENGTH+6,2.7f,mat=6)
            return TerraTrack(m,b,streamStart,length,ribbons,stable,continuous)
        }
    }
    val finish=modules.size*length+3f
    val moving=boxes.filter{it.moving}
    val hazards=boxes.filter{it.material==7||it.material in 10..18}
    val sectorHazards=modules.map{m->hazards.filter{it.base.z in (m.start+10f)..(m.start+36f)}}
    val breakable=boxes.filter{it.material==20}
    fun triangles():FloatArray{val out=FloatArray(ribbons.sumOf{it.triangles.size});var i=0;for(r in ribbons){r.triangles.copyInto(out,i);i+=r.triangles.size};return out}
    // Pickups are logical sensors, never solid colliders. Stable local IDs are
    // shifted with the streamed window so a retry cannot award them twice.
    val pickups=modules.flatMapIndexed{i,m->(if(length>24f)listOf(5f,40f,44f) else listOf(4.5f,20.5f,22f)).mapIndexed{j,z->TerraPickup(i*3+j,0f,.68f,m.start+z)}}

    fun module(z:Float)=modules[(z/length).toInt().coerceIn(modules.indices)]
    fun nativeBoxes(time:Double=0.0):FloatArray{
        val a=FloatArray(boxes.size*12)
        for((i,b) in boxes.withIndex()){val p=b.pose(time);val k=i*12
            a[k]=p.x;a[k+1]=p.y;a[k+2]=p.z;a[k+3]=b.hx;a[k+4]=b.hy;a[k+5]=b.hz
            a[k+6]=p.qx;a[k+7]=p.qy;a[k+8]=p.qz;a[k+9]=p.qw;a[k+10]=if(b.material==20)2f else if(b.moving)1f else 0f;a[k+11]=b.friction}
        return a
    }
    fun motion(t:Double,out:FloatArray){
        require(out.size==moving.size*7)
        for((i,b) in moving.withIndex()){val p=b.pose(t);val k=i*7;out[k]=p.x;out[k+1]=p.y;out[k+2]=p.z;out[k+3]=p.qx;out[k+4]=p.qy;out[k+5]=p.qz;out[k+6]=p.qw}
    }
}
data class TerraPickup(val id:Int,val x:Float,val y:Float,val z:Float)
class TerraScore {
    var score=0L;private set
    var distance=0L;private set
    var coins=0;private set
    var combo=1;private set
    var mask=0L;private set
    var energy=100f;private set
    private var lastStunt=-100L
    private fun add(n:Long){score=(score+n.coerceAtLeast(0)).coerceAtMost(Long.MAX_VALUE/4)}
    fun progress(meters:Long){if(meters>distance){add((meters-distance)*2);distance=meters}}
    fun collect(id:Int):Boolean{
        require(id in 0..62);val bit=1L shl id
        if(mask and bit!=0L)return false
        mask=mask or bit;coins=(coins+1).coerceAtMost(100000000);add(25L*combo);combo=min(10,combo+1);energy=min(100f,energy+12f);return true
    }
    fun stunt(meters:Long):Boolean{if(meters-lastStunt<5)return false;lastStunt=meters;add(40L*combo);return true}
    fun checkpoint(){add(100L*combo)}
    fun challenge(){add(150L*combo)}
    fun nearMiss(){add(75L*combo)}
    fun finish(){add(500L*combo)}
    fun fall(){combo=1}
    fun shift(modules:Int){require(modules in 0..20);mask=mask ushr (modules*3)}
    fun nextRound(){mask=0;combo=1;lastStunt=-100L}
    fun boost(dt:Double):Boolean{if(energy<1f)return false;energy=(energy-25f*dt.toFloat()).coerceAtLeast(0f);return true}
}
data class TerraCommand(val ax:Float,val az:Float,val jump:Boolean=false,val jumpVelocity:Float=5.6f,val ay:Float=0f,val guided:Boolean=false)
object TerraPilot{
    /** Look-ahead lane/velocity planner. Only requests acceleration; no pose edits. */
    fun command(track:TerraTrack,d:TerraDesign,s:FloatArray,t:Double,score:Long=0):TerraCommand{
        if(d.fantasy)return if(track.stable&&d.expanded)TerraStability.command(track,d,s,t,score)else TerraChaos.command(track,d,s,t,score)
        val x=s[0];val z=s[2];val vx=s[7];val vz=s[9];val m=track.module(z);val local=z-m.start
        val speed=floatArrayOf(5.6f,4.6f,6.5f,7.4f)[d.personality]*(if(d.mode==3).82f else 1f)
        var target=0f;var desired=speed;var jump=false
        when(m.type){
            0->{if(local in 2f..10.5f)target=1.33f else if(local in 11f..18.5f)target=-1.33f;if(abs(x-target)>.52f)desired=min(desired,3.3f)}
            1->{val j=if(local<12)0 else 1;val obstacle=10f+j*8;val dist=obstacle-local
                if(dist in -1.1f..6.7f){
                    val future=t+max(0f,dist)/max(2.2f,vz)
                    val phase=m.phase+j*1.9f
                    fun clearance(lane:Float):Double{
                        return listOf(-.22,0.0,.22).minOf{shift->
                            val a=1.05*sin((future+shift)*.83+phase)
                            val hx=2.25*sin(a);val hy=2.93-2.25*cos(a)
                            if(hy-.46>2*d.radius+.12)3.0 else abs(lane-hx)-d.radius-.52
                        }
                    }
                    val lanes=listOf(-1.45f,0f,1.45f)
                    val safe=lanes.filter{clearance(it)>.16}
                    target=if(safe.isNotEmpty())safe.minByOrNull{abs(it-x)+abs(it)*.16f}!! else lanes.maxByOrNull{clearance(it)}!!
                    if(abs(x-target)>.65f&&dist>1.2f)desired=min(desired,2.7f)
                    if(safe.isEmpty()&&dist in 1.7f..4.3f)desired=min(desired,.65f)
                }}
            3->{target=0f;desired=min(speed,3.4f)}
            4->{target=if(local in 5f..18f)(.52*sin((t+.22)*.78+m.phase)).toFloat() else 0f;desired=min(speed,3.7f)}
            5->{target=0f;desired=if(local in 4f..14f)6.8f else speed}
            6->{target=if(local in 5f..19f)(sin(.14*sin(t*.85+m.phase))*(local-12)).toFloat() else 0f;desired=min(speed,3.5f)}
            7->{if(local in 4f..14f){val dist=12f-local;val hx=1.3*sin((t+max(0f,dist)/max(2.2f,vz))*.83+m.phase);target=if(hx>=0)-1.4f else 1.4f;if(abs(x-target)>.55f&&dist>1f)desired=2.8f}}
            8,9,10->{desired=min(speed,3.5f)}
            12,13,14,15,21->{
                val marks=when(m.type){13->listOf(9f,17f);14->listOf(10f);21->listOf(8f,15f);else->listOf(12f)}
                desired=if(m.type==14)6.7f else 5.6f
                val gap=m.type==14||m.type==21
                jump=marks.any{val delta=it-local;delta in (if(gap).85f else 2.0f)..(if(gap)1.75f else 3.1f)}&&vz>3.4f
            }
            16->{desired=min(speed,4.3f)}
            17,20->{desired=min(speed,4.2f)}
            18->{desired=if(local in 6f..15f)9f else speed}
            19->{target=if(local in 6f..18f).85f*sin(2*PI*((local-7f)/10f).coerceIn(0f,1f)).toFloat() else 0f;desired=3.5f}
            22->{if(local in 4f..14f){val hx=1.35*sin((t+max(0f,12f-local)/max(2.2f,vz))*.88+m.phase);target=if(hx>=0)-1.4f else 1.4f;desired=min(speed,3.6f)}}
            23->{target=if(local in 4f..11f)1.35f else if(local in 11f..17f)-1.35f else 0f;desired=3.2f}
        }
        val steer=((target-x)*12f-vx*5.6f).coerceIn(-14f,14f)
        if(d.course==2&&m.type in listOf(11,18))desired+=min(3f,(track.streamStart+z/TerraTrack.LENGTH)*.035f)
        if(d.course!=0&&d.difficulty==1&&m.type !in listOf(12,13,14,15,21))desired*=.88f
        val drive=((desired-vz)*5.0f).coerceIn(-14f,13f)
        return TerraCommand(steer,drive,jump)
    }
}
data class TerraFrame(val variant:Int,val parameter:Int,val round:Int,val seconds:Double,
    val ball:FloatArray,val camera:FloatArray,val checkpoint:Int,val attempts:Int,val events:Long,val cue:Int,
    val status:Int,val automatic:Boolean,val ghost:FloatArray,val streamStart:Int=0,val score:Long=0,val distance:Long=0,val coins:Int=0,val combo:Int=1,val collected:Long=0,val energy:Float=100f,val bestScore:Long=0,val jumps:Int=0,val lives:Int=3,val rankedManual:Boolean=false,val boosting:Boolean=false,val directorBlend:Float=0f,val hudOverride:Int=-1,val bridge:FloatArray=FloatArray(0),val stable:Boolean=false,val continuous:Boolean=false){
    val design get()=TerraDesign.decode(variant)
    val hud get()=if(hudOverride in 1..3)hudOverride else design.studio
    val label get()=(if(design.course!=0)"Score "+score+" · " else "")+when(status){1->"Fell · Retry checkpoint";2->"Course complete · "+attempts+" attempts";3->"Game over · New run";else->(if(automatic)"Auto" else "Manual")+" · "+(if(design.course==2)"Sector "+(streamStart.toLong()+checkpoint+1) else (checkpoint+1).toString()+"/"+TerraDesign.lengths[parameter])+" · "+((hypot(ball[7],ball[9])*3.6f).toInt())+" km/h"}
    fun write(o:DataOutputStream){o.writeInt(variant);o.writeInt(parameter);o.writeInt(round);o.writeDouble(seconds);for(v in ball)o.writeFloat(v);for(v in camera)o.writeFloat(v);o.writeInt(checkpoint);o.writeInt(attempts);o.writeLong(events);o.writeInt(cue);o.writeInt(status);o.writeBoolean(automatic);o.writeInt(ghost.size);for(v in ghost)o.writeFloat(v);o.writeInt(streamStart);o.writeLong(score);o.writeLong(distance);o.writeInt(coins);o.writeInt(combo);o.writeLong(collected);o.writeFloat(energy);o.writeLong(bestScore);o.writeInt(jumps);o.writeInt(lives);o.writeBoolean(rankedManual);o.writeBoolean(boosting);o.writeFloat(directorBlend)}
    fun writeUltimate(o:DataOutputStream){write(o);o.writeInt(bridge.size);for(v in bridge)o.writeFloat(v)}
    companion object{
        fun readContinuous(i:DataInputStream):TerraFrame=readStable(i).copy(continuous=true)
        fun readStable(i:DataInputStream):TerraFrame=readUltimate(i).copy(stable=true)
        fun readUltimate(i:DataInputStream):TerraFrame{val f=read(i);val n=i.readInt();require(n in 0..2048&&n%7==0);return f.copy(bridge=FloatArray(n){i.readFloat().also{require(it.isFinite())}})}
        fun read(i:DataInputStream,extended:Boolean=true):TerraFrame{val v=i.readInt();val p=i.readInt();val round=i.readInt();val t=i.readDouble();require(TerraDesign.valid(v)&&p in TerraDesign.lengths.indices&&round>=0&&t.isFinite()&&t>=0)
            val b=FloatArray(12){i.readFloat().also{require(it.isFinite())}};val c=FloatArray(3){i.readFloat().also{require(it.isFinite())}}
            val cp=i.readInt();val a=i.readInt();val e=i.readLong();val q=i.readInt();val st=i.readInt();val auto=i.readBoolean();val n=i.readInt()
            require(cp in 0 until TerraDesign.lengths[p]&&a>=1&&e>=0&&q in 0..3&&st in 0..3&&n in listOf(0,3))
            val ghost=FloatArray(n){i.readFloat().also{require(it.isFinite())}}
            if(!extended)return TerraFrame(v,p,round,t,b,c,cp,a,e,q,st,auto,ghost)
            val stream=i.readInt();val score=i.readLong();val distance=i.readLong();val coins=i.readInt();val combo=i.readInt();val mask=i.readLong();val energy=i.readFloat();val best=i.readLong();val jumps=i.readInt()
            require(stream>=0&&score>=0&&distance>=0&&coins>=0&&combo in 1..10&&mask>=0&&energy.isFinite()&&energy in 0f..100f&&best>=0&&jumps>=0)
            val lives=i.readInt();val ranked=i.readBoolean();val boosting=i.readBoolean();val blend=i.readFloat();require(lives in 0..5&&blend.isFinite()&&blend in 0f..1f)
            return TerraFrame(v,p,round,t,b,c,cp,a,e,q,st,auto,ghost,stream,score,distance,coins,combo,mask,energy,best,jumps,lives,ranked,boosting,blend)
        }
    }
}
data class TerraGhost(val seconds:Double,val points:List<FloatArray>){
    init{require(seconds.isFinite()&&seconds>0&&points.size in 1..6000&&points.all{it.size==3&&it.all{v->v.isFinite()}})}
    fun write(o:DataOutputStream){o.writeInt(0x54475231);o.writeDouble(seconds);o.writeInt(points.size);for(p in points)for(v in p)o.writeFloat(v)}
    companion object{fun read(i:DataInputStream):TerraGhost{
        require(i.readInt()==0x54475231);val t=i.readDouble();val n=i.readInt();require(n in 1..6000)
        return TerraGhost(t,List(n){FloatArray(3){i.readFloat()}})
    }}
}
class TerraScene:Scene<TerraFrame>{
    override val descriptor=SceneDescriptor("terra-roll","TerraRoll",1)
    var variant=TerraDesign().encode()
        set(v){require(TerraDesign.valid(v));if(v==field)return;val old=d;field=v;d=TerraDesign.decode(v)
            if(old.size!=d.size||old.mass!=d.mass||old.route!=d.route||old.course!=d.course||old.difficulty!=d.difficulty||old.chaos!=d.chaos||old.expanded!=d.expanded||old.finalCourse!=d.finalCourse)reset(0)
            else if(old.mode!=d.mode){manual=false;inputX=0f;inputZ=0f;brake=false;boostHeld=false;rankedManual=false;ghostEligible=false;best=emptyList();bestTime=Double.POSITIVE_INFINITY}}
    var parameter=2
        set(v){require(v in TerraDesign.lengths.indices);if(v!=field){field=v;reset(0)}}
    private var d=TerraDesign();private var track=TerraTrack.create(d,parameter,0)
    private var repairTime=0.0;private var repairUsed=false;private var sectorClock=0.0;private var watchedSector=-1L
    private var handle=0L;private val state=FloatArray(12);private val camera=FloatArray(3)
    private var bridge=FloatArray(0)
    private var motion=FloatArray(0);private var time=0.0;private var accumulator=0.0
    private var checkpoint=0;private var attempts=1;private var events=0L;private var cue=0;private var status=0;private var round=0
    private var hold=0.0;private var stuck=0.0;private var bestZ=0f;private var lastContacts=0f
    private var manual=false;private var inputX=0f;private var inputZ=0f;private var brake=false
    private var runTime=0.0;private var ghostTimer=0.0
    private var streamStart=0;private var ledger=TerraScore();private var jumps=0;private var jumpQueued=0.0;private var cooldown=0.0
    private var boostHeld=false;private var airTime=0.0;private var jumped=false;private var grounded=false;private var autoJumpKey=-1L
    private var roundOffset=0L
    private var lastChaosClear=-1L
    private var lastNearMiss=-1L
    private var lives=3;private var rankedManual=false;private var ghostEligible=true;private var boosting=false;private var directorBlend=0f
    private fun initialLives()=when(d.difficulty){1->5;2->1;else->3}
    private fun failRun(){ledger.fall();hold=0.0;boosting=false;if(d.course==2&&!d.fantasy&&d.mode in listOf(0,2)){lives=(lives-1).coerceAtLeast(0);status=if(lives==0)3 else 1}else status=1;emit(2)}
    fun jump(){if(!d.fantasy)jumpQueued=.18}
    fun boost(active:Boolean){boostHeld=active&&!d.fantasy}
    private fun globalMeters()=roundOffset+streamStart.toLong()*track.length.toLong()+state[2].coerceAtLeast(0f).toLong()
    private fun stream(){
        val shiftModules=track.modules.size-3
        val nextStart=streamStart+shiftModules
        val next=TerraTrack.create(d,parameter,round,nextStart,track.stable)
        val shift=shiftModules*track.length
        check(if(d.finalCourse)TerraNative.rebaseAdvanced(handle,next.nativeBoxes(time),next.triangles(),shift,state) else TerraNative.rebase(handle,next.nativeBoxes(time),shift,state)){"Native course stream failed"}
        camera[2]-=shift;bestZ-=shift;checkpoint-=shiftModules
        streamStart=nextStart;track=next;motion=FloatArray(track.moving.size*7);ledger.shift(shiftModules);bridge=FloatArray(track.breakable.size*7);if(bridge.isNotEmpty())TerraNative.bridgePoses(handle,bridge)
    }
    private val run=ArrayList<FloatArray>();private var best=emptyList<FloatArray>();private var bestTime=Double.POSITIVE_INFINITY
    fun ghostRecord():TerraGhost?=if(!ghostEligible||best.isEmpty()||!bestTime.isFinite())null else TerraGhost(bestTime,best)
    fun loadGhost(g:TerraGhost){if(g.seconds<bestTime){bestTime=g.seconds;best=g.points.map{it.copyOf()}}}
    private fun emit(c:Int){events++;cue=c}
    private fun open(){
        close();track=TerraTrack.create(d,parameter,round,streamStart,d.fantasy);motion=FloatArray(track.moving.size*7)
        handle=if(d.finalCourse)TerraNative.createAdvanced(track.nativeBoxes(),track.triangles(),d.radius,TerraDesign.masses[d.mass]) else TerraNative.create(track.nativeBoxes(),d.radius,TerraDesign.masses[d.mass]);check(handle!=0L){"Native TerraRoll creation failed"}
        bridge=FloatArray(track.breakable.size*7);spawn(0)
    }
    private fun spawn(cp:Int){
        TerraNative.reset(handle,0f,d.radius+.035f,cp*track.length+2.5f,state)
        if(bridge.isNotEmpty())TerraNative.bridgePoses(handle,bridge)
        camera[0]=state[0];camera[1]=state[1];camera[2]=state[2]
        bestZ=state[2];stuck=0.0;hold=0.0;status=0;lastContacts=state[11];jumpQueued=0.0;cooldown=0.0;boostHeld=false;boosting=false;directorBlend=0f;airTime=0.0;jumped=false;grounded=false;autoJumpKey=-1L;repairTime=0.0;repairUsed=false;sectorClock=0.0;watchedSector=-1L
    }
    override fun reset(seed:Long){d=TerraDesign.decode(variant);streamStart=0;roundOffset=0;ledger=TerraScore();jumps=0;lastChaosClear=-1L;lastNearMiss=-1L;lives=initialLives();rankedManual=d.mode==0&&!d.fantasy;ghostEligible=true;round=0;time=0.0;accumulator=0.0;checkpoint=0;attempts=1;events=0;cue=0;manual=false;inputX=0f;inputZ=0f;brake=false;run.clear();best=emptyList();bestTime=Double.POSITIVE_INFINITY;runTime=0.0;ghostTimer=0.0;open()}
    fun input(x:Float,z:Float,active:Boolean,braking:Boolean=false){if(d.fantasy)return;inputX=x.coerceIn(-1f,1f);inputZ=z.coerceIn(-1f,1f);manual=active;brake=braking}
    fun retry(){if(handle==0L)return;if(status==3){reset(0);return};if(d.course==2&&status==0&&d.mode in listOf(0,2)){failRun();if(status==3)return};val completed=status==2;if(completed){checkpoint=0;roundOffset=0;ledger=TerraScore();jumps=0;lives=initialLives();rankedManual=d.mode==0;ghostEligible=true;runTime=0.0;ghostTimer=0.0;run.clear()};attempts++;ledger.fall();spawn(checkpoint);emit(2)}
    private fun automatic()=d.fantasy||d.mode!=0&&!manual
    // Original fantasy has a previously verified controller and recovery cadence.
    // Keep the collision/render revision independent of the expanded pilot.
    private fun revisedPilot()=track.stable&&d.expanded
    private fun physicsTick(dt:Double){
        if(status!=0){
            hold+=dt
            if(status==1&&automatic()&&hold>=(if(revisedPilot()).15 else .75))retry()
            if(status==2&&d.mode==4&&hold>=1.2){roundOffset+=track.finish.toLong();ledger.nextRound();round=(round+1)%10000;time=0.0;checkpoint=0;attempts=1;run.clear();best=emptyList();bestTime=Double.POSITIVE_INFINITY;runTime=0.0;ghostTimer=0.0;open()}
            return
        }
        time+=dt
        val auto=automatic()
        val rawPilot=TerraPilot.command(track,d,state,time,ledger.score)
        val pilot=if(d.finalCourse){
            val refined=if(track.stable)rawPilot else TerraUltimate.refine(handle,track,d,state,rawPilot)
            val moduleIndex=(state[2]/track.length).toInt().coerceIn(track.modules.indices)
            val next=track.modules.getOrNull(moduleIndex+1)
            val local=state[2]-track.modules[moduleIndex].start
            if(!refined.guided&&next?.type in listOf(64,65,67)&&local>30f)refined.copy(az=min(refined.az,((10.5f-state[9])*5f).coerceIn(-19f,19f)))else refined
        }else rawPilot
        var cmd=if(auto)pilot else {
            val max=7f;val z=if(brake)0f else inputZ*max;val x=if(brake)0f else inputX*max
            val a=((x-state[7])*5f).coerceIn(-14f,14f);val b=((z-state[9])*5f).coerceIn(-14f,14f)
            if(d.mode==2&&abs(inputX)<.15f)TerraCommand(.7f*a+.3f*pilot.ax,b) else TerraCommand(a,b)
        }
        cooldown=(cooldown-dt).coerceAtLeast(0.0)
        val module=track.module(state[2]);val local=state[2]-module.start
        val currentSector=streamStart.toLong()+(module.start/track.length).toLong()
        if(currentSector!=watchedSector){watchedSector=currentSector;sectorClock=0.0;repairUsed=false;repairTime=0.0};sectorClock+=dt
        val key=currentSector*4+if((module.type==13&&local>12f)||(module.type==21&&local>11f))1 else 0
        if(revisedPilot()&&auto&&!cmd.guided){
            if(stuck>.85&&!repairUsed&&state[10]>.5f&&local in 7f..32f&&abs(state[9])<2f){repairUsed=true;repairTime=.65;autoJumpKey=-1L;cooldown=0.0}
            if(repairTime>0){repairTime=(repairTime-dt).coerceAtLeast(0.0);cmd=TerraCommand((-state[0]*9f-state[7]*4f).coerceIn(-14f,14f),-15f)}
            else if(repairUsed&&stuck>.85&&local in 7f..30f&&state[10]>.5f){cmd=cmd.copy(jump=true,jumpVelocity=11.8f,az=19f)}
        }
        val ask=jumpQueued>0.0||(auto&&cmd.jump&&key!=autoJumpKey)
        if(ask&&cooldown<=0&&TerraNative.jump(handle,if(d.fantasy)cmd.jumpVelocity else 5.6f)){jumpQueued=0.0;cooldown=.62;jumps++;jumped=true;airTime=0.0;if(auto)autoJumpKey=key}
        jumpQueued=(jumpQueued-dt).coerceAtLeast(0.0)
        val boosted=boostHeld&&state[9]>0&&ledger.boost(dt)
        val strip=module.type==18&&local in 6f..15f&&state[9]>0f
        boosting=boosted||strip
        val az=if(boosting)(cmd.az+(if(boosted)9f else 5f)).coerceAtMost(19f) else cmd.az
        track.motion(time,motion)
        if(cmd.guided)TerraNative.guidedStep(handle,dt.toFloat(),cmd.ax,cmd.ay,az,motion,state) else TerraNative.step(handle,dt.toFloat(),cmd.ax,az,motion,state)
        if(bridge.isNotEmpty())TerraNative.bridgePoses(handle,bridge)
        check(state.all{it.isFinite()}){"Jolt returned nonfinite ball state"}
        val blend=(1-exp(-dt*5)).toFloat()
        for(i in 0..2)camera[i]+=(state[i]-camera[i])*blend
        if(state[11]>lastContacts&&abs(state[8])>.9f)emit(0)
        lastContacts=state[11]
        val z=state[2]
        val meters=globalMeters()
        ledger.progress(meters)
        val nowGround=state[10]>.5f
        if(!nowGround)airTime+=dt else if(!grounded){
            if(jumped&&airTime>.30&&ledger.stunt(meters))emit(1)
            jumped=false;airTime=0.0
        }
        grounded=nowGround
        if(d.expanded&&(!track.stable||((time*120).toLong()%6L==0L))){val global=streamStart.toLong()+(module.start/track.length).toLong();if(global>lastNearMiss&&TerraExpansion.nearMiss(track,state,time,d.radius)){lastNearMiss=global;ledger.nearMiss();emit(1)}}
        if(d.fantasy&&nowGround&&z-module.start>37f){val global=streamStart.toLong()+(module.start/track.length).toLong();if(global>lastChaosClear){lastChaosClear=global;ledger.challenge();emit(1)}}
        val cinematic=if(!nowGround&&state[1]>1.05f||track.stable&&module.type in 64..65)1f else 0f;directorBlend+=(cinematic-directorBlend)*(1-exp(-dt*4)).toFloat()
        if(d.course!=0)for(p in track.pickups){
            if(abs(z-p.z)<.9f&&abs(state[0]-p.x)<.9f&&abs(state[1]-p.y)<1.0f&&ledger.collect(p.id))emit(1)
        }
        val cp=(z/track.length).toInt().coerceIn(track.modules.indices)
        if(cp>checkpoint&&z-cp*track.length in 1.5f..5f&&state[10]>.5f&&abs(state[0])<1.8f){checkpoint=cp;ledger.checkpoint();emit(1)}
        if(state[1]<-5f||abs(state[0])>12f||z< -8f){failRun()}
        else if(d.course!=2&&z>=track.finish&&state[10]>.5f){status=2;ledger.finish();hold=0.0;emit(3);if(ghostEligible&&runTime<bestTime&&run.isNotEmpty()){bestTime=runTime;best=run.map{it.copyOf()}}}
        if(z>bestZ+.25f){bestZ=z;stuck=0.0;if(repairUsed&&repairTime==0.0&&local>34f)repairUsed=false}else if(track.stable&&cmd.guided&&hypot(hypot(state[7],state[8]),state[9])>3f)stuck=0.0 else stuck+=dt
        if(auto&&status==0&&(stuck>(if(revisedPilot()){if(cmd.guided)2.4 else 2.1}else if(cmd.guided)12.0 else 7.0)||revisedPilot()&&sectorClock>18.0)){failRun()}
        if(d.course==2&&status==0&&checkpoint>=track.modules.size-2&&nowGround&&z-cp*track.length in 2f..5f)stream()
        runTime+=dt;ghostTimer+=dt
        if(ghostTimer>=.1){ghostTimer-=.1;if(d.course!=2&&run.size<6000)run.add(state.copyOfRange(0,3))}
    }
    override fun step(tick:Long,dtSeconds:Double){accumulator+=dtSeconds.coerceIn(0.0,.05);var n=0;while(accumulator>=1.0/120-1e-10&&n++<8){accumulator=(accumulator-1.0/120).coerceAtLeast(0.0);physicsTick(1.0/120)}}
    override fun snapshot():TerraFrame{val g=best.getOrNull((runTime*10).toInt())?.copyOf()?:FloatArray(0);return TerraFrame(variant,parameter,round,time,state.copyOf(),camera.copyOf(),checkpoint,attempts,events,cue,status,automatic(),g,streamStart,ledger.score,ledger.distance,ledger.coins,ledger.combo,ledger.mask,ledger.energy,ledger.score,jumps,lives,rankedManual,boosting,directorBlend,bridge=bridge.copyOf(),stable=track.stable)}
    override fun close(){if(handle!=0L){TerraNative.destroy(handle);handle=0L}}
}
