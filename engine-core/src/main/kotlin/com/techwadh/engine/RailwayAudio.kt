package com.techwadh.engine
import kotlin.math.*
/** Original periodic motor, rolling noise and staggered metallic axle strikes. */
object RailwayAudio {
    const val RATE=24000
    const val SECONDS=4
    private fun noise(i:Int):Double{var x=i*1664525+1013904223;x=x xor (x ushr 13);x*=1274126177;return ((x ushr 8) and 65535)/32767.5-1}
    private fun smooth(i:Int,step:Int):Double{
        val n=RATE*SECONDS/step;val q=i/step;val f=(i%step).toDouble()/step
        return noise(q%n)*(1-f)+noise((q+1)%n)*f
    }
    val loop:ShortArray by lazy {
        ShortArray(RATE*SECONDS){i->
            val t=i.toDouble()/RATE
            val motor=.19*sin(2*PI*44*t)+.10*sin(2*PI*88*t)+.045*sin(2*PI*132*t)
            val roll=.22*smooth(i,48)+.12*smooth(i,12)+.035*noise(i)
            val pulse=(t*5)%1.0;val p2=(pulse+.29)%1.0
            val strike=(exp(-pulse*32)*(1-exp(-pulse*220))+.62*exp(-p2*43)*(1-exp(-p2*260)))
            val metal=strike*(.28*smooth(i,5)+.10*sin(2*PI*760*t)+.08*sin(2*PI*1140*t))
            ((motor+roll+metal)*26000).toInt().coerceIn(-32767,32767).toShort()
        }
    }
    fun rate(speed:Double)=(speed/6.0).coerceIn(.5,2.0)
    fun gain(speed:Double)=(speed/2.0).coerceIn(0.0,1.0)*.85
    fun sample(phase:Double):Int{
        val x=(phase*RATE)%loop.size;val a=x.toInt().coerceAtLeast(0);val f=x-a
        return (loop[a]*(1-f)+loop[(a+1)%loop.size]*f).toInt()
    }
}
