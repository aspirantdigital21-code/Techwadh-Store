package com.techwadh.engine

import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.Locale
import kotlin.math.*

/** Illustrative characteristic diameters, not measured fruit specimens.
 * Shape and anatomy families drive independent procedural geometry/materials. */
data class FruitSpec(val name:String,val meters:Double,val x:Double,val y:Double,val z:Double,
    val shape:Int,val anatomy:Int,val peel:Int,val flesh:Int,val accent:Int,val tissue:String)
object FruitCatalog {
    val all=listOf(
        FruitSpec("Orange",.08,1.0,.96,1.0,0,0,0xe99016,0xffb844,0xffe7ae,"Juice vesicles"),
        FruitSpec("Apple",.085,1.0,.92,1.0,1,1,0xc63228,0xffe9b8,0x764828,"Apple parenchyma"),
        FruitSpec("Banana",.20,.43,1.0,.38,2,2,0xe9c33e,0xffedb5,0x8c693b,"Banana starch tissue"),
        FruitSpec("Watermelon",.28,1.0,.84,.88,0,3,0x367c35,0xee4657,0x203225,"Melon flesh cells"),
        FruitSpec("Mango",.13,.75,1.0,.62,3,4,0xe89c28,0xffb62e,0xd8ae74,"Mango mesocarp"),
        FruitSpec("Pineapple",.17,.79,1.0,.79,4,5,0xb78a28,0xffd34d,0x66522a,"Pineapple fibrous tissue"),
        FruitSpec("Strawberry",.045,.83,1.0,.83,5,6,0xe23843,0xff8e82,0xffd894,"Strawberry receptacle"),
        FruitSpec("Kiwi",.065,.79,1.0,.79,0,7,0x886135,0x79bc40,0x17261c,"Kiwi radial flesh"),
        FruitSpec("Pear",.11,.74,1.0,.74,6,1,0x9eae45,0xffefbd,0x744b25,"Pear parenchyma"),
        FruitSpec("Peach",.075,1.0,.94,1.0,1,4,0xe88a5e,0xffbd76,0x8f472a,"Peach mesocarp"),
        FruitSpec("Lemon",.075,.79,1.0,.79,7,0,0xe6d327,0xffe77d,0xfff4c0,"Lemon juice vesicles"),
        FruitSpec("Lime",.055,.9,1.0,.9,7,0,0x548b26,0xb9dc63,0xe7f2ac,"Lime juice vesicles"),
        FruitSpec("Pomegranate",.10,1.0,.95,1.0,8,8,0xa92d43,0xb62242,0xf8c6a2,"Pomegranate arils"),
        FruitSpec("Dragon fruit",.13,.72,1.0,.72,9,9,0xd84486,0xf5e8d9,0x252530,"Dragon fruit pulp"),
        FruitSpec("Papaya",.23,.57,1.0,.57,3,10,0xe7a138,0xff873b,0x332d24,"Papaya flesh cells"),
        FruitSpec("Guava",.075,1.0,.94,.94,0,9,0x91a64d,0xf3a096,0xe8cf94,"Guava pulp tissue"),
        FruitSpec("Grape",.022,.83,1.0,.83,0,6,0x6c3c8c,0xbda8bc,0x56334b,"Grape mesocarp"),
        FruitSpec("Coconut",.16,.92,1.0,.92,10,11,0x84542d,0xf2e3c3,0x503222,"Coconut endosperm"),
        FruitSpec("Cherry",.025,1.0,.92,1.0,1,4,0x981c39,0xd23c50,0xc79c68,"Cherry mesocarp"),
        FruitSpec("Avocado",.12,.76,1.0,.76,6,4,0x3e642f,0xb8cc69,0x996137,"Avocado mesocarp")
    )
}
data class OdysseyDesign(val fruit:Int=0,val mode:Int=0,val division:Int=0,val target:Int=3,
    val size:Int=1,val camera:Int=0,val tool:Int=0,val compare:Int=1,val theme:Int=0,
    val sound:Int=0,val effects:Int=1){
    companion object{
        val titles=listOf("Fruit","Journey mode","Subdivision","Target scale","Starting size","Camera","Cutting tool","Comparison","Studio theme","Sound","Effects")
        val choices=listOf(FruitCatalog.all.map{it.name},
            listOf("Automatic","Manual cut","Free explorer","Reverse journey","Continuous rounds"),
            listOf("Half volume (2×)","Third volume (3×)","Quarter volume (4×)","Eighth volume (8×)"),
            listOf("Micrometer","Nanometer","Femtometer","Planck threshold","Abstract 10^-60 m"),
            listOf("Half size","Typical size","Double size","Five times size"),
            listOf("Studio tracking","Orbit","Close-up","Front view"),
            listOf("Steel blade","Luminous plane","Abstract split"),
            listOf("Off","Scientific comparisons"),listOf("Natural studio","Midnight","Custom studio"),
            listOf("Material cuts","Soft tones","Off"),listOf("Off","On"))
        val factors=doubleArrayOf(2.0,3.0,4.0,8.0)
        val targetLogs=doubleArrayOf(-6.0,-9.0,-15.0,log10(1.616255e-35),-60.0)
        val sizes=doubleArrayOf(.5,1.0,2.0,5.0)
        val rates=doubleArrayOf(.75,1.5,3.0,6.0,12.0)
        private val limit=choices.fold(1L){a,b->a*b.size}
        fun valid(v:Int)=v>=0&&v.toLong()<limit
        fun decode(v:Int):OdysseyDesign{
            require(valid(v));var k=v
            val a=IntArray(choices.size){i->val x=k%choices[i].size;k/=choices[i].size;x}
            return OdysseyDesign(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9],a[10])
        }
    }
    fun values()=intArrayOf(fruit,mode,division,target,size,camera,tool,compare,theme,sound,effects)
    init{require(values().withIndex().all{(i,v)->v in choices[i].indices})}
    fun encode():Int{var n=0L;var s=1L;for((i,v) in values().withIndex()){n+=v*s;s*=choices[i].size};return n.toInt()}
    fun option(i:Int,v:Int):OdysseyDesign{require(i in choices.indices&&v in choices[i].indices);val a=values();a[i]=v;var n=0L;var s=1L;for((j,q) in a.withIndex()){n+=q*s;s*=choices[j].size};return decode(n.toInt())}
    val spec get()=FruitCatalog.all[fruit]
    val startLog get()=log10(spec.meters*sizes[size])
    val stepLog get()=log10(factors[division])/3.0
    val goal get()=ceil((startLog-targetLogs[target])/stepLog-1e-10).toInt().coerceAtLeast(0)
    fun logSize(cuts:Int)=startLog-cuts*stepLog
}
data class OdysseyBenchmark(val label:String,val meters:Double,val kind:Int)
object OdysseyScale{
    val comparisons=listOf(OdysseyBenchmark("Human hair",70e-6,0),OdysseyBenchmark("Red blood cell",8e-6,1),
        OdysseyBenchmark("Bacterium",2e-6,2),OdysseyBenchmark("Virus",100e-9,3),OdysseyBenchmark("DNA width",2e-9,4),
        OdysseyBenchmark("Carbon atomic scale",1.4e-10,5),OdysseyBenchmark("Proton diameter",1.68e-15,6))
    // Thresholds are illustrative visualization regimes, not literal boundaries
    // where a particular fruit turns into the displayed scientific object.
    fun stage(log:Double)=when{
        log>=log10(.018)->0
        log>=log10(3e-4)->1
        log>=log10(15e-6)->2
        log>=log10(2e-6)->3
        log>=log10(50e-9)->4
        log>=log10(1e-9)->5
        log>=log10(5e-11)->6
        log>=log10(8e-15)->7
        log>=log10(2e-16)->8
        log>=-19.0->9
        log>=-33.0->10
        else->11
    }
    fun label(d:OdysseyDesign,stage:Int)=when(stage){
        0->d.spec.name;1->d.spec.tissue;2->"Plant cell structure";3->"Cell wall layers";4->"Cellulose microfibrils"
        5->"Molecular structure";6->"Atomic electron cloud";7->"Mostly empty atomic volume";8->"Nuclear scale"
        9->"Subatomic model";10->"Unresolved deep scale";else->"Theoretical scale visualization"
    }
    fun benchmark(log:Double):OdysseyBenchmark?=comparisons.minByOrNull{abs(log10(it.meters)-log)}?.takeIf{abs(log10(it.meters)-log)<=1.05}
    fun format(log:Double):String{
        val units=listOf(0 to "m",-2 to "cm",-3 to "mm",-6 to "µm",-9 to "nm",-12 to "pm",-15 to "fm")
        val u=units.firstOrNull{log>=it.first}
        return if(u!=null)String.format(Locale.US,"%.3g %s",10.0.pow(log-u.first),u.second)
        else {val e=floor(log).toInt();String.format(Locale.US,"%.3f × 10^%d m",10.0.pow(log-e),e)}
    }
}
data class OdysseyFrame(val variant:Int,val parameter:Int,val cuts:Int,val phase:Double,val direction:Int,
    val seconds:Double,val events:Long,val cue:Int,val round:Int,val finished:Boolean){
    val design get()=OdysseyDesign.decode(variant)
    val logSize get()=design.logSize(cuts)
    val stage get()=OdysseyScale.stage(logSize)
    val label get()=design.spec.name+" · "+cuts+" / "+design.goal+" cuts · "+OdysseyScale.format(logSize)
    fun write(o:DataOutputStream){o.writeInt(variant);o.writeInt(parameter);o.writeInt(cuts);o.writeDouble(phase);o.writeInt(direction);o.writeDouble(seconds);o.writeLong(events);o.writeInt(cue);o.writeInt(round);o.writeBoolean(finished)}
    companion object{
        fun read(i:DataInputStream):OdysseyFrame{
            val v=i.readInt();val p=i.readInt();require(OdysseyDesign.valid(v)&&p in OdysseyDesign.rates.indices)
            val c=i.readInt();val f=i.readDouble();val d=i.readInt();val t=i.readDouble();val e=i.readLong();val q=i.readInt();val r=i.readInt();val done=i.readBoolean()
            require(c in 0..OdysseyDesign.decode(v).goal&&f.isFinite()&&f in 0.0..1.0&&d in -1..1&&t.isFinite()&&t>=0&&e>=0&&q in 0..3&&r>=0)
            return OdysseyFrame(v,p,c,f,d,t,e,q,r,done)
        }
    }
}
class OdysseyScene:Scene<OdysseyFrame>{
    override val descriptor=SceneDescriptor("scale-odyssey","Scale Odyssey",1)
    var variant=OdysseyDesign().encode()
        set(v){require(OdysseyDesign.valid(v));if(v==field)return;val old=d;field=v;d=OdysseyDesign.decode(v)
            if(old.fruit!=d.fruit||old.mode!=d.mode||old.division!=d.division||old.target!=d.target||old.size!=d.size)reset(0)}
    var parameter=2
        set(v){require(v in OdysseyDesign.rates.indices);field=v}
    private var d=OdysseyDesign()
    private var cuts=0;private var phase=0.0;private var dir=0;private var seconds=0.0;private var events=0L
    private var cue=0;private var round=0;private var finished=false;private var hold=0.0
    override fun reset(seed:Long){d=OdysseyDesign.decode(variant);cuts=if(d.mode==3)d.goal else 0;phase=0.0;dir=0;seconds=0.0;events=0;cue=0;round=0;finished=false;hold=0.0}
    fun seek(value:Int){cuts=value.coerceIn(0,d.goal);phase=0.0;dir=0;finished=false;hold=0.0}
    fun request(direction:Int){if(dir==0&&direction in listOf(-1,1)&&cuts+direction in 0..d.goal){dir=direction;phase=0.0;finished=false;hold=0.0}}
    override fun step(tick:Long,dtSeconds:Double){
        val dt=dtSeconds.coerceIn(0.0,.05);seconds+=dt
        if(finished){if(d.mode==4){hold+=dt;if(hold>=.8){cuts=0;phase=0.0;dir=0;finished=false;hold=0.0;round=if(round==Int.MAX_VALUE)0 else round+1}};return}
        if(dir==0){
            val next=when(d.mode){0,4->1;3->-1;else->0}
            if(next==0)return
            if(cuts+next !in 0..d.goal){finished=true;return}
            dir=next
        }
        phase+=dt*OdysseyDesign.rates[parameter]
        if(phase>=1.0){
            val oldStage=OdysseyScale.stage(d.logSize(cuts));cuts+=dir;phase=0.0;dir=0;events++
            val newStage=OdysseyScale.stage(d.logSize(cuts))
            cue=if(cuts==d.goal||cuts==0)3 else if(oldStage!=newStage)2 else if(newStage>=5)1 else 0
            if((d.mode in listOf(0,4)&&cuts==d.goal)||(d.mode==3&&cuts==0))finished=true
        }
    }
    override fun snapshot()=OdysseyFrame(variant,parameter,cuts,phase,dir,seconds,events,cue,round,finished)
    override fun close()=Unit
}
/** Original event synthesis, no reference audio. */
object OdysseyAudio{
    const val RATE=24000
    fun duration(k:Int)=if(k%4>=2).32 else .085
    fun sample(t:Double,k:Int):Int{
        if(t<0||t>=duration(k))return 0
        val e=k%4;val soft=k/4==1;val f=doubleArrayOf(250.0,620.0,780.0,390.0)[e]
        val env=min(1.0,t/.003)*exp(-t*(if(e>=2)10.0 else 52.0))*min(1.0,(duration(k)-t)/.008)
        val n=(( (t*RATE).toInt()*1664525+1013904223) ushr 16)/32767.5-1.0
        val wave=sin(2*PI*f*t)+.28*sin(2*PI*f*1.5*t)+(if(soft||e>=2)0.0 else .35*n*exp(-t*32))
        return (wave*env*16000).toInt().coerceIn(-30000,30000)
    }
    fun pcm(k:Int)=ShortArray((duration(k)*RATE).toInt()){sample(it.toDouble()/RATE,k).toShort()}
}
