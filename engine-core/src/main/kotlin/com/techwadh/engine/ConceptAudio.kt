package com.techwadh.engine

import kotlin.math.*

/** Original synthesis shared by live WAV playback and deterministic offline mix. */
object ConceptAudio {
    fun rate(index:Int,impact:Boolean)=if(impact)0.85f+index.coerceIn(1,4)*0.08f else 0.8f+index.coerceIn(0,4)*0.13f
    fun marble(t:Double):Int{
        if(t<0||t>=.1)return 0
        val a=min(1.0,t/.0015)*exp(-t*47)
        val c=(sin(2*PI*1180*t)*.48+sin(2*PI*2137*t)*.24+sin(2*PI*3420*t)*.11+sin(2*PI*510*t)*.17)*a
        return (c*24500).toInt().coerceIn(-32767,32767)
    }
    fun duration(impact:Boolean)=if(impact)0.1 else 0.2
    fun sample(t:Double,impact:Boolean):Int {
        if(t<0||t>=duration(impact))return 0
        val a=min(1.0,t/0.004)*exp(-t*(if(impact)48 else 16))
        val f=if(impact)310.0 else 620.0
        return ((sin(2*PI*f*t)+0.27*sin(2*PI*f*2.41*t))*a*22000).toInt().coerceIn(-32767,32767)
    }
}
class ConceptAudioTimeline(seconds:Int,private val gain:Float){
    init{require(seconds in 1..3600&&gain in 0f..1f)}
    val sampleRate=48000
    val totalSamples=seconds*sampleRate
    private data class Cue(val start:Int,val index:Int,val impact:Boolean,val gain:Float,val marble:Boolean=false)
    private val cues=ArrayList<Cue>()
    private data class RailCue(val start:Int,val phase:Double,val rate:Double,val gain:Double)
    private val railway=ArrayList<RailCue>()
    private var railPhase=0.0
    private var lastRailRate=1.0
    private var railDistance=-1.0
    private var railSample=-1
    private val music=ArrayList<Pair<Int,Float>>()
    private data class StackCue(val start:Int,val kind:Int,val gain:Float)
    private val stackCues=ArrayList<StackCue>()
    private data class DominoCue(val start:Int,val kind:Int,val gain:Float,val version:Int)
    private val dominoCues=ArrayList<DominoCue>()
    private data class CompressionCue(val start:Int,val kind:Int,val gain:Float)
    private val compressionCues=ArrayList<CompressionCue>()
    private data class OdysseyCue(val start:Int,val kind:Int,val gain:Float)
    private val odysseyCues=ArrayList<OdysseyCue>()
    private data class TerraCue(val start:Int,val kind:Int,val gain:Float)
    private val terraCues=ArrayList<TerraCue>()
    private data class TerraMotionCue(val start:Int,val kind:Int,val phase:Double,val rate:Double,val gain:Double)
    private val terraMotion=ArrayList<TerraMotionCue>()
    private val sliceCues=ArrayList<OdysseyCue>();private var sliceEvents=-1L
    private var terraEvents=-1L;private var terraLastNs=-100_000_000L
    private var odysseyEvents=-1L;private var odysseyLastNs=-100_000_000L
    private var compressionBreaks=-1L;private var compressionLastNs=-100_000_000L
    private var dominoLastNs=-100_000_000L
    private var stackEvents:LongArray?=null
    private var stackLastNs=-100_000_000L
    private var kind=0
    private var lastNs=-85_000_000L
    private var lastDepth=-1
    private var lastHits=-1L
    private var lastRolls=-1L;private var lastFits=-1L
    private var previousNs=-1L
    var events=0
        private set
    fun observe(frame:Any,ns:Long,frameGain:Float=gain){
        require(ns>=0&&ns>=previousNs);previousNs=ns
        val next=when(frame){is SquareFrame->1;is ParticleFrame->2;is CubeFrame->3;is RailFrame->4;is FountainFrame->5;is FractalFrame->if(frame.version>=3)6 else 0;is StackFrame->7;is DominoFrame->8;is CompressionFrame->9;is OdysseyFrame->10;is TerraFrame->11;is SliceFrame->12;else->0}
        if(kind!=next){sliceEvents=-1;terraEvents=-1;odysseyEvents=-1;compressionBreaks=-1;stackEvents=null;lastDepth=-1;lastHits=-1;lastRolls=-1;lastFits=-1;kind=next}
        when(frame){
            is SliceFrame->{
                if(sliceEvents>=0&&frame.events>sliceEvents&&ns<totalSamples.toLong()*1_000_000_000L/sampleRate){events++;if(frameGain>0)sliceCues.add(OdysseyCue((ns*sampleRate/1_000_000_000L).toInt(),frame.cue,frameGain))};sliceEvents=frame.events
            }
            is TerraFrame->{
                val motion=TerraAudio.motion(frame);val start=(ns*sampleRate/1_000_000_000L).toInt();val prev=terraMotion.lastOrNull()
                val phase=if(prev!=null&&prev.kind==motion.kind)prev.phase+(start-prev.start).toDouble()/sampleRate*prev.rate else 0.0
                terraMotion.add(TerraMotionCue(start,motion.kind,phase,motion.rate,motion.gain*frameGain))
                if(terraEvents>=0&&frame.events>terraEvents&&frame.design.sound<2&&(frame.cue!=0||ns-terraLastNs>=75_000_000L)&&ns<totalSamples.toLong()*1_000_000_000L/sampleRate){
                    terraLastNs=ns;events++
                    if(frameGain>0)terraCues.add(TerraCue((ns*sampleRate/1_000_000_000L).toInt(),frame.cue,frameGain*(if(frame.design.sound==1).40f else 1f)))
                }
                terraEvents=frame.events
            }
            is OdysseyFrame->{
                if(odysseyEvents>=0&&frame.events>odysseyEvents&&frame.design.sound<2&&(frame.cue>=2||ns-odysseyLastNs>=45_000_000L)&&ns<totalSamples.toLong()*1_000_000_000L/sampleRate){
                    odysseyLastNs=ns;events++
                    if(frameGain>0)odysseyCues.add(OdysseyCue((ns*sampleRate/1_000_000_000L).toInt(),frame.design.sound*4+frame.cue,frameGain))
                }
                odysseyEvents=frame.events
            }
            is CompressionFrame->{
                val cue=if(compressionBreaks>=0&&frame.breaks>compressionBreaks)3 else if(lastHits>=0&&frame.hits>lastHits)frame.cue.coerceIn(0,2) else -1
                if(cue>=0&&(cue==3||ns-compressionLastNs>=45_000_000L)&&ns<totalSamples.toLong()*1_000_000_000L/sampleRate){
                    compressionLastNs=ns;events++
                    if(frameGain>0)compressionCues.add(CompressionCue((ns*sampleRate/1_000_000_000L).toInt(),frame.design.audio*4+cue,frameGain))
                }
                compressionBreaks=frame.breaks;lastHits=frame.hits
            }
            is DominoFrame->{
                if(lastHits>=0&&frame.impacts>lastHits&&ns-dominoLastNs>=30_000_000L){
                    dominoLastNs=ns;events++
                    if(frameGain>0)dominoCues.add(DominoCue((ns*sampleRate/1_000_000_000L).toInt(),frame.tone,frameGain,frame.version))
                }
                lastHits=frame.impacts
            }
            is StackFrame->{
                val old=stackEvents
                if(old!=null){
                    val cue=listOf(5,4,2,3,1,0).firstOrNull{frame.events[it]>old[it]}
                    if(cue!=null&&(cue!=1||ns-stackLastNs>=30_000_000L)){
                        stackLastNs=ns;events++
                        if(frameGain>0)stackCues.add(StackCue((ns*sampleRate/1_000_000_000L).toInt(),cue,frameGain))
                    }
                }
                stackEvents=frame.events
            }
            is FractalFrame->{if(frame.version>=3){if(music.isEmpty())events++;music.add((ns*sampleRate/1_000_000_000L).toInt() to frameGain)}}
            is SquareFrame->{if(lastDepth>=0&&frame.depth!=lastDepth)event(ns,frame.depth,false,frameGain);lastDepth=frame.depth}
            is ParticleFrame->{if(lastHits>=0&&frame.hits>lastHits)event(ns,(frame.hits-lastHits).coerceAtMost(4).toInt(),true,frameGain);lastHits=frame.hits}
            is FountainFrame->{if(lastHits>=0&&frame.impacts>lastHits)event(ns,frame.heightIndex.coerceIn(1,4),true,frameGain,frame.mechanical);lastHits=frame.impacts}
            is RailFrame->{
                if(!frame.upgraded){if(lastHits>=0&&frame.joints>lastHits)event(ns,2,true,frameGain)}
                else{
                    val start=(ns*sampleRate/1_000_000_000L).toInt()
                    if(railSample>=0)railPhase+=(start-railSample).toDouble()/sampleRate*lastRailRate
                    val speed=if(railSample>=0&&start>railSample&&frame.distance>=railDistance)(frame.distance-railDistance)*sampleRate/(start-railSample) else frame.velocity
                    lastRailRate=RailwayAudio.rate(speed);railSample=start;railDistance=frame.distance
                    railway.add(RailCue(start,railPhase,lastRailRate,RailwayAudio.gain(speed)*frameGain))
                    if(lastHits>=0&&frame.joints>lastHits)events++
                }
                lastHits=frame.joints
            }
            is CubeFrame->{if(lastFits>=0&&frame.fits>lastFits)event(ns,1,false,frameGain)else if(lastRolls>=0&&frame.rolls>lastRolls)event(ns,1,true,frameGain);lastRolls=frame.rolls;lastFits=frame.fits}
        }
    }
    fun event(ns:Long,index:Int,impact:Boolean,eventGain:Float=gain,marble:Boolean=false){
        require(ns>=0&&eventGain in 0f..1f)
        if(ns-lastNs<(if(marble)38_000_000L else 85_000_000L)||ns>=totalSamples.toLong()*1_000_000_000L/sampleRate)return
        lastNs=ns;events++
        if(eventGain>0f)cues.add(Cue((ns*sampleRate/1_000_000_000L).toInt(),index,impact,eventGain,marble))
    }
    /** Generates only the requested PCM block. Event list grows at <=12 cues/sec. */
    fun block(offset:Int,count:Int):ShortArray{
        require(offset>=0&&count>=0&&offset.toLong()+count<=totalSamples)
        val mix=IntArray(count)
        var lo=0;var hi=cues.size
        while(lo<hi){val m=(lo+hi)/2;if(cues[m].start<offset-sampleRate/2)lo=m+1 else hi=m}
        for(k in lo until cues.size){
            val e=cues[k];if(e.start>=offset+count)break
            val rate=ConceptAudio.rate(e.index,e.impact).toDouble()
            val end=e.start+ceil(ConceptAudio.duration(e.impact)*sampleRate/rate).toInt()
            for(i in maxOf(offset,e.start) until minOf(offset+count,end)){
                mix[i-offset]+=((if(e.marble)ConceptAudio.marble((i-e.start).toDouble()*rate/sampleRate)else ConceptAudio.sample((i-e.start).toDouble()*rate/sampleRate,e.impact))*e.gain).toInt()
            }
        }
        if(railway.isNotEmpty()){
            var a=0;var b=railway.size
            while(a<b){val m=(a+b)/2;if(railway[m].start<=offset)a=m+1 else b=m}
            var k=(a-1).coerceAtLeast(0)
            for(i in offset until offset+count){
                while(k+1<railway.size&&railway[k+1].start<=i)k++
                val q=railway[k]
                if(i>=q.start){
                    val next=railway.getOrNull(k+1)
                    val u=if(next!=null&&next.start>q.start)(i-q.start).toDouble()/(next.start-q.start) else 0.0
                    val g=q.gain+((next?.gain?:q.gain)-q.gain)*u
                    val fade=min(1.0,min(i.toDouble()/960,(totalSamples-1-i).toDouble()/960).coerceAtLeast(0.0))
                    mix[i-offset]+=(RailwayAudio.sample(q.phase+(i-q.start).toDouble()/sampleRate*q.rate)*g*fade).toInt()
                }
            }
        }
        if(music.isNotEmpty()){
            var a=0;var b=music.size
            while(a<b){val m=(a+b)/2;if(music[m].first<=offset)a=m+1 else b=m}
            var k=(a-1).coerceAtLeast(0);val start=music.first().first
            for(i in offset until offset+count){
                while(k+1<music.size&&music[k+1].first<=i)k++
                if(i>=start){
                    val fade=min(1.0,min((i-start)/960.0,(totalSamples-1-i)/1440.0)).coerceAtLeast(0.0)
                    mix[i-offset]+=(FractalAudio.sample((i-start).toDouble()/sampleRate)*music[k].second*fade).toInt()
                }
            }
        }
        var sl=0;var sh=stackCues.size
        while(sl<sh){val m=(sl+sh)/2;if(stackCues[m].start<offset-sampleRate)sl=m+1 else sh=m}
        for(k in sl until stackCues.size){val q=stackCues[k];if(q.start>=offset+count)break;val end=q.start+(StackAudio.duration(q.kind)*sampleRate).toInt();for(i in maxOf(offset,q.start) until minOf(offset+count,end))mix[i-offset]+=(StackAudio.sample((i-q.start).toDouble()/sampleRate,q.kind)*q.gain).toInt()}
        var dl=0;var dh=dominoCues.size
        while(dl<dh){val m=(dl+dh)/2;if(dominoCues[m].start<offset-sampleRate/2)dl=m+1 else dh=m}
        for(k in dl until dominoCues.size){val q=dominoCues[k];if(q.start>=offset+count)break
            val end=q.start+(DominoAudio.duration(q.version)*sampleRate).toInt()
            for(i in maxOf(offset,q.start) until minOf(offset+count,end))mix[i-offset]+=(DominoAudio.sample((i-q.start).toDouble()/sampleRate,q.kind,q.version)*q.gain).toInt()
        }
        var cl=0;var ch=compressionCues.size
        while(cl<ch){val m=(cl+ch)/2;if(compressionCues[m].start<offset-sampleRate/2)cl=m+1 else ch=m}
        for(k in cl until compressionCues.size){val q=compressionCues[k];if(q.start>=offset+count)break
            val end=q.start+(CompressionAudio.duration(q.kind)*sampleRate).toInt()
            for(i in maxOf(offset,q.start) until minOf(offset+count,end))mix[i-offset]+=(CompressionAudio.sample((i-q.start).toDouble()/sampleRate,q.kind)*q.gain).toInt()
        }
        var ol=0;var oh=odysseyCues.size
        while(ol<oh){val m=(ol+oh)/2;if(odysseyCues[m].start<offset-sampleRate/2)ol=m+1 else oh=m}
        for(k in ol until odysseyCues.size){val q=odysseyCues[k];if(q.start>=offset+count)break
            val end=q.start+(OdysseyAudio.duration(q.kind)*sampleRate).toInt()
            for(i in maxOf(offset,q.start) until minOf(offset+count,end))mix[i-offset]+=(OdysseyAudio.sample((i-q.start).toDouble()/sampleRate,q.kind)*q.gain).toInt()
        }
        var sliceLow=0;var sliceHigh=sliceCues.size
        while(sliceLow<sliceHigh){val mid=(sliceLow+sliceHigh)/2;if(sliceCues[mid].start<offset-sampleRate/2)sliceLow=mid+1 else sliceHigh=mid}
        for(k in sliceLow until sliceCues.size){val q=sliceCues[k];if(q.start>=offset+count)break;val end=q.start+(SliceAudio.duration(q.kind)*sampleRate).toInt();for(i in maxOf(offset,q.start) until minOf(offset+count,end))mix[i-offset]+=(SliceAudio.sample((i-q.start).toDouble()/sampleRate,q.kind)*q.gain).toInt()}
        if(terraMotion.isNotEmpty()){
            var a=0;var b=terraMotion.size
            while(a<b){val m=(a+b)/2;if(terraMotion[m].start<=offset)a=m+1 else b=m}
            var k=(a-1).coerceAtLeast(0)
            for(i in offset until offset+count){
                while(k+1<terraMotion.size&&terraMotion[k+1].start<=i)k++
                val q=terraMotion[k];if(i>=q.start){
                    val next=terraMotion.getOrNull(k+1)
                    val u=if(next!=null&&next.start>q.start)(i-q.start).toDouble()/(next.start-q.start) else 0.0
                    val g=q.gain+((next?.gain?:q.gain)-q.gain)*u
                    mix[i-offset]+=(TerraAudio.motionSample(q.phase+(i-q.start).toDouble()/sampleRate*q.rate,q.kind)*g).toInt()
                }
            }
        }
        var tl=0;var th=terraCues.size
        while(tl<th){val m=(tl+th)/2;if(terraCues[m].start<offset-sampleRate)tl=m+1 else th=m}
        for(k in tl until terraCues.size){val q=terraCues[k];if(q.start>=offset+count)break
            val end=q.start+(TerraAudio.duration(q.kind)*sampleRate).toInt()
            for(i in maxOf(offset,q.start) until minOf(offset+count,end))mix[i-offset]+=(TerraAudio.sample((i-q.start).toDouble()/sampleRate,q.kind)*q.gain).toInt()
        }
        return ShortArray(count){mix[it].coerceIn(-32767,32767).toShort()}
    }
    fun pcm():ShortArray{require(totalSamples<=30*sampleRate);return block(0,totalSamples)}
}
