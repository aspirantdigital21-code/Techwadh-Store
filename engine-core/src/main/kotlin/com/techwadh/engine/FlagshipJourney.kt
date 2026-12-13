package com.techwadh.engine

import kotlin.math.*

/** Finite original pilot route. z is the longitudinal model coordinate, not metres. */
object FlagshipJourney {
    const val END=166.0
    const val DURATION=39.0
    data class Sample(val z:Double,val speed:Double,val phase:String)
    fun elevation(z:Double):Double {
        val u=((z-94.0)/36.0).coerceIn(0.0,1.0)
        return 3.0-10.0*u*u*(3.0-2.0*u)
    }
    fun sample(seconds:Double):Sample {
        val t=seconds.coerceIn(0.0,DURATION)
        // 3s platform dwell, 4s acceleration, 28s cruise, 4s brake.
        val v=END/32.0
        val z=when {
            t<=3.0->0.0
            t<7.0->v*(t-3)*(t-3)/8.0
            t<35.0->v*(2+t-7)
            else->{val q=t-35;v*(30+q-q*q/8)}
        }.coerceIn(0.0,END)
        val speed=when{t<=3->0.0;t<7->v*(t-3)/4;t<35->v;else->v*(39-t)/4}
        val phase=when{t<=3->"Platform · departure";t>=39->"Ocean terminal · arrived";z<35->"Metro city";z<65->"Village valley";z<94->"Fountain plaza";z<112->"Coastal descent";else->"Subsea passage"}
        return Sample(z,speed,phase)
    }
}
