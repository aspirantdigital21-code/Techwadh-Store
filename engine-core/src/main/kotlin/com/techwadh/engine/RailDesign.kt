package com.techwadh.engine
/** New packed IDs preserve legacy journal layout. */
data class RailDesign(val environment:Int=0,val length:Int=1,val stock:Int=0){
    init{require(environment in 0..9&&length in 0..2&&stock in 0..2)}
    fun encode()=100+environment+10*length+30*stock
    companion object{
        val lengths=listOf("Long","Extra long","Super long")
        val stocks=listOf("Container freight","Passenger express","Industrial tankers")
        fun valid(v:Int)=v in 0..4||v in 100..189
        fun decode(v:Int):RailDesign{require(valid(v));return if(v<100)RailDesign(v,1,0) else RailDesign((v-100)%10,(v-100)/10%3,(v-100)/30)}
    }
}
