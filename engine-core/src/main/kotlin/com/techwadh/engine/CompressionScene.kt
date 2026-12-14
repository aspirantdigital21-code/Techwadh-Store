package com.techwadh.engine

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.*
import kotlin.random.Random

/** Version-1 option encoding; all options are independent and fit in a signed Int. */
data class CompressionDesign(val mode:Int=0,val material:Int=0,val progression:Int=0,
    val factor:Int=1,val speed:Int=1,val ceiling:Int=1,val size:Int=1,val balls:Int=0,
    val damage:Int=0,val particles:Int=2,val trail:Int=2,val audio:Int=0,val gravity:Int=0,
    val restart:Int=0,val palette:Int=0,val shape:Int=0){
    companion object {
        val titles=listOf("Mode","Material","Strength law","Growth factor / custom start","Ball speed","Ceiling speed","Ball radius","Ball count","Base damage / custom step","Particle density","Trail length","Sound","Gravity","After completion","Palette","Ball silhouette")
        val choices=listOf(
            listOf("Compression","Pure collision","Multi-ball","Power evolution","Infinite rounds"),
            listOf("Neon Spectrum","Crystal Glass","Molten Energy","Cyber Plasma","Minimal Premium","Metallic Aurora"),
            listOf("Exponential","Doubling","Fibonacci","Linear","Custom arithmetic"),
            listOf("2","3","4","5"),listOf("Slow","Normal","Fast","Extreme"),
            listOf("Slow","Normal","Fast","Extreme"),listOf("Tiny","Small","Medium","Large"),
            listOf("1","2","4","8"),listOf("1","3","10","100"),listOf("Off","Low","High","Ultra"),
            listOf("Off","Short","Long","Extra long"),listOf("Crystal chimes","Analog pulses","Arcade clicks","Deep impacts"),
            listOf("Off","Light","Strong"),listOf("Finish","Auto restart"),
            listOf("Spectrum","Custom colors"),listOf("Sphere","Diamond","Hexagon"))
        val counts=intArrayOf(5,8,11,16,24)
        val speeds=doubleArrayOf(.72,1.15,1.8,2.8)
        val ceilingSpeeds=doubleArrayOf(.065,.14,.24,.36)
        val radii=doubleArrayOf(.012,.018,.025,.034)
        val ballCounts=intArrayOf(1,2,4,8)
        val damageValues=longArrayOf(1,3,10,100)
        val trailCounts=intArrayOf(0,5,10,16)
        val particleCounts=intArrayOf(0,36,110,220)
        val gravities=doubleArrayOf(0.0,.8,2.4)
        const val MAX_HEALTH=1_000_000_000_000_000L
        private val limit=choices.fold(1L){a,b->a*b.size}
        fun valid(v:Int)=v>=0&&v.toLong()<limit
        fun decode(v:Int):CompressionDesign {
            require(valid(v));var k=v
            val p=IntArray(choices.size){i->val q=k%choices[i].size;k/=choices[i].size;q}
            return CompressionDesign(p[0],p[1],p[2],p[3],p[4],p[5],p[6],p[7],p[8],p[9],p[10],p[11],p[12],p[13],p[14],p[15])
        }
        fun multiply(a:Long,b:Long):Long=if(a>MAX_HEALTH/b)MAX_HEALTH else a*b
    }
    fun values()=intArrayOf(mode,material,progression,factor,speed,ceiling,size,balls,damage,particles,trail,audio,gravity,restart,palette,shape)
    init {require(values().withIndex().all{(i,v)->v in choices[i].indices})}
    fun encode():Int {var n=0L;var scale=1L;for((i,v) in values().withIndex()){n+=scale*v;scale*=choices[i].size};return n.toInt()}
    fun option(i:Int,v:Int):CompressionDesign {require(i in choices.indices&&v in choices[i].indices);val a=values();a[i]=v;var n=0L;var scale=1L;for((j,q) in a.withIndex()){n+=scale*q;scale*=choices[j].size};return decode(n.toInt())}
    val radius get()=radii[size]
    val count get()=if(mode==2)max(4,ballCounts[balls]) else ballCounts[balls]
    val movingCeiling get()=mode==0||mode==2||mode==4
    fun strengths(n:Int,round:Int=0):LongArray {
        require(n in 1..24)
        val out=LongArray(n)
        for(i in out.indices){
            val a=when(progression){
                0,1->{val b=if(progression==1)2L else (factor+2).toLong();if(i==0)b else multiply(out[i-1],b)}
                2->if(i==0)1L else if(i==1)2L else min(MAX_HEALTH,out[i-1]+out[i-2])
                3->10L*(i+1)
                else->(factor+2).toLong()+damageValues[damage]*i
            };out[i]=a
        }
        if(mode==4&&round>0)for(i in out.indices)out[i]=multiply(out[i],min(1000,round+1).toLong())
        return out
    }
}
data class CompressionBurst(val x:Float,val y:Float,val layer:Int,val age:Float,val seed:Int)
data class CompressionFrame(val variant:Int,val parameter:Int,val round:Int,val cleared:Int,val ceiling:Float,
    val seconds:Double,val hits:Long,val breaks:Long,val cue:Int,val finished:Boolean,
    val health:LongArray,val balls:FloatArray,val trail:FloatArray,val bursts:List<CompressionBurst>){
    val design get()=CompressionDesign.decode(variant)
    val label get()=if(finished)"Chamber cleared" else "Round "+(round+1)+" · "+cleared+"/"+health.size+" layers · "+hits+" contacts"
    fun write(o:DataOutputStream){
        o.writeInt(variant);o.writeInt(parameter);o.writeInt(round);o.writeInt(cleared);o.writeFloat(ceiling)
        o.writeDouble(seconds);o.writeLong(hits);o.writeLong(breaks);o.writeInt(cue);o.writeBoolean(finished)
        for(v in health)o.writeLong(v)
        for(v in balls)o.writeFloat(v)
        for(v in trail)o.writeFloat(v)
        o.writeInt(bursts.size);for(b in bursts){o.writeFloat(b.x);o.writeFloat(b.y);o.writeInt(b.layer);o.writeFloat(b.age);o.writeInt(b.seed)}
    }
    companion object {
        fun read(i:DataInputStream):CompressionFrame{
            val v=i.readInt();val p=i.readInt();require(CompressionDesign.valid(v)&&p in CompressionDesign.counts.indices)
            val d=CompressionDesign.decode(v);val n=CompressionDesign.counts[p]
            val round=i.readInt();val clear=i.readInt();val top=i.readFloat();val time=i.readDouble()
            val hits=i.readLong();val breaks=i.readLong();val cue=i.readInt();val done=i.readBoolean()
            require(round>=0&&clear in 0..n&&top.isFinite()&&time.isFinite()&&time>=0&&hits>=0&&breaks>=0&&cue in 0..3)
            val health=LongArray(n){i.readLong().also{require(it in 0..CompressionDesign.MAX_HEALTH)}}
            val balls=FloatArray(d.count*2){i.readFloat().also{require(it.isFinite())}}
            val trail=FloatArray(d.count*CompressionDesign.trailCounts[d.trail]*2){i.readFloat().also{require(it.isFinite())}}
            val count=i.readInt();require(count in 0..CompressionScene.MAX_BURSTS)
            val bursts=List(count){CompressionBurst(i.readFloat(),i.readFloat(),i.readInt(),i.readFloat(),i.readInt()).also{b->require(b.x.isFinite()&&b.y.isFinite()&&b.layer in 0 until n&&b.age.isFinite()&&b.age in 0f..CompressionScene.BURST_LIFE.toFloat())}}
            return CompressionFrame(v,p,round,clear,top,time,hits,breaks,cue,done,health,balls,trail,bursts)
        }
    }
}

