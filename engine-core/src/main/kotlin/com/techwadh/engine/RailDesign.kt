package com.techwadh.engine
/** V4 uses fixed radices; all earlier captured IDs decode unchanged. */
data class RailDesign(val environment:Int=0,val length:Int=1,val stock:Int=0,val route:Int=0,val camera:Int=0,val engine:Int=0,val world:Int=0){
    init{require(environment in 0..9&&length in 0..2&&stock in 0..2&&route in routes.indices&&camera in cameras.indices&&engine in engines.indices&&world in 0..6)}
    fun encode():Int{
        val base=environment+10*length+30*stock
        if(world==0&&route<5&&camera<5&&engine<3){
            return if(route==0&&camera==0&&engine==0)100+base else 1000+base+90*(route+5*(camera+5*engine))
        }
        return 20000+base+90*(route+8*(camera+8*(engine+3*world)))
    }
    companion object{
        val lengths=listOf("Long","Extra long","Super long")
        val stocks=listOf("Container freight","Passenger express","Industrial tankers")
        val routes=listOf("Classic Helix","Mountain Zigzag","Ocean Causeway","Sky Bridge","Mountain Tunnel","Metro Viaduct","Subsea Passage","Alpine Descent")
        val cameras=listOf("Cinematic director","Aerial tracking","Driver POV","Wheel close-up","Passenger side POV","Front hero","Trackside flyby","Orbit")
        val engines=listOf("Electric freight","Diesel locomotive","Steam locomotive")
        fun valid(v:Int)=v in 0..4||v in 100..189||v in 1000 until 7750||v in 20000 until (20000+90*8*8*3*7)
        fun decode(v:Int):RailDesign{
            require(valid(v))
            if(v<100)return RailDesign(v,1,0)
            if(v>=20000){val base=(v-20000)%90;val ext=(v-20000)/90
                return RailDesign(base%10,base/10%3,base/30,ext%8,ext/8%8,ext/64%3,ext/192)}
            val base=if(v<1000)v-100 else (v-1000)%90
            val ext=if(v<1000)0 else (v-1000)/90
            return RailDesign(base%10,base/10%3,base/30,ext%5,ext/5%5,ext/25)
        }
    }
}
