package com.techwadh.engine

import kotlin.math.*

/** Corridor-constrained authored camera rig for the finite pilot route.
 * Exterior cameras remain on the unobstructed right-side rail corridor.
 * Elevated shots clear village roofs; underwater views stay near the glazing.
 * This is not a general-purpose world collision solver. */
object FlagshipCamera {
    data class Point(val x:Double,val y:Double,val z:Double)
    data class Shot(val eye:Point,val target:Point)
    val names=listOf("Director","Hero","Aerial","Journey POV","Side chase")
    private fun smooth(x:Double):Double { val t=x.coerceIn(0.0,1.0);return t*t*(3-2*t) }
    private fun blend(a:Point,b:Point,t:Double)=Point(a.x+(b.x-a.x)*t,a.y+(b.y-a.y)*t,a.z+(b.z-a.z)*t)
    private fun blend(a:Shot,b:Shot,t:Double)=Shot(blend(a.eye,b.eye,t),blend(a.target,b.target,t))
    fun shot(z:Double,mode:Int,aspect:Double):Shot {
        require(mode in names.indices)
        val y=FlagshipJourney.elevation(z)
        val width=(.72/aspect.coerceAtLeast(.35)).coerceIn(1.0,1.7)
        val deep=smooth((z-104)/22)
        val village=smooth((z-30)/10)*(1-smooth((z-91)/9))
        val hero=Shot(Point(3.1+1.2*deep,y+4.7+2.2*village-2.7*deep,z+7.8*width),Point(0.0,FlagshipJourney.elevation(z-3)+.95,z-3))
        val aerial=Shot(Point(2.7,y+15.0*width-11.5*deep,z-7.0*width),Point(0.0,FlagshipJourney.elevation(z-5)+.8,z-5))
        val chase=Shot(Point(3.2+deep*1.5,y+5.2+2.2*village-2.9*deep,z-2.0),Point(0.0,FlagshipJourney.elevation(z-4)+.95,z-4))
        val pov=Shot(Point(0.0,y+1.85,z+2.2),Point(0.0,FlagshipJourney.elevation(z+13)+1.5,z+13))
        return when(mode){
            1->hero
            2->aerial
            3->pov
            4->chase
            else->when{
                z<24->hero
                z<34->blend(hero,aerial,smooth((z-24)/10))
                z<58->aerial
                z<69->blend(aerial,chase,smooth((z-58)/11))
                z<90->chase
                z<104->blend(chase,hero,smooth((z-90)/14))
                z<143->hero
                else->blend(hero,chase,smooth((z-143)/13))
            }
        }
    }
}
