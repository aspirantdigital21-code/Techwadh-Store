package com.techwadh.engine
import kotlin.math.*
/** Original short impact / checkpoint / retry / finish cues. */
object TerraAudio{
    const val RATE=24000
    fun duration(k:Int)=doubleArrayOf(.12,.24,.32,.55)[k.coerceIn(0,3)]
    fun sample(t:Double,k:Int):Int{
        if(t<0||t>=duration(k))return 0
        val f=doubleArrayOf(160.0,660.0,240.0,523.25)[k]
        val env=min(1.0,t/.004)*exp(-t*(if(k==0)35 else 8))*min(1.0,(duration(k)-t)/.015)
        val n=(((t*RATE).toInt()*1664525+1013904223) ushr 16)/32767.5-1.0
        val q=if(k==0).7*sin(2*PI*f*t)+.3*n else sin(2*PI*f*t)+.33*sin(2*PI*f*1.5*t)+.18*sin(2*PI*f*2*t)
        return (q*env*16000).toInt().coerceIn(-30000,30000)
    }
    fun pcm(k:Int)=ShortArray((duration(k)*RATE).toInt()){sample(it.toDouble()/RATE,k).toShort()}
}
