package com.techwadh.engine

import kotlin.math.cos

/** Radial boundaries shared with shader through explicit uniforms. Shapes are original
 * radial approximations, not exact rigid polygon collision surfaces. */
data class ReactorProfile(val title:String,val teeth:Int,val amplitude:Double,val outerLobes:Int,val outerAmplitude:Double){
    fun inner(theta:Double,angle:Double)=0.215+amplitude*cos(teeth*(theta-angle))
    fun outer(theta:Double)=ParticleReactor.ARENA+outerAmplitude*cos(outerLobes*theta)
    companion object {
        val variants=listOf(
            ReactorProfile("Classic gear",12,0.035,1,0.0),
            ReactorProfile("Orbital disc",1,0.0,1,0.0),
            ReactorProfile("Triad",3,0.065,3,0.065),
            ReactorProfile("Quad bloom",4,0.075,4,0.075),
            ReactorProfile("Hex star",6,0.055,6,0.055))
        val caps=listOf(64,128,256,512,1024,2048,4096)
    }
}
