package com.techwadh.engine

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.*

data class SliceMaterial(val name:String,val group:Int,val shape:Int,val peel:Int,val flesh:Int,val accent:Int,val audio:Int,val profile:Int=0)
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
    val expandedItems=items+listOf(
        SliceMaterial("Apple",1,0,0xb93630,0xf6e5b0,0x79522e,0,2),
        SliceMaterial("Green apple",1,0,0x88ac35,0xe7e9b2,0x74522c,0,2),
        SliceMaterial("Banana",1,0,0xe8c52d,0xfff1bd,0x97764b,0,3),
        SliceMaterial("Mango",1,0,0xe7a12c,0xffc344,0x9a6b37,0,4),
        SliceMaterial("Muskmelon",1,0,0xbba66e,0xffb46c,0xf4dfaa,0,5),
        SliceMaterial("Sweet lime",1,0,0x98b33c,0xd9e69a,0xfaf3d3,0,6),
        SliceMaterial("Lemon",1,0,0xebd23d,0xffe67a,0xfff6cd,0,7),
        SliceMaterial("Pineapple",1,0,0xb69b36,0xffdf69,0xe8c279,0,8),
        SliceMaterial("Papaya",1,0,0x95a53b,0xf99042,0x382b26,0,9),
        SliceMaterial("Guava",1,0,0x8cad45,0xf0bda5,0xf2e4a0,0,2),
        SliceMaterial("Pomegranate",1,0,0xa72c43,0xbd234e,0xf7d6a8,0,2),
        SliceMaterial("Coconut",1,0,0x805638,0xfff9e9,0x623f28,0,1),
        SliceMaterial("Sapodilla",1,0,0xa27c4c,0xc69b60,0x392c25,0,9),
        SliceMaterial("Pear",1,0,0xa4bc54,0xf4eac4,0x845c34,0,9),
        SliceMaterial("Peach",1,0,0xe99071,0xffcd86,0x9b4a32,0,2),
        SliceMaterial("Plum",1,0,0x67416c,0xe6b564,0x955a33,0,1),
        SliceMaterial("Apricot",1,0,0xe9a34d,0xffcb73,0xa15c34,0,1),
        SliceMaterial("Avocado",1,0,0x3b6339,0xd8df81,0xa77b43,0,9),
        SliceMaterial("Lychee",1,0,0xc85558,0xf8f2df,0x6c3e30,0,1),
        SliceMaterial("Rambutan",1,0,0xbf3642,0xf7f4de,0x783f30,0,10),
        SliceMaterial("Mangosteen",1,0,0x62365c,0xf9f1dc,0xd9bdb2,0,1),
        SliceMaterial("Star fruit",1,0,0xd6bd39,0xf3db78,0xa38031,0,11),
        SliceMaterial("Passion fruit",1,0,0x794569,0xedbd38,0x362920,0,1),
        SliceMaterial("Fig",1,0,0x70405a,0xe89998,0xf1d8aa,0,9),
        SliceMaterial("Persimmon",1,0,0xe8832e,0xf5a74e,0xa86233,0,2),
        SliceMaterial("Custard apple",1,0,0x849a57,0xf5edcf,0x463829,0,10),
        SliceMaterial("Jackfruit",1,0,0x98a447,0xefd065,0xe9b785,0,8),
        SliceMaterial("White onion",6,0,0xd4c5a6,0xfff5e2,0xe2d4ba,1,12),
        SliceMaterial("Potato",6,0,0xae8956,0xead8a2,0xc7a974,1,4),
        SliceMaterial("Sweet potato",6,0,0xa9604c,0xf3aa64,0xc87d44,1,13),
        SliceMaterial("Tomato",6,0,0xcf4435,0xf16a55,0xf9d58a,1,2),
        SliceMaterial("Carrot",6,0,0xe9802d,0xf69b44,0xffd185,1,13),
        SliceMaterial("Cucumber",6,0,0x377c45,0xc5dda4,0xe8edc7,1,14),
        SliceMaterial("Beetroot",6,0,0x762741,0x9b345c,0xe492a9,1,1),
        SliceMaterial("Radish",6,0,0xc84460,0xf9f3eb,0xeec2cb,1,13),
        SliceMaterial("Cabbage",6,0,0x8baf5c,0xdeebac,0xf5f1d3,1,10),
        SliceMaterial("Red cabbage",6,0,0x743f89,0xad78b1,0xeee0ee,1,10),
        SliceMaterial("Cauliflower",6,0,0xe1d7af,0xfff1d5,0xa1b66f,1,10),
        SliceMaterial("Broccoli",6,0,0x3c7140,0x92b965,0xbed597,1,10),
        SliceMaterial("Capsicum",6,0,0xdd6037,0xf59c43,0xf7dfb6,1,15),
        SliceMaterial("Brinjal",6,0,0x56366a,0xe9dfc7,0xa9b47b,1,9),
        SliceMaterial("Pumpkin",6,0,0xe59432,0xf5b34b,0xf8e0a3,1,10),
        SliceMaterial("Bottle gourd",6,0,0x87a969,0xe1e6bd,0xf8efce,1,9),
        SliceMaterial("Ridge gourd",6,0,0x699149,0xd7e4b2,0xf1e9c5,1,11),
        SliceMaterial("Bitter gourd",6,0,0x5d8e3d,0xc7d997,0xefebbe,1,8),
        SliceMaterial("Zucchini",6,0,0x416d3a,0xe3e8b1,0xf4edcb,1,14),
        SliceMaterial("Mushroom",6,0,0xb39175,0xf1e4ca,0xc4a38e,1,16),
        SliceMaterial("Corn",6,0,0xe2b83c,0xf8d966,0xf8ebbf,1,8),
        SliceMaterial("Ginger",6,0,0xbc956a,0xe8cd8d,0xf5dfa3,1,10),
        SliceMaterial("Garlic",6,0,0xe0d3b9,0xfff2df,0xc3ad96,1,12),
        SliceMaterial("Dark chocolate",3,3,0x493026,0x684335,0xbc9271,3,17),
        SliceMaterial("Milk chocolate",3,3,0x805135,0xae7951,0xe9bc83,3,17),
        SliceMaterial("White chocolate",3,3,0xe8d8b2,0xfff2cd,0xc3a77d,3,17),
        SliceMaterial("Layered wafer",3,3,0xb98a51,0xead19c,0x815635,3,17),
        SliceMaterial("Sponge cake",3,3,0xc78f51,0xf3d897,0xb88b60,3,17),
        SliceMaterial("Cheesecake",3,3,0xe5cba1,0xfff0d0,0xa87447,3,17),
        SliceMaterial("Swiss roll",3,0,0xb37b4d,0xf0ce9f,0xda7090,3,14),
        SliceMaterial("Brownie",3,3,0x56362d,0x805442,0xba8b62,3,17),
        SliceMaterial("Marshmallow",3,3,0xe8a9c0,0xfff0ed,0xf5c7d8,3,17),
        SliceMaterial("Caramel candy",3,0,0xb97a3c,0xe6ac61,0xfff0bf,3,1),
        SliceMaterial("Gummy candy",3,0,0xcf5960,0xec927a,0xf6c4ae,3,1),
        SliceMaterial("Ice cream block",3,3,0xe8b7a7,0xfff0d3,0xbc8ec3,3,17),
        SliceMaterial("Doughnut",3,0,0xc18a52,0xf0cc91,0xf4a4bb,3,1),
        SliceMaterial("Layered pastry",3,3,0xc88b4e,0xf2d8a6,0xe2a277,3,17),
        SliceMaterial("Clear jelly",2,3,0x79b8bb,0xbae8dc,0xeef8dd,2,17),
        SliceMaterial("Marble soap",2,3,0xd8bac6,0xeee1d8,0x9c8fb8,2,17),
        SliceMaterial("Wet sand",2,3,0xb38d61,0xc7a479,0x8d6c4b,2,17),
        SliceMaterial("Clay",2,3,0xa97661,0xc7977c,0xe3b59c,2,17),
        SliceMaterial("Modelling dough",2,3,0x68a6b9,0x96ced1,0xedce89,2,17),
        SliceMaterial("Memory foam",2,3,0xceb89c,0xe9d5b7,0xb89c83,2,17),
        SliceMaterial("Sponge",2,3,0xc8b54b,0xe9d66e,0xa38b3e,2,17),
        SliceMaterial("Slime",2,0,0x82bb68,0xb3e59c,0xe2f7b5,2,1),
        SliceMaterial("Wax",2,0,0xe3c79a,0xf4e1b9,0xb9a378,2,14),
        SliceMaterial("Rubber",2,3,0x575d66,0x8a9299,0xb9bfc4,2,17),
        SliceMaterial("Silicone",2,3,0xa3a5bf,0xd4d5e3,0xe8e3ee,2,17),
        SliceMaterial("Wood",7,0,0x95633c,0xc59a68,0x80502e,3,14),
        SliceMaterial("Bamboo",7,0,0x769144,0xc6cc91,0xe4dfa7,3,14),
        SliceMaterial("Cork",7,0,0xab8558,0xcfaa79,0x926a42,3,14),
        SliceMaterial("Chalk",7,0,0xdedacf,0xf5f1e8,0xb9b7b0,3,14),
        SliceMaterial("Ice",7,3,0x8ebbcf,0xccebf4,0xeffbff,3,17),
        SliceMaterial("Snow",7,3,0xd6e5ec,0xf8fcff,0xb5cfde,3,17),
        SliceMaterial("Limestone",7,3,0xaaa69a,0xd5d0bf,0x918d83,3,17),
        SliceMaterial("Sandstone",7,3,0xc39a75,0xe3bc93,0xa67d60,3,17),
        SliceMaterial("Obsidian",7,4,0x393543,0x645768,0x9b8a9e,3,18),
        SliceMaterial("Quartz",7,4,0xa6b4c1,0xe0e8ed,0xbacad9,3,18),
        SliceMaterial("Agate",7,4,0x997d9e,0xd0aac4,0xeee0c8,3,18),
        SliceMaterial("Geode",7,4,0x666978,0xb7a0e6,0xeee4ff,3,18),
        SliceMaterial("Galaxy core",4,0,0x323e76,0x9678d6,0xa7d8fa,3,1),
        SliceMaterial("Lava crystal",4,4,0x7e3e3b,0xee793a,0xffd56a,3,18),
        SliceMaterial("Frozen crystal",4,4,0x587ca5,0xa9e1f3,0xeffcff,3,18),
        SliceMaterial("Alien egg",4,0,0x487b74,0xa9d88a,0xe3b4e7,3,9),
        SliceMaterial("Mini planet",4,0,0x47689a,0xb78f68,0xf1d7a1,3,1),
        SliceMaterial("Rainbow core",4,0,0x6b67a9,0xe7a7d6,0x8dd8d5,3,1),
        SliceMaterial("Energy orb",4,0,0x326ea1,0x8de8df,0xf5fbc9,3,1),
        SliceMaterial("Cosmic fruit",4,0,0x68418d,0xd498e6,0x9de7d4,3,10),
        SliceMaterial("Meteorite",4,4,0x595260,0xa38ba4,0xefb879,3,18),
        SliceMaterial("Cylinder",5,0,0x516ba6,0x9fb6e4,0xf2d59a,3,14),
        SliceMaterial("Cone",5,0,0xa26e53,0xe1b584,0xf9dca6,3,13),
        SliceMaterial("Pyramid",5,0,0x7664a5,0xb9a3dc,0xe8cbaa,3,13),
        SliceMaterial("Torus",5,0,0x408c87,0x9bd8cd,0xe5d394,3,1),
        SliceMaterial("Dodecahedron",5,4,0x8f6a9f,0xcaa6df,0xe8d8f5,3,18),
        SliceMaterial("Icosahedron",5,4,0x467a9d,0x9ac8e4,0xf2dbad,3,18),
        SliceMaterial("Multilayer core",5,0,0xae626d,0xedb6ad,0xa8d8c8,3,1)
    )
    val collections=listOf("Mixed universe","Fruits","Soft materials","Sweets","Fantasy cores","Geometry","Vegetables","Natural materials")
    private val pools=collections.indices.map{c->expandedItems.indices.filter{it!=blocker&&(c==0||expandedItems[it].group==c)}}
    fun material(index:Long,collection:Int,expanded:Boolean):Int=if(!expanded)material(index,collection) else if(index%11L==10L)blocker else pools[collection][Math.floorMod(index-index/11,pools[collection].size.toLong()).toInt()]
    fun item(id:Int)=expandedItems[id]
    fun tool(id:Int):Int=when(item(id).group){1->if(item(id).profile==8)2 else if(item(id).name in listOf("Watermelon","Coconut","Jackfruit"))1 else 0;6->if(id%2==0)0 else 1;2->if(id%2==0)3 else 4;3->if(id%2==0)2 else 3;7->5;4->6;5->4;else->0}
    val tools=listOf("Chef knife","Cleaver","Serrated knife","Wire slicer","Rotary disc","Saw wheel","Energy cutter")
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
data class SliceFrame(val seconds:Double,val travel:Double,val score:Long,val cuts:Long,val dodges:Long,val events:Long,val cue:Int,val collection:Int,val rate:Int,val index:Long,val cut:Int,val speed:Double,val expanded:Boolean=false){
    val combo get()=min(12L,1+cuts/20).toInt()
    val level get()=1+cuts/45
    val label get()="Score $score · $cuts cuts · ×$combo"
    fun write(o:DataOutputStream){o.writeDouble(seconds);o.writeDouble(travel);o.writeLong(score);o.writeLong(cuts);o.writeLong(dodges);o.writeLong(events);o.writeInt(cue);o.writeInt(collection);o.writeInt(rate);o.writeLong(index);o.writeInt(cut);o.writeDouble(speed)}
    companion object{
        fun readExpanded(i:DataInputStream)=read(i,true)
        fun read(i:DataInputStream,expanded:Boolean=false):SliceFrame{
            val f=SliceFrame(i.readDouble(),i.readDouble(),i.readLong(),i.readLong(),i.readLong(),i.readLong(),i.readInt(),i.readInt(),i.readInt(),i.readLong(),i.readInt(),i.readDouble(),expanded)
            require(f.seconds.isFinite()&&f.seconds>=0&&f.travel.isFinite()&&f.travel>=0&&f.speed.isFinite()&&f.speed>0&&f.collection in 0..(if(expanded)7 else 5)&&f.rate in 0..4&&f.cut in 1..5&&f.index>=0&&f.score>=0&&f.cuts>=0&&f.dodges>=0&&f.events>=0&&f.cue in 0..4)
            return f
        }
    }
}
class SliceScene(private val expanded:Boolean=false):Scene<SliceFrame>{
    override val descriptor=SceneDescriptor("slice-forge","SliceForge Infinity",1)
    private var time=0.0;private var travel=0.0;private var score=0L;private var cuts=0L;private var dodges=0L;private var events=0L
    private var index=0L;private var cut=1;private var cue=0;private var speed=1.36
    var collection=0
        set(v){require(v in 0..(if(expanded)7 else 5));field=v}
    var rate=2
        set(v){require(v in 0..4);field=v}
    override fun reset(seed:Long){time=0.0;travel=0.0;score=0;cuts=0;dodges=0;events=0;index=0;cut=1;cue=0;speed=SliceCatalog.speed(0,rate)}
    override fun step(tick:Long,dtSeconds:Double){
        val dt=dtSeconds.coerceIn(0.0,.25);time+=dt
        speed+=(SliceCatalog.speed(score,rate)-speed)*(1-exp(-dt*2))
        travel+=speed*dt
        while(true){
            val mat=SliceCatalog.material(index,collection,expanded)
            val block=mat==SliceCatalog.blocker
            val at=if(block)index*SliceCatalog.spacing+1.8 else SliceCatalog.cutDistance(index,cut)
            if(travel<at)break
            cue=SliceCatalog.item(mat).audio;events++
            if(block){dodges++;score+=15;index++;cut=1}
            else{cuts++;score+=10*min(12L,1+cuts/20);if(cut==5){index++;cut=1}else cut++}
        }
    }
    override fun snapshot()=SliceFrame(time,travel,score,cuts,dodges,events,cue,collection,rate,index,cut,speed,expanded)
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

object SliceProfiles {
    fun mesh(mat:SliceMaterial,slab:Int):FloatArray {
        val a=SliceGeometry.mesh(mat.shape,slab,24)
        if(mat.profile==0)return a
        for(i in a.indices step 7){
            val x=a[i];val y=a[i+1];val z=a[i+2];val t=z/1.05f
            val angle=atan2(y,x)
            val radial=when(mat.profile){
                2->.85f+.10f*cos(t*3f)
                3->.43f+.12f*cos(t*2f)
                4->.72f+.19f*cos(t*2f)+.07f*t
                5->.94f
                7->.76f
                8->.77f+.10f*cos(t*2f)
                9->.69f+.25f*t
                10->.85f+.09f*cos(angle*8)
                11->.75f+.16f*cos(angle*5)
                12->.88f+.08f*cos(t*3)
                13->.52f+.35f*t
                14->.65f+.22f*abs(t)
                15->.74f+.12f*cos(angle*4)
                16->.62f+.28f*t
                else->.92f
            }
            a[i]=x*radial
            a[i+1]=y*radial+(if(mat.profile==3).38f*(t*t-.5f) else 0f)
            a[i+2]=z
        }
        for(i in a.indices step 21){
            val ux=a[i+7]-a[i];val uy=a[i+8]-a[i+1];val uz=a[i+9]-a[i+2]
            val vx=a[i+14]-a[i];val vy=a[i+15]-a[i+1];val vz=a[i+16]-a[i+2]
            var nx=uy*vz-uz*vy;var ny=uz*vx-ux*vz;var nz=ux*vy-uy*vx
            val len=sqrt(nx*nx+ny*ny+nz*nz)
            if(len>1e-7f){val sign=if(nx*a[i+3]+ny*a[i+4]+nz*a[i+5]<0f)-1f else 1f;nx*=sign/len;ny*=sign/len;nz*=sign/len;for(j in 0..2){a[i+j*7+3]=nx;a[i+j*7+4]=ny;a[i+j*7+5]=nz}}
        }
        return a
    }
}
