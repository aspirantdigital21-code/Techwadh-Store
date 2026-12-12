package com.techwadh.engine

/** Deterministic frame schedule: timestamp zero is the reset state. */
data class ExportTimeline(val fps:Int,val seconds:Int){
    init{require(fps in listOf(30,60)&&seconds in 1..3600)}
    val frames:Int get()=fps*seconds
    val ticksPerFrame:Int get()=120/fps
    fun timestampNs(frame:Int):Long{require(frame in 0 until frames);return frame*1_000_000_000L/fps}
}