/** Original swept-circle solver in normalized chamber coordinates, no reference timing.
 * All balls and the moving ceiling advance to the earliest contact/clearance event.
 * Multiple balls interact with boundaries, not with each other. Gravity is kick-drift
 * integrated in <=1/240s substeps; collision time within each drift is continuous. */
class CompressionScene:Scene<CompressionFrame>{
    companion object {
        const val HEIGHT=1.6
        const val STACK_TOP=.62
        const val START_CEILING=.035
        const val MAX_BURSTS=5
        const val BURST_LIFE=1.05
        const val CLEARANCE=.004
        fun pitch(n:Int)=(HEIGHT-STACK_TOP)/n
        fun layerY(n:Int,i:Int)=STACK_TOP+i*pitch(n)
    }
    override val descriptor=SceneDescriptor("chromatic-compression","Chromatic Compression",1)
    var variant=CompressionDesign().encode()
        set(v){
            require(CompressionDesign.valid(v));if(field==v)return
            val next=CompressionDesign.decode(v);val old=d;field=v
            val physicsChanged=old.mode!=next.mode||old.progression!=next.progression||old.factor!=next.factor||old.speed!=next.speed||old.ceiling!=next.ceiling||old.size!=next.size||old.balls!=next.balls||old.damage!=next.damage||old.gravity!=next.gravity
            if(physicsChanged)reset(seed)else{d=next;if(old.trail!=next.trail)resetTraces()}
        }
    var parameter=2
        set(v){require(v in CompressionDesign.counts.indices);field=v;reset(seed)}
    private var seed=0L
    private var d=CompressionDesign()
    private var hp=LongArray(0)
    private var x=DoubleArray(0);private var y=DoubleArray(0);private var vx=DoubleArray(0);private var vy=DoubleArray(0)
    private var traces=FloatArray(0)
    private val effects=ArrayList<CompressionBurst>()
    private var top=START_CEILING
    private var elapsed=0.0;private var finishAge=0.0
    private var round=0;private var cleared=0
    private var hits=0L;private var breaks=0L;private var floorHits=0L;private var cue=0
    private var done=false
    init{reset(0)}
    override fun reset(seed:Long){this.seed=seed;d=CompressionDesign.decode(variant);elapsed=0.0;round=0;hits=0;breaks=0;floorHits=0;cue=0;effects.clear();startRound()}
    private fun startRound(){
        hp=d.strengths(CompressionDesign.counts[parameter],round);cleared=0;done=false;finishAge=0.0;top=START_CEILING
        val random=Random(seed xor round.toLong());val n=d.count;val r=d.radius;val v=CompressionDesign.speeds[d.speed]
        x=DoubleArray(n){i->.15+.7*(i+.5)/n};y=DoubleArray(n){i->.21+.18*(i%3)/2.0}
        vx=DoubleArray(n){i->(if(i%2==0)1 else -1)*v*(.64+random.nextDouble()*.16)}
        vy=DoubleArray(n){i->(if(i%3==1)-1 else 1)*sqrt(max(.01,v*v-vx[i]*vx[i]))}
        for(i in x.indices){x[i]=x[i].coerceIn(r,1-r);y[i]=y[i].coerceIn(top+r,STACK_TOP-r)}
        resetTraces()
    }
    private fun resetTraces(){
        val k=CompressionDesign.trailCounts[d.trail]
        traces=FloatArray(x.size*k*2){j->val i=j/(k*2);if(j%2==0)x[i].toFloat() else y[i].toFloat()}
    }
    private fun floor()=layerY(hp.size,cleared)
    private fun breakLayer(atX:Double){
        if(done)return
        hp[cleared]=0
        if(effects.size==MAX_BURSTS)effects.removeAt(0)
        effects.add(CompressionBurst(atX.toFloat(),floor().toFloat(),cleared,0f,(seed xor breaks xor (round.toLong() shl 24)).toInt()))
        cleared++;breaks++;cue=3
        if(cleared==hp.size){done=true;finishAge=0.0}
    }
    private fun damage(i:Int){
        floorHits++
        var amount=CompressionDesign.damageValues[d.damage]
        if(d.mode==3)amount=CompressionDesign.multiply(amount,1+floorHits/5)
        if(d.movingCeiling){val tight=(1.0-(floor()-top-2*d.radius)/.18).coerceIn(0.0,1.0);amount=CompressionDesign.multiply(amount,1+(tight*10).toLong())}
        val h=hp[cleared]
        if(amount>=h)breakLayer(x[i])else hp[cleared]=h-amount
    }
    private fun drift(dt:Double){
        if(done){finishAge+=dt;for(i in x.indices){y[i]=min(HEIGHT+.3,y[i]+dt*abs(vy[i]))};return}
        val r=d.radius;val move=if(d.movingCeiling)CompressionDesign.ceilingSpeeds[d.ceiling] else 0.0
        val maxV=CompressionDesign.speeds[d.speed]*2.5
        for(i in x.indices)vy[i]=(vy[i]+CompressionDesign.gravities[d.gravity]*dt).coerceIn(-maxV,maxV)
        var left=dt;var loops=0
        while(left>1e-10&&!done&&loops++<128){
            var t=left;var who=-1;var event=-1
            fun offer(q:Double,i:Int,e:Int){if(q>=-1e-8&&q<=t){t=max(0.0,q);who=i;event=e}}
            val floor=floor()
            if(move>0)offer((floor-top-2*r-CLEARANCE)/move,-1,4)
            for(i in x.indices){
                if(vx[i]<-1e-10)offer((r-x[i])/vx[i],i,0)
                if(vx[i]>1e-10)offer((1-r-x[i])/vx[i],i,0)
                if(vy[i]-move< -1e-10)offer((top+r-y[i])/(vy[i]-move),i,1)
                if(vy[i]>1e-10)offer((floor-r-y[i])/vy[i],i,2)
            }
            for(i in x.indices){x[i]+=vx[i]*t;y[i]+=vy[i]*t}
            top+=move*t;left-=t
            if(event<0)break
            if(event==4){
                // Geometric compression yield, independent of remaining health
                // or video timestamps. Releasing a layer opens the next gap.
                breakLayer(x.indices.minByOrNull{abs(y[it]-(floor-r))}?.let{x[it]}?:.5)
            }else{
                hits++;cue=event
                when(event){
                    0->{x[who]=if(vx[who]<0)r else 1-r;vx[who]=-vx[who]}
                    1->{y[who]=top+r;vy[who]=(2*move-vy[who]).coerceAtMost(maxV)}
                    2->{y[who]=floor-r;vy[who]=-abs(vy[who]);damage(who)}
                }
            }
        }
        // Guard against accumulated floating-point error; never advance an
        // unprocessed remainder through a boundary after the iteration cap.
        if(!done)for(i in x.indices){x[i]=x[i].coerceIn(r,1-r);y[i]=y[i].coerceIn(top+r,floor()-r)}
    }
    override fun step(tick:Long,dtSeconds:Double){
        val dt=dtSeconds.coerceIn(0.0,.05);if(dt==0.0)return
        elapsed+=dt
        for(i in effects.indices)effects[i]=effects[i].copy(age=effects[i].age+dt.toFloat())
        effects.removeAll{it.age>=BURST_LIFE}
        val n=ceil(dt*240).toInt().coerceAtLeast(1);repeat(n){drift(dt/n)}
        if(done&&(d.mode==4||d.restart==1)&&finishAge>=.65){
            round=if(round==Int.MAX_VALUE-1)0 else round+1;startRound()
        }
        val k=CompressionDesign.trailCounts[d.trail]
        if(k>0)for(i in x.indices){val base=i*k*2;for(j in 0 until (k-1)*2)traces[base+j]=traces[base+j+2];traces[base+(k-1)*2]=x[i].toFloat();traces[base+(k-1)*2+1]=y[i].toFloat()}
    }
    override fun snapshot()=CompressionFrame(variant,parameter,round,cleared,top.toFloat(),elapsed,hits,breaks,cue,done,hp.copyOf(),FloatArray(x.size*2){i->if(i%2==0)x[i/2].toFloat() else y[i/2].toFloat()},traces.copyOf(),effects.toList())
    override fun close()=Unit
}

