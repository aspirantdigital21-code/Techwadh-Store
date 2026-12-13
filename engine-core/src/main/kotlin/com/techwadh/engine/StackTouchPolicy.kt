package com.techwadh.engine

/** A fullscreen manual touch is undecided until movement or hold threshold.
 * Once committed to gameplay, it cannot become a swipe mid-press. */
object StackTouchPolicy {
    const val HOLD_MS=140L
    fun reserveGesture(fullscreen:Boolean,enabled:Boolean,zone:GestureZone,action:GestureAction)=
        fullscreen&&(zone==GestureZone.BOTTOM||(enabled&&action!=GestureAction.OFF))
    fun canHold(dx:Float,dy:Float,slop:Float)=kotlin.math.abs(dx)<=slop&&kotlin.math.abs(dy)<=slop
}
