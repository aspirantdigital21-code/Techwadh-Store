package com.techwadh.engine
import kotlin.math.*
object StackAudio {
    const val RATE=24000
    fun duration(kind:Int)=when(kind){0->.12;1->.085;2->.36;3->.18;4->.32;else->.65}
    fun sample(t:Double,kind:Int):Int{
        if(t<0||t>=duration(kind))return 0
        val i=(t*RATE).toInt();var n=i*1664525+1013904223;n=(n xor (n ushr 13))*1274126177
        val noise=((n ushr 8) and 65535)/32767.5-1.0
        val env=min(1.0,t/.003)*min(1.0,(duration(kind)-t)/.025)
        val p=2*PI*t
        val y=when(kind){
            0->(.65*sin(p*(260-600*t))+.16*sin(p*840))*exp(-t*24)
            1->(.50*noise+.35*sin(p*(180-600*t))+.15*sin(p*1450))*exp(-t*44)
            2->.45*sin(p*(170+900*t))+.15*sin(p*(340+1800*t))+.12*noise*exp(-t*7)
            3->.52*sin(p*740)*(.5+.5*cos(p*15))*exp(-t*6)
            4->(.43*sin(p*(420-500*t))+.22*noise)*exp(-t*10)
            else->{val q=(t/.15).toInt().coerceIn(0,3);val a=t-q*.15;val f=doubleArrayOf(523.25,659.25,783.99,1046.5)[q];(.55*sin(2*PI*f*a)+.16*sin(4*PI*f*a))*min(1.0,a/.005)*exp(-a*7)}
        }
        return (y*env*26000).toInt().coerceIn(-30000,30000)
    }
    fun pcm(kind:Int)=ShortArray((duration(kind)*RATE).toInt()){sample(it.toDouble()/RATE,kind).toShort()}
}
