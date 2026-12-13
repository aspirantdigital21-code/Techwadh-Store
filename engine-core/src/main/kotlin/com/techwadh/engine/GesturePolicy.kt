package com.techwadh.engine

import kotlin.math.abs

enum class GestureZone(val title:String) { LEFT("Left edge"), RIGHT("Right edge"), TOP("Top zone"), CENTER("Middle zone"), BOTTOM("Bottom zone") }
enum class GestureAction(val title:String) {
    OFF("Disabled"), VOLUME("Sound volume"), SPEED("Playback speed"), CAP("Particle cap / depth"),
    LOOK("Complete look preset"), PALETTE("Color palette"), BACKGROUND("Background color"), MATERIAL("Material style"), BACKDROP("Backdrop style"), DESIGN("Choose Design"), SHAPE("Change Shape"), PATTERN("Surface Pattern"), DIRECTION("Movement Direction")
}

/** Pure policy: all positions are view-local pixels; dp thresholds are supplied by host. */
object GesturePolicy {
    fun default(zone:GestureZone)=when(zone){
        GestureZone.LEFT->GestureAction.VOLUME
        GestureZone.RIGHT->GestureAction.SPEED
        GestureZone.TOP->GestureAction.CAP
        GestureZone.CENTER->GestureAction.LOOK
        GestureZone.BOTTOM->GestureAction.OFF
    }
    fun zone(x:Float,y:Float,width:Float,height:Float,bottom:Float):GestureZone {
        require(width>0&&height>0)
        if(y>=height-bottom.coerceIn(0f,height*0.24f))return GestureZone.BOTTOM
        if(y<height*0.22f)return GestureZone.TOP
        if(x<width*0.18f)return GestureZone.LEFT
        if(x>width*0.82f)return GestureZone.RIGHT
        return GestureZone.CENTER
    }
    fun signedTravel(zone:GestureZone,dx:Float,dy:Float,threshold:Float):Float? {
        val vertical=zone==GestureZone.LEFT||zone==GestureZone.RIGHT||zone==GestureZone.BOTTOM
        val main=if(vertical)-dy else dx
        val cross=if(vertical)dx else dy
        if(abs(main)<threshold||abs(main)<abs(cross)*1.35f)return null
        if(zone==GestureZone.BOTTOM&&main<=0f)return null
        return main
    }
    fun tap(dx:Float,dy:Float,elapsed:Long,slop:Float)=abs(dx)<=slop&&abs(dy)<=slop&&elapsed in 0..350
    fun cycle(index:Int,direction:Int,size:Int):Int {require(size>0);return Math.floorMod(index+direction,size)}
}
