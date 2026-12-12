package com.techwadh.engine

import kotlin.math.*

/** Original synthesis shared by live WAV playback and deterministic offline mix. */
object ConceptAudio {
    fun rate(index:Int,impact:Boolean)=if(impact)0.85f+index.coerceIn(1,4)*0.08f else 0.8f+index.coerceIn(0,4)*0.13f
    fun duration(impact:Boolean)=if(impact)0.1 else 0.2
    fun sample(t:Double,impact:Boolean):Int {
        if(t<0||t>=duration(impact))return 0
        val a=min(1.0,t/0.004)*exp(-t*(if(impact)48 else 16))
        val f=if(impact)310.0 else 620.0
        return ((sin(2*PI*f*t)+0.27*sin(2*PI*f*2.41*t))*a*22000).toInt().coerceIn(-32767,32767)
    }
}
class ConceptAudioTimeline(seconds:Int,private val gain:Float){
    init{require(seconds in 1..30&&gain in 0f..1f)}
    val sampleRate=48000
    private val mix=IntArray(seconds*sampleRate)
    private var lastNs=-85_000_000L
    private var lastDepth=-1
    private var lastHits=-1L
    private var lastRolls=-1L;private var lastFits=-1L
    private var previousNs=-1L
    var events=0
        private set
    fun observe(frame:Any,ns:Long){
        require(ns>=0&&ns>=previousNs);previousNs=ns
        when(frame){
            is SquareFrame->{if(lastDepth>=0&&frame.depth!=lastDepth)event(ns,frame.depth,false);lastDepth=frame.depth}
            is ParticleFrame->{if(lastHits>=0&&frame.hits>lastHits)event(ns,(frame.hits-lastHits).coerceAtMost(4).toInt(),true);lastHits=frame.hits}
            is CubeFrame->{if(lastFits>=0&&frame.fits>lastFits)event(ns,1,false)else if(lastRolls>=0&&frame.rolls>lastRolls)event(ns,1,true);lastRolls=frame.rolls;lastFits=frame.fits}
        }
    }
    fun event(ns:Long,index:Int,impact:Boolean){
        require(ns>=0)
        if(ns-lastNs<85_000_000L||ns>=mix.size.toLong()*1_000_000_000L/sampleRate)return
        lastNs=ns;events++
        val start=(ns*sampleRate/1_000_000_000L).toInt()
        val rate=ConceptAudio.rate(index,impact).toDouble()
        val count=ceil(ConceptAudio.duration(impact)*sampleRate/rate).toInt()
        for(i in 0 until minOf(count,mix.size-start)){
            val v=(ConceptAudio.sample(i.toDouble()*rate/sampleRate,impact)*gain).toInt()
            mix[start+i]+=v
        }
    }
    fun pcm():ShortArray=ShortArray(mix.size){mix[it].coerceIn(-32767,32767).toShort()}
}
