package com.techwadh.engine
import kotlin.math.*

/** Gravity-driven independent marbles and fixed finite inclined deflectors. */
object FountainDesign {
    data class Plate(val x:Double,val y:Double,val angle:Double,val length:Double,val bounce:Double)
    data class Profile(val title:String,val plates:List<Plate>,val sources:List<Int>)
    val heights=listOf(1.5,2.5,3.5,5.0,6.5)
    val profiles=listOf(
        Profile("Prism arc",listOf(Plate(-1.75,1.25,-.44,1.8,.87)),listOf(0)),
        Profile("Twin fountains",listOf(Plate(-2.1,1.35,-.48,1.65,.88),Plate(2.1,1.35,.48,1.65,.88)),listOf(0,1)),
        Profile("Golden cascade",listOf(Plate(-2.45,2.35,-.44,1.75,.76),Plate(.65,.85,-.38,2.25,.82)),listOf(0)),
        Profile("Crossfire",listOf(Plate(-1.85,1.1,-.62,1.7,.90),Plate(1.85,1.1,.62,1.7,.90)),listOf(0,1)),
        Profile("Crown fountain",listOf(Plate(-2.3,1.0,-.33,1.35,.91),Plate(0.0,1.2,0.0,1.25,.86),Plate(2.3,1.0,.33,1.35,.91)),listOf(0,1,2))
    )
    const val RADIUS=.085
    const val GRAVITY=9.81
    const val CAPACITY=256
    fun sourceY(p:Plate,h:Double)=p.y+h+RADIUS
    fun dropSpeed(h:Double)=sqrt(2*GRAVITY*h)
    fun normalBounce(vx:Double,vy:Double,p:Plate):Pair<Double,Double>{
        val nx=-sin(p.angle);val ny=cos(p.angle);val vn=vx*nx+vy*ny
        if(vn>=0)return vx to vy
        return (vx-(1+p.bounce)*vn*nx) to (vy-(1+p.bounce)*vn*ny)
    }
}
data class FountainFrame(val variant:Int,val heightIndex:Int,val count:Int,val impacts:Long,val apex:Float,val packed:FloatArray){
    init{require(variant in FountainDesign.profiles.indices&&heightIndex in FountainDesign.heights.indices&&count in 0..FountainDesign.CAPACITY&&packed.size==count*3)}
    val height get()=FountainDesign.heights[heightIndex]
}
class MarbleFountain:Scene<FountainFrame>{
    override val descriptor=SceneDescriptor("marble-fountain","Marble Fountain",1)
    private data class Ball(var x:Double,var y:Double,var vx:Double,var vy:Double,val color:Float,var age:Double=0.0)
    private val balls=ArrayList<Ball>(FountainDesign.CAPACITY)
    private var random=kotlin.random.Random(0)
    private var sourceClock=0.0;private var serial=0
    private var impacts=0L;private var apex=0.0
    var variant=0
        set(value){require(value in FountainDesign.profiles.indices);field=value}
    var heightIndex=2
        set(value){require(value in FountainDesign.heights.indices);field=value}
    override fun reset(seed:Long){balls.clear();random=kotlin.random.Random(seed);sourceClock=0.0;serial=0;impacts=0;apex=0.0}
    private fun emit(){
        if(balls.size>=FountainDesign.CAPACITY)return
        val p=FountainDesign.profiles[variant]
        val plate=p.plates[p.sources[serial%p.sources.size]]
        balls.add(Ball(plate.x+(random.nextDouble()-.5)*.24,FountainDesign.sourceY(plate,FountainDesign.heights[heightIndex]),(random.nextDouble()-.5)*.12,0.0,((serial*37)%101)/100f))
        serial++
    }
    override fun step(tick:Long,dtSeconds:Double){
        val dt=dtSeconds.coerceIn(0.0,.025)
        sourceClock+=dt
        while(sourceClock>=.058){emit();sourceClock-=.058}
        val design=FountainDesign.profiles[variant];val r=FountainDesign.RADIUS
        var i=0
        while(i<balls.size){
            val b=balls[i];b.age+=dt
            val x0=b.x;val y0=b.y
            b.vy-=FountainDesign.GRAVITY*dt
            val x1=x0+b.vx*dt;val y1=y0+b.vy*dt
            var best=2.0;var hit:FountainDesign.Plate?=null
            for(p in design.plates){
                val nx=-sin(p.angle);val ny=cos(p.angle)
                val d0=(x0-p.x)*nx+(y0-p.y)*ny-r
                val d1=(x1-p.x)*nx+(y1-p.y)*ny-r
                if(d0>=0&&d1<0&&b.vx*nx+b.vy*ny<0){
                    val t=d0/(d0-d1)
                    val x=x0+(x1-x0)*t;val y=y0+(y1-y0)*t
                    val along=(x-p.x)*cos(p.angle)+(y-p.y)*sin(p.angle)
                    if(abs(along)<=p.length*.5+r*.25&&t<best){best=t;hit=p}
                }
            }
            if(hit!=null){
                val p=hit;val nx=-sin(p.angle);val ny=cos(p.angle)
                val velocity=FountainDesign.normalBounce(b.vx,b.vy,p)
                b.vx=velocity.first*.995;b.vy=velocity.second*.995
                b.x=x0+(x1-x0)*best+nx*.0001+b.vx*dt*(1-best)
                b.y=y0+(y1-y0)*best+ny*.0001+b.vy*dt*(1-best)
                impacts++
                apex=max(apex,b.y+max(0.0,b.vy).pow(2)/(2*FountainDesign.GRAVITY))
            }else{b.x=x1;b.y=y1}
            if(b.y<r){
                b.y=r
                if(b.vy< -1.0){b.vy=-b.vy*.38;b.vx*=.72}else{b.vy=0.0;b.vx*=.92}
            }
            if(b.x< -4.05+r||b.x>4.05-r){b.x=b.x.coerceIn(-4.05+r,4.05-r);b.vx=-b.vx*.48}
            if(b.age>8.5||(b.age>1.5&&b.y<=r+.002&&abs(b.vx)<.12&&abs(b.vy)<.12)){balls.removeAt(i)}else i++
        }
    }
    override fun snapshot():FountainFrame{
        val data=FloatArray(balls.size*3)
        for((i,b) in balls.withIndex()){data[i*3]=b.x.toFloat();data[i*3+1]=b.y.toFloat();data[i*3+2]=b.color}
        return FountainFrame(variant,heightIndex,balls.size,impacts,apex.toFloat(),data)
    }
    override fun close(){balls.clear()}
}
