package com.techwadh.engine
import kotlin.math.*

/** Original lever fountain; small falling balls, rigid spring-loaded beam,
 * and a heavier launch ball. Independent marbles, no pairwise contact. */
object FountainDesign {
    data class Plate(val x:Double,val y:Double,val angle:Double,val length:Double,val bounce:Double)
    data class Profile(val title:String,val plates:List<Plate>,val sources:List<Int>)
    // Legacy frame geometry retained for old journal playback.
    val heights=listOf(1.5,2.5,3.5,5.0,6.5)
    val profiles=listOf(
        Profile("Prism arc",listOf(Plate(-1.75,1.25,-.44,1.8,.87)),listOf(0)),
        Profile("Twin fountains",listOf(Plate(-2.1,1.35,-.48,1.65,.88),Plate(2.1,1.35,.48,1.65,.88)),listOf(0,1)),
        Profile("Golden cascade",listOf(Plate(-2.45,2.35,-.44,1.75,.76),Plate(.65,.85,-.38,2.25,.82)),listOf(0)),
        Profile("Crossfire",listOf(Plate(-1.85,1.1,-.62,1.7,.90),Plate(1.85,1.1,.62,1.7,.90)),listOf(0,1)),
        Profile("Crown fountain",listOf(Plate(-2.3,1.0,-.33,1.35,.91),Plate(0.0,1.2,0.0,1.25,.86),Plate(2.3,1.0,.33,1.35,.91)),listOf(0,1,2))
    )
    data class Rig(val x:Double,val y:Double,val z:Double,val dir:Double,val arm:Double,val inertia:Double)
    val rigs=listOf(
        listOf(Rig(-.55,1.35,0.0,1.0,1.05,.075)),
        listOf(Rig(-1.65,1.2,-.65,1.0,.85,.065),Rig(1.65,1.2,.65,-1.0,.85,.065)),
        listOf(Rig(-1.5,2.0,-.55,1.0,.85,.065),Rig(1.45,1.05,.65,1.0,.88,.080)),
        listOf(Rig(-1.65,1.35,-.9,1.0,.95,.060),Rig(1.65,1.35,.9,-1.0,.95,.060)),
        listOf(Rig(-2.1,1.1,-.8,1.0,.68,.055),Rig(0.0,1.5,.65,1.0,.68,.065),Rig(2.1,1.1,-.8,-1.0,.68,.055))
    )
    const val RADIUS=.085
    const val SMALL=.047
    const val LARGE=.19
    const val GRAVITY=9.81
    const val CAPACITY=768
    const val REST=-.22
    const val SMALL_MASS=.012
    const val LOAD_MASS=.065
    fun sourceY(p:Plate,h:Double)=p.y+h+RADIUS
    fun sourceX(r:Rig)=r.x-r.dir*r.arm*.78
    fun sourceY(r:Rig,h:Double)=r.y+h+.18
    fun dropSpeed(h:Double)=sqrt(2*GRAVITY*h)
    fun normalBounce(vx:Double,vy:Double,p:Plate):Pair<Double,Double>{
        val nx=-sin(p.angle);val ny=cos(p.angle);val vn=vx*nx+vy*ny
        if(vn>=0)return vx to vy
        return (vx-(1+p.bounce)*vn*nx) to (vy-(1+p.bounce)*vn*ny)
    }
    /** Normal impulse between a point mass and a rotating rigid beam. */
    fun impulse(relativeNormal:Double,arm:Double,inertia:Double):Double =
        if(relativeNormal>=0)0.0 else -(1.0+.56)*relativeNormal/(1/SMALL_MASS+arm*arm/inertia)
}
data class FountainFrame(val variant:Int,val heightIndex:Int,val count:Int,val impacts:Long,val apex:Float,val packed:FloatArray,
    val depth:FloatArray=FloatArray(0),val levers:FloatArray=FloatArray(0),val launches:Long=0){
    init{require(variant in FountainDesign.profiles.indices&&heightIndex in FountainDesign.heights.indices&&count in 0..FountainDesign.CAPACITY&&packed.size==count*3)
        require(depth.isEmpty()&&levers.isEmpty()||depth.size==count&&levers.size==FountainDesign.rigs[variant].size*2)}
    val mechanical get()=levers.isNotEmpty()
    val height get()=FountainDesign.heights[heightIndex]
}
class MarbleFountain:Scene<FountainFrame>{
    override val descriptor=SceneDescriptor("marble-fountain","Marble Fountain",1)
    private data class Ball(var x:Double,var y:Double,var z:Double,var vx:Double,var vy:Double,var vz:Double,val color:Float,val rig:Int,val large:Boolean=false,var age:Double=0.0,var hit:Boolean=false)
    private data class Lever(var angle:Double=FountainDesign.REST,var omega:Double=0.0,var loaded:Boolean=true,var wait:Double=0.0)
    private val balls=ArrayList<Ball>(FountainDesign.CAPACITY)
    private var levers=Array(1){Lever()}
    private var random=kotlin.random.Random(0)
    private var clock=0.0;private var feed=0.0;private var serial=0
    private var impacts=0L;private var launches=0L;private var apex=0.0
    var variant=0
        set(value){require(value in FountainDesign.profiles.indices);field=value}
    var heightIndex=2
        set(value){require(value in FountainDesign.heights.indices);field=value}
    override fun reset(seed:Long){balls.clear();random=kotlin.random.Random(seed);clock=0.0;feed=0.0;serial=0;impacts=0;launches=0;apex=0.0;levers=Array(FountainDesign.rigs[variant].size){Lever()}}
    private fun emit(i:Int){
        if(balls.size>=FountainDesign.CAPACITY-12)return
        val r=FountainDesign.rigs[variant][i]
        val lane=serial%5
        balls.add(Ball(FountainDesign.sourceX(r)+(random.nextDouble()-.5)*.14,FountainDesign.sourceY(r,FountainDesign.heights[heightIndex])+(random.nextDouble()-.5)*.10,r.z+(lane-2)*.105,(random.nextDouble()-.5)*.08,0.0,0.0,((serial*37)%101)/100f,i))
        serial++
    }
    override fun step(tick:Long,dtSeconds:Double){
        val dt=dtSeconds.coerceIn(0.0,.025)
        val rigs=FountainDesign.rigs[variant]
        clock+=dt;feed+=dt
        while(feed>=.036){
            for(i in rigs.indices)if((clock+i*.27)%1.55<.52)repeat(6){emit(i)}
            feed-=.036
        }
        for(i in rigs.indices){
            val r=rigs[i];val l=levers[i]
            val inertia=r.inertia+if(l.loaded)FountainDesign.LOAD_MASS*r.arm*r.arm else 0.0
            l.omega+=(-3.6*(l.angle-FountainDesign.REST)-.62*l.omega)/inertia*dt
            l.angle+=l.omega*dt
            if(l.angle>.48){l.angle=.48;l.omega=min(0.0,-l.omega*.15)}
            if(l.angle<-.38){l.angle=-.38;l.omega=max(0.0,-l.omega*.15)}
            l.wait=(l.wait-dt).coerceAtLeast(0.0)
            if(!l.loaded&&l.wait==0.0&&l.angle<-.15&&abs(l.omega)<1.6)l.loaded=true
        }
        var i=0
        while(i<balls.size){
            val b=balls[i];val rad=if(b.large)FountainDesign.LARGE else FountainDesign.SMALL
            b.age+=dt;val x0=b.x;val y0=b.y
            b.vy-=FountainDesign.GRAVITY*dt
            val x1=x0+b.vx*dt;val y1=y0+b.vy*dt
            val r=rigs[b.rig];val l=levers[b.rig]
            val sn=sin(l.angle);val cs=cos(l.angle)
            val u0=(x0-r.x)*r.dir;val u1=(x1-r.x)*r.dir
            val d0=-u0*sn+(y0-r.y)*cs-rad-.065
            val d1=-u1*sn+(y1-r.y)*cs-rad-.065
            var bounced=false
            if(!b.large&&!b.hit&&d0>=0&&d1<0){
                val t=d0/(d0-d1);val u=u0+(u1-u0)*t;val y=y0+(y1-y0)*t
                val arm=u*cs+(y-r.y)*sn
                if(abs(arm)<=r.arm+.08){
                    val rel=-b.vx*r.dir*sn+b.vy*cs-l.omega*arm
                    val inertia=r.inertia+if(l.loaded)FountainDesign.LOAD_MASS*r.arm*r.arm else 0.0
                    val j=FountainDesign.impulse(rel,arm,inertia)
                    if(j>0){
                        b.vx+=(-sn*r.dir*j/FountainDesign.SMALL_MASS);b.vy+=cs*j/FountainDesign.SMALL_MASS
                        l.omega=(l.omega-j*arm/inertia).coerceIn(-12.0,12.0)
                        b.x=r.x+u*r.dir+b.vx*dt*(1-t);b.y=y+.003+b.vy*dt*(1-t)
                        b.vz=(random.nextDouble()-.5)*2.5;b.hit=true;impacts++;bounced=true
                    }
                }
            }
            if(!bounced){b.x=x1;b.y=y1}
            b.z+=b.vz*dt
            if(b.y<rad){b.y=rad;if(b.vy< -1.0){b.vy=-b.vy*.28;b.vx*=.75;b.vz*=.75}else{b.vy=0.0;b.vx*=.90;b.vz*=.90}}
            if(abs(b.x)>4.05-rad){b.x=b.x.coerceIn(-4.05+rad,4.05-rad);b.vx*=-.38}
            if(abs(b.z)>2.9){b.z=b.z.coerceIn(-2.9,2.9);b.vz*=-.38}
            if(b.age>(if(b.large)5.5 else 3.4)||(b.hit&&b.age>1.6&&b.y<rad+.002&&abs(b.vx)+abs(b.vz)<.25)){balls.removeAt(i)}else i++
        }
        for(i in rigs.indices){
            val r=rigs[i];val l=levers[i]
            if(l.loaded&&l.angle>-.15&&l.omega>1.0&&balls.size<FountainDesign.CAPACITY-3){
                val a=r.arm*.86;val sn=sin(l.angle);val cs=cos(l.angle)
                val vx=-r.dir*a*sn*l.omega;val vy=a*cs*l.omega
                val x=r.x+r.dir*(a*cs-FountainDesign.LARGE*sn);val y=r.y+a*sn+FountainDesign.LARGE*cs+.07
                balls.add(Ball(x,y,r.z,vx,vy,0.0,-1f,i,true));launches++;l.loaded=false;l.wait=.55
                apex=max(apex,y+vy*vy/(2*FountainDesign.GRAVITY))
            }
        }
    }
    override fun snapshot():FountainFrame{
        val data=FloatArray(balls.size*3);val z=FloatArray(balls.size)
        for((i,b) in balls.withIndex()){data[i*3]=b.x.toFloat();data[i*3+1]=b.y.toFloat();data[i*3+2]=b.color;z[i]=b.z.toFloat()}
        val motion=FloatArray(levers.size*2)
        for(i in levers.indices){motion[i*2]=levers[i].angle.toFloat();motion[i*2+1]=if(levers[i].loaded)1f else 0f}
        return FountainFrame(variant,heightIndex,balls.size,impacts,apex.toFloat(),data,z,motion,launches)
    }
    override fun close(){balls.clear()}
}
