package com.techwadh.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/** 48 kHz mono narration; exact sample clock and bounded recording length. */
object VoiceMix {
    const val RATE=48000
    const val MAX_SECONDS=30
    const val MAX_SAMPLES=RATE*MAX_SECONDS
    fun mix(sfx:ShortArray,voice:ShortArray,offsetMs:Int,gain:Float,duck:Boolean):ShortArray{
        require(sfx.size<=MAX_SAMPLES&&voice.size<=MAX_SAMPLES&&offsetMs in 0..30000&&gain in 0f..1f)
        val offset=(offsetMs.toLong()*RATE/1000).toInt()
        val result=IntArray(sfx.size)
        var peak=1
        for(i in result.indices){
            val j=i-offset
            val hasVoice=j in voice.indices&&gain>0f
            val fx=if(hasVoice&&duck)0.30f else 1f
            val v=(sfx[i]*fx+(if(hasVoice)voice[j]*gain else 0f)).roundToInt()
            result[i]=v;peak=maxOf(peak,abs(v))
        }
        val scale=if(peak>32767)32767.0/peak else 1.0
        return ShortArray(result.size){(result[it]*scale).roundToInt().coerceIn(-32767,32767).toShort()}
    }
    /** Canonical PCM WAV used only for locally recorded takes. */
    fun encodeWav(samples:ShortArray):ByteArray{
        require(samples.size in 1..MAX_SAMPLES)
        val b=ByteBuffer.allocate(44+samples.size*2).order(ByteOrder.LITTLE_ENDIAN)
        fun tag(s:String){b.put(s.toByteArray(Charsets.US_ASCII))}
        tag("RIFF");b.putInt(36+samples.size*2);tag("WAVE");tag("fmt ");b.putInt(16);b.putShort(1);b.putShort(1);b.putInt(RATE);b.putInt(RATE*2);b.putShort(2);b.putShort(16);tag("data");b.putInt(samples.size*2)
        samples.forEach{b.putShort(it)};return b.array()
    }
    fun decodeWav(bytes:ByteArray):ShortArray{
        require(bytes.size in 46..(44+MAX_SAMPLES*2)&&bytes.size%2==0)
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun tag(s:String){val a=ByteArray(4);b.get(a);require(a.contentEquals(s.toByteArray(Charsets.US_ASCII)))}
        tag("RIFF");require(b.int==bytes.size-8);tag("WAVE");tag("fmt ");require(b.int==16);require(b.short.toInt()==1&&b.short.toInt()==1)
        require(b.int==RATE&&b.int==RATE*2&&b.short.toInt()==2&&b.short.toInt()==16)
        tag("data");require(b.int==bytes.size-44)
        return ShortArray((bytes.size-44)/2){b.short}
    }
}
