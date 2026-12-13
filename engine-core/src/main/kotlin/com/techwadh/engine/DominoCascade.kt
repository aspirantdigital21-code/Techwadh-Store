package com.techwadh.engine

import kotlin.math.*

/** Independent options encoded in the existing design integer for persistence,
 * recording and export. No dependency on other concepts' movement logic. */
data class DominoDesign(val path:Int=0,val model:Int=0,val camera:Int=0,val mode:Int=0,
    val direction:Int=0,val scale:Int=2,val gap:Int=1,val palette:Int=0){
    init{require(path in paths.indices&&model in models.indices&&camera in cameras.indices&&mode in modes.indices&&direction in 0..1&&scale in scales.indices&&gap in gaps.indices&&palette in 0..1)}
    fun encode()=1000+path+5*(model+6*(camera+4*(mode+2*(direction+2*(scale+5*(gap+3*palette))))))
    companion object{
        val paths=listOf("Golden sweep","Ribbon wave","Open crescent","Double arc","Scale runway")
        val models=listOf("Aurora smartphone","Domino tile","Gold ingot","Glass slab","Faceted crystal","Metal plate")
        val cameras=listOf("Cinematic tracking","Macro tracking","Orbit","Overview")
        val modes=listOf("Cinematic loop","Gravity hinge cascade")
        val directions=listOf("Small to large","Large to small")
        val scales=listOf("9% growth","12% growth","15% growth","19% growth","23% growth")
        val growth=doubleArrayOf(1.09,1.12,1.15,1.19,1.23)
        val legacyScales=listOf("4×","8×","20×","40×","80×")
        val gaps=listOf("Close","Balanced","Wide")
        val palettes=listOf("Spectrum","Studio colors")
        val counts=listOf(32,48,64,96,144)
        private const val SIZE=5*6*4*2*2*5*3*2
        fun valid(n:Int)=n in 0..4||n in 1000 until 1000+SIZE
        fun decode(n:Int):DominoDesign{
            require(valid(n));if(n<5)return DominoDesign(path=n)
            var k=n-1000
            fun take(b:Int):Int{val q=k%b;k/=b;return q}
            return DominoDesign(take(5),take(6),take(4),take(2),take(2),take(5),take(3),take(2))
        }
    }
}
data class DominoFrame(val variant:Int,val parameter:Int,val seconds:Double,val impacts:Long,val tone:Int,val version:Int=1){
    init{require(DominoDesign.valid(variant)&&parameter in 0..4&&seconds.isFinite()&&seconds>=0&&impacts>=0&&tone in 0..4&&version in 1..2)}
    val design get()=DominoDesign.decode(variant)
    val label get()=DominoDesign.counts[parameter].toString()+" objects · "+(if(version==1||design.mode==1)DominoDesign.legacyScales[design.scale] else DominoDesign.scales[design.scale])+" · "+impacts+" contacts"
}
data class DominoPiece(val x:Double,val z:Double,val size:Double,val yaw:Double)
data class DominoPose(val piece:DominoPiece,val angle:Double,val colorIndex:Int=-1)
data class DominoView(val focus:RailVec,val eye:RailVec,val span:Double)

/** Finite scale gradient, pivoted model poses. Cinematic mode is periodic and
 * gravity mode integrates an ideal hinged body until it contacts its neighbor.
 * It does not pretend to solve free rigid-body collisions. */
