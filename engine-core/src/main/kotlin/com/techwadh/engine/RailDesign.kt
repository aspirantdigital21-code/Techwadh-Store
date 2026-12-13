package com.techwadh.engine
/** Packed V3 settings retain V1/V2 journal IDs and field layout. */
data class RailDesign(val environment:Int=0,val length:Int=1,val stock:Int=0,val route:Int=0,val camera:Int=0,val engine:Int=0){
    init{require(environment in 0..9&&length in 0..2&&stock in 0..2&&route in routes.indices&&camera in cameras.indices&&engine in engines.indices)}
    fun encode():Int{
        val base=environment+10*length+30*stock
        return if(route==0&&camera==0&&engine==0)100+base else 1000+base+90*(route+routes.size*(camera+cameras.size*engine))
    }
    companion object{
        val lengths=listOf("Long","Extra long","Super long")
        val stocks=listOf("Container freight","Passenger express","Industrial tankers")
        val routes=listOf("Classic Helix","Mountain Zigzag","Ocean Causeway","Sky Bridge","Mountain Tunnel")
        val cameras=listOf("Scenic director","Drone overview","Driver POV","Wheel close-up","Passenger side POV")
        val engines=listOf("Electric freight","Diesel locomotive","Steam locomotive")
        fun valid(v:Int)=v in 0..4||v in 100..189||v in 1000 until (1000+90*routes.size*cameras.size*engines.size)
        fun decode(v:Int):RailDesign{
            require(valid(v))
            if(v<100)return RailDesign(v,1,0)
            val base=if(v<1000)v-100 else (v-1000)%90
            val ext=if(v<1000)0 else (v-1000)/90
            return RailDesign(base%10,base/10%3,base/30,ext%routes.size,ext/routes.size%cameras.size,ext/(routes.size*cameras.size))
        }
    }
}
