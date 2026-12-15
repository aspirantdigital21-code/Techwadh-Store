package com.techwadh.engine

import kotlin.math.*

/** Single cinematic continuous course. The path is authored from the same
 * obstacle envelopes as the renderer. No rigid-body retry or scripted timeline
 * restart: position is a continuous function of forward distance. */
object TerraContinuous {
    val families=intArrayOf(24,25,26,27,28,29,30,31,33,35,36,37,40,44,45,52,62,63,67)
    private val dodge=setOf(25,27,31,35,67)
    private val gap=setOf(28,33,36,45,63)
    fun normalize(d:TerraDesign)=d.copy(course=2,mode=1,chaos=5,ultimate=true,studio=d.studio.coerceIn(1,3),controls=0,personality=0,camera=0,size=1,mass=1)
    fun type(global:Int,seed:Int):Int{
        // Each block is a deterministic permutation, not a repeating fixed clip.
        val block=global/families.size
        val i=global%families.size
        val shift=((block.toLong()*7+seed*3)%families.size).toInt()
        return families[(i*7+shift)%families.size]
    }
    fun name(type:Int)=when(type){67->"Slalom gauntlet";63->"Summit gap";31->"Sliding razor";28->"Lava chasm";else->TerraTrack.names[type]}
    fun side(global:Int)=if(global%2==0)1f else -1f
    fun height(type:Int)=when(type){44->4.8f;29,63->4.0f;45,52->3.6f;28,33,36->3.1f;40,62,30->3.4f;else->2.8f}
    private fun smooth(v:Float):Float{val u=v.coerceIn(0f,1f);return u*u*(3f-2f*u)}
    private fun window(z:Float,a:Float,b:Float,c:Float,d:Float)=smooth((z-a)/(b-a))*(1f-smooth((z-c)/(d-c)))
    fun path(type:Int,global:Int,z:Float,r:Float):TerraV{
        val x=if(type in dodge)side(global)*2.35f*window(z,7f,17f,31f,40f) else 0f
        val u=((z-9f)/30f).coerceIn(0f,1f)
        val y=if(type in dodge||u<=0f||u>=1f)0f else height(type)*sin(PI.toFloat()*u).pow(2)
        return TerraV(x,r+y,z)
    }
    fun geometry(type:Int,start:Float,global:Int,phase:Float):List<TerraBox>{
        val b=ArrayList<TerraBox>()
        fun box(x:Float,y:Float,z:Float,hx:Float,hy:Float,hz:Float,mat:Int=0,motion:Int=0,amp:Float=0f,rate:Float=1f){
            b.add(TerraBox(TerraPose(x,y,start+z),hx,hy,hz,mat,motion,phase,amp,rate))
        }
        fun deck(a:Float,z:Float,w:Float=3.65f,mat:Int=0)=box(0f,-.2f,(a+z)*.5f,w,.2f,(z-a)*.5f,mat)
        fun hurdle(z:Float,h:Float,mat:Int=7,motion:Int=0,amp:Float=0f)=box(0f,h*.5f,z,3.05f,h*.5f,.35f,mat,motion,amp,1.3f)
        if(type in gap){deck(0f,20f,mat=if(type==33)8 else 0);deck(28f,48f,if(type==36)2.9f else 3.65f)}
        else deck(0f,48f)
        when(type){
            24->hurdle(24f,1.2f,10,6,.3f)
            25->box(-side(global)*1.1f,.85f,24f,1.55f,.85f,.65f,11,5,.2f)
            26->hurdle(24f,1.4f,12,6,.28f)
            27->box(-side(global)*1.0f,.9f,24f,1.35f,.9f,.65f,13,1,.25f)
            29->hurdle(24f,2.6f)
            30->for(z in listOf(21f,24f,27f))hurdle(z,1.4f)
            31->box(-side(global)*1.1f,.65f,24f,1.5f,.5f,.55f,14,1,.22f)
            35->box(-side(global)*1.1f,.55f,24f,1.45f,.32f,.35f,17,1,.25f)
            37->hurdle(24f,1.35f,18,6,.26f)
            40->{hurdle(22f,1.35f,10,6,.25f);hurdle(26f,1.4f,18,6,.25f)}
            44->hurdle(24f,3.0f)
            52->{hurdle(24f,1.8f,10,6,.22f);for(s in listOf(-1f,1f))box(s*3.35f,1.2f,24f,.25f,1.2f,.35f,15)}
            62->for(z in listOf(21f,24f,27f))hurdle(z,1.65f)
            67->{for(z in listOf(21f,25f,28f))box(-side(global)*1.25f,.7f,z,1.45f,.7f,.38f,15)}
        }
        return TerraStability.geometry(b,global)
    }
    /** Swept conservative envelope; all animated obstacles are translations.
     * The sphere must remain separated at every possible phase. */
    fun clearance(p:TerraV,b:TerraBox,r:Float):Float{
        val ax=if(b.motion==1||b.motion==6)abs(b.amplitude)else 0f
        val ay=if(b.motion==5)abs(b.amplitude)else if(b.motion==6).12f else 0f
        val dx=max(0f,abs(p.x-b.base.x)-b.hx-ax)
        val dy=max(0f,abs(p.y-b.base.y)-b.hy-ay)
        val dz=max(0f,abs(p.z-b.base.z)-b.hz)
        return sqrt(dx*dx+dy*dy+dz*dz)-r
    }
    fun speed(score:Long)=9.5+16.5*(1-exp(-score.coerceAtLeast(0).toDouble()/18000.0))
}
class TerraContinuousScene:Scene<TerraFrame>{
    override val descriptor=SceneDescriptor("terra-roll","TerraRoll",1)
    private var d=TerraContinuous.normalize(TerraDesign(camera=4))
    private var route=0
    private var distance=2.5;private var time=0.0;private var speed=9.5
    private var origin=0;private var score=0L;private var coins=0;private var jumps=0;private var events=0L
    private var lastCoin=-1L;private var lastJump=-1
    private val b=FloatArray(12);private val c=FloatArray(3);private var director=0f
    private var type=TerraContinuous.type(0,0)
    private val marks=floatArrayOf(5f,40f,44f)
    fun configure(design:TerraDesign){
        // Geometry seed remains locked for the duration of a take. Visual
        // settings may change live without restarting the run.
        if(time==0.0){route=design.route;type=TerraContinuous.type(0,route)}
        d=TerraContinuous.normalize(design).copy(route=route,size=1,mass=1)
    }
    override fun reset(seed:Long){
        route=d.route;distance=2.5;time=0.0;speed=9.5;origin=0;score=0;coins=0;jumps=0;events=0;lastCoin=-1;lastJump=-1;director=0f
        type=TerraContinuous.type(0,route);b.fill(0f);b[6]=1f
        val p=TerraContinuous.path(type,0,2.5f,d.radius)
        b[0]=p.x;b[1]=p.y;b[2]=p.z;b[9]=speed.toFloat();b[10]=1f
        c[0]=p.x;c[1]=p.y;c[2]=p.z
    }
    override fun step(tick:Long,dtSeconds:Double){
        val dt=dtSeconds.coerceIn(0.0,.25);if(dt==0.0)return
        val previous=distance;val oldOrigin=origin
        // Smooth, monotonically rising speed. No collision-related deceleration.
        speed+=(TerraContinuous.speed(score)-speed)*(1-exp(-dt*1.4))
        distance+=speed*dt;time+=dt
        val sector=(distance/48.0).toInt();val local=(distance-sector*48.0).toFloat()
        type=TerraContinuous.type(sector,route)
        if(sector>=origin+4)origin=sector-1
        val p=TerraContinuous.path(type,sector,local,d.radius)
        val x=b[0];val y=b[1]
        b[0]=p.x;b[1]=p.y;b[2]=(distance-origin*48.0).toFloat()
        b[7]=((p.x-x)/dt).toFloat();b[8]=((p.y-y)/dt).toFloat();b[9]=speed.toFloat()
        val air=p.y>d.radius+.02f;b[10]=if(air)0f else 1f
        // Integrate rolling quaternion about horizontal travel axis. Rotation
        // persists across streaming boundaries and during airborne stunts.
        val dx=p.x-x;val dz=(distance-previous).toFloat();val len=hypot(dx,dz)
        if(len>1e-6f){
            val angle=len/d.radius*.5f;val s=sin(angle);val ax=dz/len*s;val az=-dx/len*s;val aw=cos(angle)
            val qx=b[3];val qy=b[4];val qz=b[5];val qw=b[6]
            b[3]=aw*qx+ax*qw-az*qy;b[4]=aw*qy+az*qx-ax*qz;b[5]=aw*qz+az*qw+ax*qy;b[6]=aw*qw-ax*qx-az*qz
            val norm=sqrt(b[3]*b[3]+b[4]*b[4]+b[5]*b[5]+b[6]*b[6]);for(i in 3..6)b[i]/=norm
        }
        if(air&&lastJump!=sector){lastJump=sector;jumps++;events++}
        // Same pickups as the shared track; each can be earned only once.
        for(i in marks.indices){
            val point=sector*48.0+marks[i];val id=sector.toLong()*3+i
            if(previous<point&&distance>=point&&id>lastCoin){lastCoin=id;coins++;events++}
        }
        score=max(score,(distance-2.5).toLong()*2+coins.toLong()*25+sector.toLong()*150+jumps.toLong()*40)
        val k=(1-exp(-dt*7)).toFloat();c[0]+=(b[0]-c[0])*k;c[1]+=(b[1]-c[1])*k;c[2]-=(origin-oldOrigin)*48f;c[2]+=(b[2]-c[2])*k
        director+=((if(air) .5f else 0f)-director)*k
    }
    override fun close()=Unit
    override fun snapshot():TerraFrame{
        val sector=(distance/48.0).toInt()
        var collected=0L
        for(i in 0 until 18)if(origin.toLong()*3+i<=lastCoin)collected=collected or (1L shl i)
        return TerraFrame(variant=d.encode(),parameter=0,round=0,seconds=time,ball=b.copyOf(),camera=c.copyOf(),checkpoint=(sector-origin).coerceIn(0,5),attempts=1,events=events,cue=1,status=0,automatic=true,ghost=FloatArray(0),streamStart=origin,score=score,distance=(distance-2.5).toLong(),coins=coins,combo=min(10,1+coins/3),collected=collected,energy=100f,bestScore=score,jumps=jumps,directorBlend=director,stable=true,continuous=true)
    }
}
