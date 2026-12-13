package com.techwadh.engine
import kotlin.math.*

/** Original timing game. Downward coordinate is positive; render converts to world Y. */
object StackDesign {
    const val SEGMENTS=12
    const val SPACE=.29
    const val THICK=.23
    const val RADIUS=.205
    const val TRACK=1.18
    const val INNER=.53
    const val OUTER=1.72
    const val MAX_DEBRIS=216
    const val POWER_TIME=2.5
    const val CHARGE=18
    val lengths=listOf(60,100,160,240,360)
    val names=listOf("Aurora · aligned bands","Prism · spiral gates","Pulse · alternating rotation","Vortex · counter-rotating layers","Gauntlet · narrow windows")
    fun count(parameter:Int,level:Int)=min(480,lengths[parameter]+(level-1).coerceIn(0,20)*4)
    fun rotation(v:Int,index:Int,theta:Double):Double {
        val offset=when(v){0->floor(index/9.0)*.81;1->index*.095;2->floor(index/7.0)*1.15;3->floor(index/5.0)*.53;else->floor(index/4.0)*.91}
        return (if(v==3&&index/12%2==1)-theta else theta)+offset
    }
    fun hazard(v:Int,index:Int,level:Int,segment:Int):Boolean{
        val start=((index/(if(v==4)6 else 12))+level*3)%SEGMENTS
        val n=(when(v){0->3;1->3;2->4;3->4;else->5}+(level-1)/4).coerceAtMost(7)
        return (segment-start+SEGMENTS)%SEGMENTS<n
    }
    fun segment(angle:Double):Int {
        val u=((angle%(2*PI))+2*PI)%(2*PI)
        return floor(u/(2*PI/SEGMENTS)).toInt().coerceIn(0,SEGMENTS-1)
    }
    fun unsafe(v:Int,index:Int,level:Int,theta:Double):Boolean{
        val local=PI/2-rotation(v,index,theta)
        val margin=asin(RADIUS/TRACK)*.75
        return listOf(local-margin,local,local+margin).any{hazard(v,index,level,segment(it))}
    }
    fun omega(v:Int,time:Double,level:Int):Double {
        val base=.95+(v*.10)+min(12,level-1)*.028
        return if(v==2)base*(.55+.45*cos(time*.65))+.35 else base
    }
}
/** Fragment: x, world downward position, z, yaw, tumble, segment material fraction, hazard flag. */
data class StackFrame(val variant:Int,val parameter:Int,val level:Int,val total:Int,val cleared:Int,
    val score:Int,val angle:Double,val depth:Double,val camera:Double,val velocity:Double,
    val charge:Double,val power:Double,val status:Int,val automatic:Boolean,val smashing:Boolean,
    val time:Double,val bounceAge:Double,val debris:FloatArray,val events:LongArray){
    init {require(variant in 0..4&&parameter in 0..4&&level>=1&&total in 1..480&&cleared in 0..total)
        require(status in 0..2&&debris.size%7==0&&debris.size<=StackDesign.MAX_DEBRIS*7&&events.size==6)}
    val label get()= "Level "+level+" · "+score+" pts · "+cleared+"/"+total+(if(status==1)" · Retry" else if(status==2)" · Complete" else if(power>0)" · FIRE" else "")
}
class StackSmash:Scene<StackFrame>{
    override val descriptor=SceneDescriptor("stack-smash","Stack Smash",1)
    var variant=0
    var parameter=2
    private var level=1
    private var total=160
    private var cleared=0
    private var score=0
    private var angle=0.0
    private var depth=-StackDesign.RADIUS-.22
    private var camera=0.0
    private var velocity=0.0
    private var charge=0.0
    private var power=0.0
    private var status=0 // 0 playing, 1 failed, 2 completed
    private var held=false
    private var automatic=false
    private var smashing=false
    private var time=0.0
    private var bounceAge=9.0
    private var lastBreak=-10.0
    private var finishTime=0.0
    private var random=kotlin.random.Random(0)
    private val events=LongArray(6) // bounce, smash, activate, warning, fail, complete
    private data class Piece(var x:Double,var y:Double,var z:Double,var vx:Double,var vy:Double,var vz:Double,
        var yaw:Double,var tilt:Double,val spin:Double,val color:Float,val hazard:Boolean,var age:Double=0.0)
    private val pieces=ArrayList<Piece>(StackDesign.MAX_DEBRIS)
    override fun reset(seed:Long){level=1;score=0;events.fill(0);random=kotlin.random.Random(seed);startLevel()}
    private fun startLevel(){
        total=StackDesign.count(parameter,level);cleared=0;angle=0.0;depth=-StackDesign.RADIUS-.22;camera=0.0
        velocity=0.0;charge=0.0;power=0.0;status=0;held=false;smashing=false;time=0.0;lastBreak=-10.0
        bounceAge=9.0;finishTime=0.0;pieces.clear()
    }
    fun auto(value:Boolean){automatic=value;held=false}
    fun input(down:Boolean){
        if(down&&!held&&!automatic&&status!=0){if(status==2){level++}else score=0;startLevel();held=true;return}
        held=down
    }
    private fun breakLayer(){
        val idx=cleared;val rot=StackDesign.rotation(variant,idx,angle)
        val fraction=idx.toFloat()/total
        repeat(StackDesign.SEGMENTS){s->
            if(pieces.size>=StackDesign.MAX_DEBRIS)pieces.removeAt(0)
            val a=rot+(s+.5)*2*PI/StackDesign.SEGMENTS
            val kick=2.0+random.nextDouble()*3.3
            pieces.add(Piece(cos(a)*1.12,idx*StackDesign.SPACE+.10,sin(a)*1.12,
                cos(a)*kick,-2.2-random.nextDouble()*4,sin(a)*kick,a,0.0,(random.nextDouble()-.5)*11,fraction,
                StackDesign.hazard(variant,idx,level,s)))
        }
        cleared++;score+=if(power>0)2 else 1;events[1]++;lastBreak=time
        if(power<=0){
            charge+=1
            if(charge>=StackDesign.CHARGE){charge=0.0;power=StackDesign.POWER_TIME;events[2]++}
        }
    }
    override fun step(tick:Long,dtSeconds:Double){
        var left=dtSeconds.coerceIn(0.0,.04)
        while(left>1e-9){val dt=min(left,1.0/120);advance(dt);left-=dt}
    }
    private fun advance(dt:Double){
        time+=dt;bounceAge+=dt
        for(i in pieces.indices.reversed()){
            val p=pieces[i];p.age+=dt;p.vy+=12*dt;p.x+=p.vx*dt;p.y+=p.vy*dt;p.z+=p.vz*dt;p.yaw+=p.spin*.65*dt;p.tilt+=p.spin*dt
            if(p.age>1.05||hypot(p.x,p.z)>8)pieces.removeAt(i)
        }
        if(status!=0){
            finishTime+=dt
            if(automatic&&finishTime>1.8){if(status==2)level++ else score=0;startLevel()}
            return
        }
        val old=power;power=(power-dt).coerceAtLeast(0.0)
        if(old>.40&&power<=.40&&power>0)events[3]++
        if(power<=0&&time-lastBreak>.65)charge=(charge-dt*7).coerceAtLeast(0.0)
        angle=(angle+StackDesign.omega(variant,time,level)*dt)%(2*PI)
        val contact=cleared*StackDesign.SPACE-StackDesign.RADIUS
        // Auto uses the same collision rules, releases before a hazardous landing.
        val safe=cleared==total||!StackDesign.unsafe(variant,cleared,level,angle)
        smashing=power>0||if(automatic)safe else held
        if(smashing)velocity=max(velocity+35*dt,if(power>0)14.0 else 6.5)
        else {
            if(velocity>4.2)velocity=4.2
            velocity+=18*dt
        }
        val next=depth+velocity*dt
        if(velocity>0&&next>=contact){
            depth=contact
            if(cleared==total){status=2;velocity=0.0;power=0.0;events[5]++;smashing=false}
            else if(smashing){
                if(power>0||safe){breakLayer();depth=min(next,cleared*StackDesign.SPACE-StackDesign.RADIUS-.0001);velocity=if(power>0)14.0 else 6.5}
                else {status=1;velocity=0.0;events[4]++;smashing=false}
            }else{velocity=-4.4;bounceAge=0.0;events[0]++}
        }else depth=next
        val target=cleared*StackDesign.SPACE
        camera+=(target-camera)*(1-exp(-dt*13))
    }
    override fun snapshot():StackFrame{
        val data=FloatArray(pieces.size*7)
        for((i,p) in pieces.withIndex()){val k=i*7;data[k]=p.x.toFloat();data[k+1]=p.y.toFloat();data[k+2]=p.z.toFloat();data[k+3]=p.yaw.toFloat();data[k+4]=p.tilt.toFloat();data[k+5]=p.color;data[k+6]=if(p.hazard)1f else 0f}
        return StackFrame(variant,parameter,level,total,cleared,score,angle,depth,camera,velocity,charge,power,status,automatic,smashing,time,bounceAge,data,events.copyOf())
    }
    override fun close(){pieces.clear()}
}
