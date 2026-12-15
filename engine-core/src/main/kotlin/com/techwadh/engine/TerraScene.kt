package com.techwadh.engine

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.*
import kotlin.random.Random

/** No fallback/spline movement: Jolt owns the ball pose and contacts. */
internal object TerraNative {
    init { System.loadLibrary("terraroll") }
    external fun create(boxes:FloatArray,radius:Float,mass:Float):Long
    external fun destroy(handle:Long)
    external fun reset(handle:Long,x:Float,y:Float,z:Float,out:FloatArray)
    external fun step(handle:Long,dt:Float,ax:Float,az:Float,motion:FloatArray,out:FloatArray)
}
data class TerraDesign(val world:Int=0,val mode:Int=1,val camera:Int=0,val skin:Int=0,val size:Int=1,
    val mass:Int=1,val personality:Int=0,val quality:Int=1,val sound:Int=0,val route:Int=0){
    companion object {
        val titles=listOf("World","Controller","Camera","Ball skin","Radius","Mass","Pilot personality","Quality","Sound","Course seed")
        val choices=listOf(listOf("Tulip Valley","Blossom Forest","Tropical Islands","Alpine Peaks","Desert Canyon","Cyber City","Floating Kingdom","Cosmic Expedition"),
            listOf("Adventure manual","Auto Pilot","Assisted play","Cinematic cruise","Procedural rounds"),
            listOf("Chase","Aerial","Side cinematic","Front reverse","Director"),
            listOf("Carbon lime","Chrome","Amber","Azure","Pearl","Custom"),
            listOf("Small","Standard","Large"),listOf("Light","Standard","Heavy"),
            listOf("Smooth","Cautious","Aggressive","Speed"),
            listOf("Performance","Balanced","High"),listOf("Original effects","Quiet","Off"),
            listOf("Classic","Amber","Jade","Azure","Violet","Gold"))
        val radii=floatArrayOf(.46f,.55f,.64f);val masses=floatArrayOf(1f,2f,4f)
        val lengths=intArrayOf(6,8,10,12,14)
        private val limit=choices.fold(1L){a,b->a*b.size}
        fun valid(v:Int)=v>=0&&v.toLong()<limit
        fun decode(v:Int):TerraDesign{require(valid(v));var k=v;val a=IntArray(choices.size){i->val q=k%choices[i].size;k/=choices[i].size;q};return TerraDesign(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9])}
    }
    fun values()=intArrayOf(world,mode,camera,skin,size,mass,personality,quality,sound,route)
    init{require(values().withIndex().all{(i,v)->v in choices[i].indices})}
    fun encode():Int{var n=0L;var s=1L;for((i,v) in values().withIndex()){n+=v*s;s*=choices[i].size};return n.toInt()}
    fun option(i:Int,v:Int):TerraDesign{require(i in choices.indices&&v in choices[i].indices);val a=values();a[i]=v;var n=0L;var s=1L;for((j,q) in a.withIndex()){n+=q*s;s*=choices[j].size};return decode(n.toInt())}
    val radius get()=radii[size]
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
            else->base
        }
    }
}
data class TerraModule(val type:Int,val start:Float,val phase:Float)
class TerraTrack private constructor(val modules:List<TerraModule>,val boxes:List<TerraBox>){
    companion object{
        const val LENGTH=24f
        val names=listOf("Slalom","Pendulum","Downhill / uphill","Twin rails","Moving bridge","Launch gap","Rotating bridge","Sliding gate","Narrow path","Lift transfer","Banked deck","Finish approach")
        fun create(d:TerraDesign,parameter:Int,round:Int):TerraTrack{
            require(parameter in TerraDesign.lengths.indices)
            val count=TerraDesign.lengths[parameter]
            val rng=Random(d.route*887+round*127)
            val types=if(d.route==0&&round==0)listOf(0,1,2,3,4,5,6,7,8,9,10,11,0,5) else (0..11).shuffled(rng)+listOf(0,5)
            val m=ArrayList<TerraModule>();val b=ArrayList<TerraBox>()
            fun box(x:Float,y:Float,z:Float,hx:Float,hy:Float,hz:Float,mat:Int=0,motion:Int=0,phase:Float=0f,amp:Float=0f,rate:Float=.9f,friction:Float=.85f,qx:Float=0f,qy:Float=0f,qz:Float=0f,qw:Float=1f){
                b.add(TerraBox(TerraPose(x,y,z,qx,qy,qz,qw),hx,hy,hz,mat,motion,phase,amp,rate,friction))
            }
            fun flat(start:Float,end:Float,width:Float=2.45f,y:Float=0f,mat:Int=0){box(0f,y-.20f,(start+end)*.5f,width,.20f,(end-start)*.5f,mat)}
            fun ramp(start:Float,end:Float,y0:Float,y1:Float,width:Float=2.45f){
                val angle=atan2((y1-y0).toDouble(),(end-start).toDouble());val half=hypot((end-start).toDouble(),(y1-y0).toDouble()).toFloat()*.5f
                box(0f,(y0+y1)*.5f-.2f*cos(angle).toFloat(),(start+end)*.5f+.2f*sin(angle).toFloat(),width,.2f,half,0,qx=-sin(angle*.5).toFloat(),qw=cos(angle*.5).toFloat())
            }
            for(i in 0 until count){
                val s=i*LENGTH;val type=types[i];val phase=if(d.route==0&&round==0)0f else rng.nextFloat()*6.28f
                m.add(TerraModule(type,s,phase))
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
                    else->flat(s,s+24)
                }
            }
            flat(count*LENGTH,count*LENGTH+6,2.7f,mat=6)
            return TerraTrack(m,b)
        }
    }
    val finish=modules.size*LENGTH+3f
    val moving=boxes.filter{it.moving}
    fun module(z:Float)=modules[(z/LENGTH).toInt().coerceIn(modules.indices)]
    fun nativeBoxes():FloatArray{
        val a=FloatArray(boxes.size*12)
        for((i,b) in boxes.withIndex()){val p=b.pose(0.0);val k=i*12
            a[k]=p.x;a[k+1]=p.y;a[k+2]=p.z;a[k+3]=b.hx;a[k+4]=b.hy;a[k+5]=b.hz
            a[k+6]=p.qx;a[k+7]=p.qy;a[k+8]=p.qz;a[k+9]=p.qw;a[k+10]=if(b.moving)1f else 0f;a[k+11]=b.friction}
        return a
    }
    fun motion(t:Double,out:FloatArray){
        require(out.size==moving.size*7)
        for((i,b) in moving.withIndex()){val p=b.pose(t);val k=i*7;out[k]=p.x;out[k+1]=p.y;out[k+2]=p.z;out[k+3]=p.qx;out[k+4]=p.qy;out[k+5]=p.qz;out[k+6]=p.qw}
    }
}
data class TerraCommand(val ax:Float,val az:Float)
object TerraPilot{
    /** Look-ahead lane/velocity planner. Only requests acceleration; no pose edits. */
    fun command(track:TerraTrack,d:TerraDesign,s:FloatArray,t:Double):TerraCommand{
        val x=s[0];val z=s[2];val vx=s[7];val vz=s[9];val m=track.module(z);val local=z-m.start
        val speed=floatArrayOf(5.6f,4.6f,6.5f,7.4f)[d.personality]*(if(d.mode==3).82f else 1f)
        var target=0f;var desired=speed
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
        }
        val steer=((target-x)*12f-vx*5.6f).coerceIn(-14f,14f)
        val drive=((desired-vz)*5.0f).coerceIn(-14f,13f)
        return TerraCommand(steer,drive)
    }
}
data class TerraFrame(val variant:Int,val parameter:Int,val round:Int,val seconds:Double,
    val ball:FloatArray,val camera:FloatArray,val checkpoint:Int,val attempts:Int,val events:Long,val cue:Int,
    val status:Int,val automatic:Boolean,val ghost:FloatArray){
    val design get()=TerraDesign.decode(variant)
    val label get()=when(status){1->"Fell · Retry checkpoint";2->"Course complete · "+attempts+" attempts";else->(if(automatic)"Auto" else "Manual")+" · "+(checkpoint+1)+"/"+TerraDesign.lengths[parameter]+" · "+((hypot(ball[7],ball[9])*3.6f).toInt())+" km/h"}
    fun write(o:DataOutputStream){o.writeInt(variant);o.writeInt(parameter);o.writeInt(round);o.writeDouble(seconds);for(v in ball)o.writeFloat(v);for(v in camera)o.writeFloat(v);o.writeInt(checkpoint);o.writeInt(attempts);o.writeLong(events);o.writeInt(cue);o.writeInt(status);o.writeBoolean(automatic);o.writeInt(ghost.size);for(v in ghost)o.writeFloat(v)}
    companion object{
        fun read(i:DataInputStream):TerraFrame{val v=i.readInt();val p=i.readInt();val round=i.readInt();val t=i.readDouble();require(TerraDesign.valid(v)&&p in TerraDesign.lengths.indices&&round>=0&&t.isFinite()&&t>=0)
            val b=FloatArray(12){i.readFloat().also{require(it.isFinite())}};val c=FloatArray(3){i.readFloat().also{require(it.isFinite())}}
            val cp=i.readInt();val a=i.readInt();val e=i.readLong();val q=i.readInt();val st=i.readInt();val auto=i.readBoolean();val n=i.readInt()
            require(cp in 0 until TerraDesign.lengths[p]&&a>=1&&e>=0&&q in 0..3&&st in 0..2&&n in listOf(0,3))
            return TerraFrame(v,p,round,t,b,c,cp,a,e,q,st,auto,FloatArray(n){i.readFloat().also{require(it.isFinite())}})
        }
    }
}
class TerraScene:Scene<TerraFrame>{
    override val descriptor=SceneDescriptor("terra-roll","TerraRoll",1)
    var variant=TerraDesign().encode()
        set(v){require(TerraDesign.valid(v));if(v==field)return;val old=d;field=v;d=TerraDesign.decode(v)
            if(old.size!=d.size||old.mass!=d.mass||old.route!=d.route)reset(0)
            else if(old.mode!=d.mode){manual=false;inputX=0f;inputZ=0f}}
    var parameter=2
        set(v){require(v in TerraDesign.lengths.indices);if(v!=field){field=v;reset(0)}}
    private var d=TerraDesign();private var track=TerraTrack.create(d,parameter,0)
    private var handle=0L;private val state=FloatArray(12);private val camera=FloatArray(3)
    private var motion=FloatArray(0);private var time=0.0;private var accumulator=0.0
    private var checkpoint=0;private var attempts=1;private var events=0L;private var cue=0;private var status=0;private var round=0
    private var hold=0.0;private var stuck=0.0;private var bestZ=0f;private var lastContacts=0f
    private var manual=false;private var inputX=0f;private var inputZ=0f;private var brake=false
    private var runTime=0.0;private var ghostTimer=0.0
    private val run=ArrayList<FloatArray>();private var best=emptyList<FloatArray>();private var bestTime=Double.POSITIVE_INFINITY
    private fun emit(c:Int){events++;cue=c}
    private fun open(){
        close();track=TerraTrack.create(d,parameter,round);motion=FloatArray(track.moving.size*7)
        handle=TerraNative.create(track.nativeBoxes(),d.radius,TerraDesign.masses[d.mass]);check(handle!=0L){"Native TerraRoll creation failed"}
        spawn(0)
    }
    private fun spawn(cp:Int){
        TerraNative.reset(handle,0f,d.radius+.035f,cp*TerraTrack.LENGTH+2.5f,state)
        camera[0]=state[0];camera[1]=state[1];camera[2]=state[2]
        bestZ=state[2];stuck=0.0;hold=0.0;status=0;lastContacts=state[11]
    }
    override fun reset(seed:Long){d=TerraDesign.decode(variant);round=0;time=0.0;accumulator=0.0;checkpoint=0;attempts=1;events=0;cue=0;manual=false;inputX=0f;inputZ=0f;brake=false;run.clear();best=emptyList();bestTime=Double.POSITIVE_INFINITY;runTime=0.0;ghostTimer=0.0;open()}
    fun input(x:Float,z:Float,active:Boolean,braking:Boolean=false){inputX=x.coerceIn(-1f,1f);inputZ=z.coerceIn(-1f,1f);manual=active;brake=braking}
    fun retry(){if(handle==0L)return;val completed=status==2;if(completed){checkpoint=0;runTime=0.0;ghostTimer=0.0;run.clear()};attempts++;spawn(checkpoint);emit(2)}
    private fun automatic()=d.mode!=0&&!manual
    private fun physicsTick(dt:Double){
        if(status!=0){
            hold+=dt
            if(status==1&&automatic()&&hold>=.75)retry()
            if(status==2&&d.mode==4&&hold>=1.2){round=(round+1)%10000;time=0.0;checkpoint=0;attempts=1;run.clear();best=emptyList();bestTime=Double.POSITIVE_INFINITY;runTime=0.0;ghostTimer=0.0;open()}
            return
        }
        time+=dt
        val auto=automatic()
        val pilot=TerraPilot.command(track,d,state,time)
        val cmd=if(auto)pilot else {
            val max=7f;val z=if(brake)0f else inputZ*max;val x=if(brake)0f else inputX*max
            val a=((x-state[7])*5f).coerceIn(-14f,14f);val b=((z-state[9])*5f).coerceIn(-14f,14f)
            if(d.mode==2&&abs(inputX)<.15f)TerraCommand(.7f*a+.3f*pilot.ax,b) else TerraCommand(a,b)
        }
        track.motion(time,motion)
        TerraNative.step(handle,dt.toFloat(),cmd.ax,cmd.az,motion,state)
        check(state.all{it.isFinite()}){"Jolt returned nonfinite ball state"}
        val blend=(1-exp(-dt*5)).toFloat()
        for(i in 0..2)camera[i]+=(state[i]-camera[i])*blend
        if(state[11]>lastContacts&&abs(state[8])>.9f)emit(0)
        lastContacts=state[11]
        val z=state[2]
        val cp=(z/TerraTrack.LENGTH).toInt().coerceIn(track.modules.indices)
        if(cp>checkpoint&&z-cp*TerraTrack.LENGTH in 1.5f..5f&&state[10]>.5f&&abs(state[0])<1.8f){checkpoint=cp;emit(1)}
        if(state[1]<-5f||abs(state[0])>12f||z< -8f){status=1;hold=0.0;emit(2)}
        else if(z>=track.finish&&state[10]>.5f){status=2;hold=0.0;emit(3);if(runTime<bestTime&&run.isNotEmpty()){bestTime=runTime;best=run.map{it.copyOf()}}}
        if(z>bestZ+.25f){bestZ=z;stuck=0.0}else stuck+=dt
        if(auto&&status==0&&stuck>7.0){status=1;hold=0.0;emit(2)}
        runTime+=dt;ghostTimer+=dt
        if(ghostTimer>=.1){ghostTimer-=.1;if(run.size<6000)run.add(state.copyOfRange(0,3))}
    }
    override fun step(tick:Long,dtSeconds:Double){accumulator+=dtSeconds.coerceIn(0.0,.05);var n=0;while(accumulator>=1.0/120-1e-10&&n++<8){accumulator=(accumulator-1.0/120).coerceAtLeast(0.0);physicsTick(1.0/120)}}
    override fun snapshot():TerraFrame{val g=best.getOrNull((runTime*10).toInt())?.copyOf()?:FloatArray(0);return TerraFrame(variant,parameter,round,time,state.copyOf(),camera.copyOf(),checkpoint,attempts,events,cue,status,automatic(),g)}
    override fun close(){if(handle!=0L){TerraNative.destroy(handle);handle=0L}}
}