class DominoLayout(val design:DominoDesign,val count:Int,val revision:Int=1){
    val ratio=doubleArrayOf(4.0,8.0,20.0,40.0,80.0)[design.scale]
    val spacing=doubleArrayOf(.48,.62,.74)[design.gap]
    val pieces:List<DominoPiece>
    private val order=IntArray(count){if(design.direction==0)it else count-1-it}
    private val starts=DoubleArray(count)
    private val falls=DoubleArray(count)
    private val contactTimes=DoubleArray(count)
    val pass:Double
    val period:Double
    private val tiltLimit=min(1.42,acos((doubleArrayOf(.085,.14,.23,.12,.21,.065)[design.model]*1.15/spacing).coerceIn(.05,.95)))
    init{
        // Integrate from small to large with arc-length increments proportional
        // to local height. Curvature stays bounded relative to object width.
        var x=0.0;var z=0.0;var yaw=0.0
        val p=ArrayList<DominoPiece>(count)
        for(i in 0 until count){
            val u=i.toDouble()/(count-1)
            val s=1.25*ratio.pow(u-1)
            val heading=when(design.path){
                0->if(revision==1)i*.22 else u*PI*1.35
                1->.90*sin(u*PI*4)
                2->u*PI*1.68
                3->1.70*sin(u*PI*2)
                else->.14*sin(u*PI*2)
            }
            if(i>0){val prev=p.last();val dist=spacing*(prev.size+s)*.5
                val h=(yaw+heading)*.5;x+=sin(h)*dist;z+=cos(h)*dist}
            p.add(DominoPiece(x,z,s,heading+if(revision==2)PI else 0.0));yaw=heading
        }
        pieces=p
        var t=.45
        for(k in order.indices){
            val i=order[k];val s=pieces[i].size
            val next=pieces[order[min(k+1,count-1)]].size
            val d=if(k<count-1)hypot(pieces[order[k+1]].x-pieces[i].x,pieces[order[k+1]].z-pieces[i].z)else spacing*s
            val theta=asin(((d-.055*next)/s).coerceIn(.18,.94))
            // Numerical ideal thin rod pivot under gravity: theta''=3g sin(theta)/(2L).
            val fall=gravityTime(s,tiltLimit)
            val contact=gravityTime(s,theta)
            val lag=if(design.mode==0) .072+ .038*sqrt(s/1.25) else contact
            starts[k]=t;falls[k]=if(design.mode==0) .32+.18*sqrt(s/1.25) else fall
            contactTimes[k]=t+if(design.mode==0)falls[k]*.58 else contact
            t+=lag
        }
        pass=max(t,starts.indices.maxOf{starts[it]+falls[it]})+.45
        period=if(design.mode==0)2*pass else pass+.8
    }
    private fun gravityTime(length:Double,target:Double):Double{
        var a=.10;var w=.45;var t=0.0;val dt=1.0/480
        while(a<target&&t<3.0){w+=1.5*9.81/length*sin(a)*dt;a+=w*dt;t+=dt}
        return t
    }
    private fun gravityAngle(length:Double,elapsed:Double):Double{
        if(elapsed<=0)return 0.0
        var a=.10;var w=.45;var t=0.0;val dt=1.0/240
        while(t<elapsed&&a<tiltLimit){val h=min(dt,elapsed-t);w+=1.5*9.81/length*sin(a)*h;a+=w*h;t+=h}
        return min(tiltLimit,a)
    }
    private fun smooth(x:Double):Double{val u=x.coerceIn(0.0,1.0);return u*u*(3-2*u)}
    fun local(seconds:Double)=seconds%period
    private fun travel(seconds:Double):Double{val t=local(seconds);return if(design.mode==0&&t>pass)2*pass-t else min(t,pass)}
    fun poses(seconds:Double):List<DominoPose>{
        val t=travel(seconds)
        val result=ArrayList<DominoPose>(count)
        // Return in stable physical index order regardless of cascade direction.
        for(i in pieces.indices){
            val k=if(design.direction==0)i else count-1-i
            val elapsed=t-starts[k]
            val a=if(design.mode==0)tiltLimit*smooth(elapsed/falls[k])
                else if(elapsed>=falls[k])tiltLimit else gravityAngle(pieces[i].size,elapsed)
            result.add(DominoPose(pieces[i],a*(if((design.direction==0)==(revision==1))1 else -1)))
        }
        return result
    }
    fun contacts(seconds:Double):Pair<Long,Int>{
        val cycle=floor(seconds/period).toLong();val t=local(seconds)
        var n=0
        // Count actual contact times, which need not be strictly sorted with scale.
        var latest=-1;var last=-1.0
        for(k in contactTimes.indices)if(t>=contactTimes[k]){n++;if(contactTimes[k]>last){last=contactTimes[k];latest=k}}
        val i=if(latest<0)order[0] else order[latest]
        val tone=(4.0*(1.0-i.toDouble()/(count-1))).roundToInt().coerceIn(0,4)
        return (cycle*count+n) to tone
    }
    fun view(seconds:Double):DominoView{
        val t=travel(seconds)
        var k=0
        while(k+1<count&&starts[k+1]<=t)k++
        val f=if(k+1<count)smooth((t-starts[k])/(starts[k+1]-starts[k])) else 0.0
        val a=pieces[order[k]];val b=pieces[order[min(k+1,count-1)]]
        val x=a.x+(b.x-a.x)*f;val z=a.z+(b.z-a.z)*f;val s=a.size+(b.size-a.size)*f
        val center=RailVec(x,s*.34,z)
        val minX=pieces.minOf{it.x-it.size};val maxX=pieces.maxOf{it.x+it.size}
        val minZ=pieces.minOf{it.z-it.size};val maxZ=pieces.maxOf{it.z+it.size}
        val span=hypot(maxX-minX,maxZ-minZ)
        val overview=RailVec((minX+maxX)*.5,.15,(minZ+maxZ)*.5)
        val phase=2*PI*local(seconds)/period
        if(design.camera==3)return DominoView(overview,overview+RailVec(sin(phase)*span*.72,span*.95,cos(phase)*span*.72),span*1.16)
        if(design.camera==2)return DominoView(overview,overview+RailVec(sin(phase)*span*.88,span*.56,cos(phase)*span*.88),span*1.14)
        val wide=if(design.camera==0)(.5+.5*cos(phase)).pow(5) else 0.0
        val target=center*(1-wide)+overview*wide
        val zoom=max(s*(if(design.camera==0)7.4 else 4.7),.12)*(1-wide)+span*1.10*wide
        val heading=if(revision==2)-2.45 else a.yaw+(b.yaw-a.yaw)*f+.83
        val dir=RailVec(sin(heading),0.0,cos(heading))
        return DominoView(target,target+dir*(zoom*.94)+RailVec(0.0,zoom*.67,0.0),zoom)
    }
}
class DominoCascade:Scene<DominoFrame>{
    override val descriptor=SceneDescriptor("domino-cascade","Infinite Domino Cascade",1)
    var variant=DominoDesign().encode()
        set(value){require(DominoDesign.valid(value));field=value;rebuild()}
    var parameter=2
        set(value){require(value in 0..4);field=value;rebuild()}
    private var time=0.0
    private var layout=DominoLayout(DominoDesign.decode(variant),DominoDesign.counts[parameter],2)
    private var journey=DominoJourney(DominoDesign.decode(variant),DominoDesign.counts[parameter])
    private fun rebuild(){layout=DominoLayout(DominoDesign.decode(variant),DominoDesign.counts[parameter],2);journey=DominoJourney(DominoDesign.decode(variant),DominoDesign.counts[parameter]);time=0.0}
    override fun reset(seed:Long){time=0.0}
    override fun step(tick:Long,dtSeconds:Double){time+=dtSeconds.coerceIn(0.0,.05)}
    override fun snapshot():DominoFrame{val (n,t)=if(DominoDesign.decode(variant).mode==0)journey.contacts(time) else layout.contacts(time);return DominoFrame(variant,parameter,time,n,t,2)}
    override fun close()=Unit
}
object DominoAudio{
    const val RATE=24000
    const val DURATION=.12
    fun sample(t:Double,tone:Int):Int{
        if(t<0||t>=DURATION)return 0
        val f=180.0*1.55.pow(tone.coerceIn(0,4))
        val env=min(1.0,t/.0018)*exp(-t*(25+tone*5))
        val i=(t*RATE).toInt();val n=((i*1664525+1013904223) ushr 16)/32767.5-1.0
        return ((.58*sin(2*PI*f*t)+.23*sin(2*PI*f*2.37*t)+.15*n*exp(-t*90))*env*28000).toInt()
    }
    fun duration(version:Int)=if(version==2).46 else DURATION
    fun sample(t:Double,tone:Int,version:Int):Int{
        if(version==1)return sample(t,tone)
        if(t<0||t>=.46)return 0
        val f=240.0*1.24.pow(tone.coerceIn(0,4))
        val env=min(1.0,t/.004)*exp(-t*7.8)*min(1.0,(.46-t)/.025)
        val click=sample(t,tone)*.36+sample(t-.105,(tone+1).coerceAtMost(4))*.18
        val resonance=(sin(2*PI*f*t)*.45+sin(2*PI*f*2.03*t)*.16)*env*12500
        return (click+resonance).toInt().coerceIn(-28000,28000)
    }
    fun pcm(tone:Int,version:Int=1)=ShortArray((RATE*duration(version)).toInt()){sample(it.toDouble()/RATE,tone,version).toShort()}
}