/** Original short per-contact cues; same synthesis used in live and export. */
object CompressionAudio {
    const val RATE=24000
    fun duration(kind:Int)=if(kind%4==3).38 else .075
    fun sample(t:Double,kind:Int):Int {
        if(t<0||t>=duration(kind))return 0
        val style=kind/4;val event=kind%4;val breakage=event==3
        val f=(if(breakage)115.0 else doubleArrayOf(440.0,587.33,783.99)[event])*doubleArrayOf(1.0,.72,1.35,.5)[style]
        val env=min(1.0,t/.003)*exp(-t*(if(breakage)9.0 else 48.0))*min(1.0,(duration(kind)-t)/.008)
        val q=(t*RATE).toInt();val noise=((q*1664525+1013904223) ushr 16)/32767.5-1.0
        val tone=when(style){0->sin(2*PI*f*t)+.26*sin(2*PI*f*2.41*t);1->sin(2*PI*f*t)+.32*sin(2*PI*f*t*1.5);2->.65*sin(2*PI*f*t)+.45*noise;else->sin(2*PI*f*t)+.35*sin(2*PI*f*t*.5)}
        return ((tone*.65+if(breakage)noise*.25*exp(-t*22) else 0.0)*env*(if(breakage)27500 else 18500)).toInt().coerceIn(-30000,30000)
    }
    fun pcm(kind:Int)=ShortArray((RATE*duration(kind)).toInt()){sample(it.toDouble()/RATE,kind).toShort()}
}
