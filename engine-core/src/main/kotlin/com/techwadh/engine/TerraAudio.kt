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
    data class Motion(val kind:Int,val rate:Double,val gain:Double)
    fun motion(f:TerraFrame):Motion{
        val speed=hypot(f.ball[7],f.ball[9]).toDouble()
        val d=f.design
        val sector=f.streamStart+(f.ball[2]/TerraTrack.sectorLength(d)).toInt().coerceAtLeast(0)
        val type=if(f.continuous)TerraContinuous.type(sector,d.route) else if(d.fantasy)TerraChaos.type(sector,d.chaos,d.route,d.expanded,d.finalCourse) else -1
        val local=f.ball[2]%TerraTrack.sectorLength(d)
        val kind=if(f.ball[10]<.5f)1 else if(d.expanded&&type in listOf(33,46)&&local in 7f..22f)2 else if(d.expanded&&type in listOf(45,52,58,61,63))3 else 0
        val gain=if(f.status!=0||f.design.sound==2)0.0 else (speed/10.0).coerceIn(0.0,1.0)*(if(kind==1).18 else .26)*(if(f.design.sound==1).4 else 1.0)
        return Motion(kind,(.65+speed*.10).coerceIn(.65,1.8),gain)
    }
    // Two-second periodic original rolling and wind textures, seamless loops.
    fun motionSample(t:Double,kind:Int):Int{
        val u=2*PI*t;val wave=when(kind){
            0->(sin(43*u)+.38*sin(79*u)+.27*sin(137*u))*(.6+.4*sin(7*u))
            1->(sin(97*u)+.45*sin(173*u)+.3*sin(251*u))*(.6+.4*sin(3*u))
            2->(sin(311*u)+.43*sin(613*u)+.26*sin(947*u))*(.64+.36*sin(11*u))*.65
            else->(sin(31*u)+.4*sin(53*u)+.32*sin(109*u)+.24*sin(211*u))*(.72+.28*sin(13*u))
        }
        return (wave*4900).toInt().coerceIn(-16000,16000)
    }
    fun motionPcm(k:Int)=ShortArray(RATE*2){motionSample(it.toDouble()/RATE,k).toShort()}
    fun pcm(k:Int)=ShortArray((duration(k)*RATE).toInt()){sample(it.toDouble()/RATE,k).toShort()}
}
