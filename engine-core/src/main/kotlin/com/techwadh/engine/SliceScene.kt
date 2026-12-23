package com.techwadh.engine

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.*

data class SliceMaterial(val name:String,val group:Int,val shape:Int,val peel:Int,val flesh:Int,val accent:Int,val audio:Int)
object SliceCatalog {
    val items=listOf(
        SliceMaterial("Watermelon",1,0,0x24683a,0xef5267,0xf9e4a7,0),
        SliceMaterial("Kiwi",1,0,0x88633e,0x91d44c,0xf5e9af,0),
        SliceMaterial("Orange",1,0,0xf48b24,0xffb83f,0xffebbb,0),
        SliceMaterial("Dragon fruit",1,0,0xe13b88,0xfff3df,0x34273b,0),
        SliceMaterial("Purple onion",1,1,0x9c457c,0xe4a8d9,0xfff3ec,1),
        SliceMaterial("Strawberry",1,2,0xd83e49,0xff777e,0xffe2b3,0),
        SliceMaterial("Rainbow jelly",2,3,0x986bf0,0xf76fa9,0x69e6cc,2),
        SliceMaterial("Lavender soap",2,3,0xa68ce7,0xe5d9ff,0xffffff,1),
        SliceMaterial("Kinetic sand",2,3,0xdfa66e,0xf5cb8b,0xa85b49,1),
        SliceMaterial("Chocolate wafer",3,3,0x623a2b,0xa97850,0xf5d098,3),
        SliceMaterial("Rainbow cake",3,3,0xf2dfcd,0xf78baf,0x7acbe4,1),
        SliceMaterial("Mint candy",3,0,0x32b8aa,0xe2fff0,0x29a394,3),
        SliceMaterial("Amethyst core",4,4,0x64548c,0xb987ef,0xe7d7ff,3),
        SliceMaterial("Alien fruit",4,1,0x387e8f,0xb1ee71,0xf9a7ef,2),
        SliceMaterial("Nebula prism",4,4,0x364c98,0x6dd9f1,0xe69aff,3),
        SliceMaterial("Layered sphere",5,0,0x477ac8,0xf4b76b,0x5dd4b7,3),
        SliceMaterial("Geometry cube",5,3,0x3c5eaf,0x90b6f9,0xffd479,3),
        SliceMaterial("Hexagonal core",5,4,0x417b6e,0x84e3cf,0xfaf4a3,3),
        SliceMaterial("Steel blocker",0,3,0x677581,0x8997a3,0xe2e7eb,4))
    val collections=listOf("Mixed universe","Fruit and vegetables","Soft materials","Sweets","Fantasy cores","Geometry")
    const val blocker=18
    const val spacing=3.6
    const val half=1.05
    const val slices=6
    fun material(index:Long,collection:Int):Int {
        if(index>=0&&index%11L==10L)return blocker
        val pool=if(collection==0)18 else 3
        if(collection==1)return ((index*5L+index/6)%6).toInt().coerceAtLeast(0)
        val start=when(collection){2->6;3->9;4->12;5->15;else->0}
        return start+Math.floorMod(index*5L+index/7,pool.toLong()).toInt()
    }
    fun boundary(j:Int)=-half+j*(2*half/slices)
    fun cutDistance(index:Long,j:Int)=index*spacing+1.8+boundary(j)
    fun speed(score:Long,rate:Int)=.92+rate*.22+2.55*(1-exp(-score/8500.0))
}
data class SliceFrame(val seconds:Double,val travel:Double,val score:Long,val cuts:Long,val dodges:Long,val events:Long,val cue:Int,val collection:Int,val rate:Int,val index:Long,val cut:Int,val speed:Double){
    val combo get()=min(12L,1+cuts/20).toInt()
    val level get()=1+cuts/45
    val label get()="Score $score · $cuts cuts · ×$combo"
    fun write(o:DataOutputStream){o.writeDouble(seconds);o.writeDouble(travel);o.writeLong(score);o.writeLong(cuts);o.writeLong(dodges);o.writeLong(events);o.writeInt(cue);o.writeInt(collection);o.writeInt(rate);o.writeLong(index);o.writeInt(cut);o.writeDouble(speed)}
    companion object{
        fun read(i:DataInputStream):SliceFrame{
            val f=SliceFrame(i.readDouble(),i.readDouble(),i.readLong(),i.readLong(),i.readLong(),i.readLong(),i.readInt(),i.readInt(),i.readInt(),i.readLong(),i.readInt(),i.readDouble())
            require(f.seconds.isFinite()&&f.seconds>=0&&f.travel.isFinite()&&f.travel>=0&&f.speed.isFinite()&&f.speed>0&&f.collection in 0..5&&f.rate in 0..4&&f.cut in 1..5&&f.index>=0&&f.score>=0&&f.cuts>=0&&f.dodges>=0&&f.events>=0&&f.cue in 0..4)
            return f
        }
    }
}
class SliceScene:Scene<SliceFrame>{
    override val descriptor=SceneDescriptor("slice-forge","SliceForge Infinity",1)
    private var time=0.0;private var travel=0.0;private var score=0L;private var cuts=0L;private var dodges=0L;private var events=0L
    private var index=0L;private var cut=1;private var cue=0;private var speed=1.36
    var collection=0
        set(v){require(v in 0..5);field=v}
    var rate=2
        set(v){require(v in 0..4);field=v}
    override fun reset(seed:Long){time=0.0;travel=0.0;score=0;cuts=0;dodges=0;events=0;index=0;cut=1;cue=0;speed=SliceCatalog.speed(0,rate)}
    override fun step(tick:Long,dtSeconds:Double){
        val dt=dtSeconds.coerceIn(0.0,.25);time+=dt
        speed+=(SliceCatalog.speed(score,rate)-speed)*(1-exp(-dt*2))
        travel+=speed*dt
        while(true){
            val mat=SliceCatalog.material(index,collection)
            val block=mat==SliceCatalog.blocker
            val at=if(block)index*SliceCatalog.spacing+1.8 else SliceCatalog.cutDistance(index,cut)
            if(travel<at)break
            cue=SliceCatalog.items[mat].audio;events++
            if(block){dodges++;score+=15;index++;cut=1}
            else{cuts++;score+=10*min(12L,1+cuts/20);if(cut==5){index++;cut=1}else cut++}
        }
    }
    override fun snapshot()=SliceFrame(time,travel,score,cuts,dodges,events,cue,collection,rate,index,cut,speed)
    override fun close()=Unit
}
/** Closed slab mesh: the exact same axial profile is used on both sides of
 * every cut. Cap normals are independent from the peel. 7 floats per vertex. */
