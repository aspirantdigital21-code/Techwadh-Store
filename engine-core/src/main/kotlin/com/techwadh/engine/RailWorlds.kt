package com.techwadh.engine
/** Curated journeys, not independent scene registry entries. */
object RailWorlds{
    data class World(val name:String,val design:RailDesign,val color:Int,val accent:Int,val wagonIndex:Int)
    val all=listOf(
        World("Mountain Expedition",RailDesign(5,2,1,7,0,0,1),0xffb5232e.toInt(),0xffeee1d0.toInt(),1),
        World("Metro City",RailDesign(4,2,1,5,0,0,2),0xffdce4ed.toInt(),0xff12659a.toInt(),0),
        World("Underwater Express",RailDesign(6,2,1,6,0,0,3),0xffe4f2f4.toInt(),0xff13a0ae.toInt(),0),
        World("Ocean Island Express",RailDesign(6,2,1,2,0,0,4),0xff194f87.toInt(),0xffeccb7a.toInt(),1),
        World("Heritage Steam Railway",RailDesign(9,1,1,4,0,2,5),0xff234b37.toInt(),0xffc5a475.toInt(),1),
        World("Arctic Night Express",RailDesign(2,2,1,3,0,0,6),0xffb7c7d9.toInt(),0xff254666.toInt(),1)
    )
    fun get(id:Int)=all.getOrNull(id-1)
}
