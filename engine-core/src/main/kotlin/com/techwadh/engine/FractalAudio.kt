package com.techwadh.engine

import kotlin.math.*

/** Original four-bar electronic score. No sampled music or reference audio.
 * 120 BPM, bass pulse, syncopated percussion, arpeggio and soft chord layer. */
object FractalAudio {
    const val RATE=24000
    const val SECONDS=8
    private val roots=intArrayOf(45,41,48,43)
    private val arp=intArrayOf(0,7,12,15,12,7,19,12)
    private fun hz(n:Int)=440.0*2.0.pow((n-69)/12.0)
    private fun env(t:Double,duration:Double,attack:Double,release:Double)=
        min(1.0,t/attack).coerceAtLeast(0.0)*min(1.0,(duration-t)/release).coerceAtLeast(0.0)
    private fun noise(i:Int):Double{
        var v=i*1664525+1013904223
        v=(v xor (v ushr 13))*1274126177
        return ((v ushr 8) and 65535)/32767.5-1.0
    }
    val loop:ShortArray by lazy {
        val n=RATE*SECONDS
        ShortArray(n){i->
            val t=i.toDouble()/RATE
            val bar=(t/2).toInt().coerceIn(0,3);val root=roots[bar]
            val beat=t%.5;val eighth=t%.25;val sixteenth=t%.125
            val hit=env(beat,.5,.002,.10)*exp(-beat*10)
            val kick=.42*hit*sin(2*PI*(48*beat+3.3*(1-exp(-beat*38))))
            val bassTime=(t+.125)%.25
            val bassEnv=env(bassTime,.25,.008,.065)*exp(-bassTime*3.4)
            val bassHz=hz(root-12)
            val bass=.29*bassEnv*(sin(2*PI*bassHz*bassTime)+.22*sin(4*PI*bassHz*bassTime))
            val step=(t/.125).toInt()%8
            val note=hz(root+12+arp[step])
            val bell=env(sixteenth,.125,.004,.045)*exp(-sixteenth*9)
            val lead=.10*bell*(sin(2*PI*note*sixteenth)+.27*sin(4*PI*note*sixteenth+.3))
            val barTime=t%2
            val padEnv=env(barTime,2.0,.17,.22)
            val pad=.043*padEnv*(sin(2*PI*hz(root)*barTime)+sin(2*PI*hz(root+7)*barTime)+sin(2*PI*hz(root+if(bar==0||bar==3)3 else 4)*barTime))
            val hatNoise=noise(i)-noise((i+n-1)%n)
            val hat=.05*hatNoise*env(eighth,.25,.001,.035)*exp(-eighth*35)
            val backbeat=(t+.5)%1.0
            val clap=.09*noise(i xor 0x5a5a)*env(backbeat,1.0,.002,.05)*exp(-backbeat*23)
            val edge=min(1.0,min(t/.008,(SECONDS-t)/.008))
            ((kick+bass+lead+pad+hat+clap)*edge*28500).roundToInt().coerceIn(-30000,30000).toShort()
        }
    }
    fun sample(t:Double):Int{
        val p=((t*RATE)%(RATE*SECONDS)+RATE*SECONDS)%(RATE*SECONDS)
        val a=p.toInt();val b=(a+1)%loop.size;val f=p-a
        return (loop[a]*(1-f)+loop[b]*f).roundToInt()
    }
}