object SliceGeometry{
    fun radius(shape:Int,z:Double):Double {
        val t=(z/SliceCatalog.half).coerceIn(-1.0,1.0)
        return when(shape){0->sqrt(max(.006,1-t*t));1->sqrt(max(.008,1-t*t))*(.92+.13*t);2->sqrt(max(.008,1-t*t))*(.79+.24*t);3->.86+.08*(1-abs(t));else->.83+.13*(1-abs(t))}
    }
    fun mesh(shape:Int,slab:Int,segments:Int=32):FloatArray{
        require(shape in 0..4&&slab in 0..5&&segments>=12)
        val out=ArrayList<Float>()
        val a=SliceCatalog.boundary(slab);val b=SliceCatalog.boundary(slab+1)
        fun p(z:Double,k:Int):DoubleArray{
            val t=2*PI*k/segments;val c=cos(t);val s=sin(t)
            val rr=radius(shape,z)
            val poly=if(shape==4)cos(PI/6)/cos((t+PI/6)%(PI/3)-PI/6)else 1.0
            val x=if(shape==3)sign(c)*abs(c).pow(.32)else c*poly
            val y=if(shape==3)sign(s)*abs(s).pow(.32)else s*poly
            return doubleArrayOf(x*rr,y*rr,z)
        }
        fun vertex(v:DoubleArray,n:DoubleArray,face:Float){for(q in v)out.add(q.toFloat());for(q in n)out.add(q.toFloat());out.add(face)}
        fun side(v:DoubleArray,k:Int){
            val t=2*PI*k/segments
            val slope=(radius(shape,v[2]+.001)-radius(shape,v[2]-.001))/.002
            val len=sqrt(1+slope*slope)
            vertex(v,doubleArrayOf(cos(t)/len,sin(t)/len,-slope/len),0f)
        }
        for(j in 0 until 4){
            val lo=a+(b-a)*j/4;val hi=a+(b-a)*(j+1)/4
            for(k in 0 until segments){val p0=p(lo,k);val p1=p(lo,k+1);val p2=p(hi,k+1);val p3=p(hi,k)
                side(p0,k);side(p1,k+1);side(p2,k+1);side(p0,k);side(p2,k+1);side(p3,k)}
        }
        for(z in listOf(a,b)){
            val n=doubleArrayOf(0.0,0.0,if(z==a)-1.0 else 1.0)
            for(k in 0 until segments){vertex(doubleArrayOf(0.0,0.0,z),n,1f);vertex(p(z,k),n,1f);vertex(p(z,k+1),n,1f)}
        }
        return out.toFloatArray()
    }
}
object SliceAudio{
    const val RATE=24000
    fun duration(kind:Int)=if(kind==4).105 else .13
    fun sample(t:Double,kind:Int):Int{
        if(t<0||t>=duration(kind))return 0
        val k=kind.coerceIn(0,4);val u=(t*RATE).toInt()
        val noise=(((u*1664525+1013904223) ushr 16)/32767.5-1)
        val env=min(1.0,t/.002)*exp(-t*(if(k==2)22 else 45))
        val f=when(k){0->180.0;1->310.0;2->95.0;3->720.0;else->390.0}
        val signal=sin(2*PI*f*t)+.32*sin(2*PI*f*2.19*t)
        return ((signal*(if(k==2).8 else .55)+noise*(if(k==3).65 else .42))*env*15000).toInt().coerceIn(-28000,28000)
    }
    fun pcm(kind:Int)=ShortArray((RATE*duration(kind)).toInt()){sample(it.toDouble()/RATE,kind).toShort()}
}
