package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
class StackTouchPolicyTest{
    @Test fun reserveEveryConfiguredZone(){
        for(z in GestureZone.entries){
            assertTrue(StackTouchPolicy.reserveGesture(true,true,z,GesturePolicy.default(z)))
            assertFalse(StackTouchPolicy.reserveGesture(false,true,z,GesturePolicy.default(z)))
        }
        assertTrue(StackTouchPolicy.reserveGesture(true,false,GestureZone.BOTTOM,GestureAction.OFF))
        assertFalse(StackTouchPolicy.reserveGesture(true,false,GestureZone.LEFT,GestureAction.VOLUME))
        assertFalse(StackTouchPolicy.reserveGesture(true,true,GestureZone.CENTER,GestureAction.OFF))
        assertTrue(StackTouchPolicy.canHold(2f,-3f,12f))
        assertFalse(StackTouchPolicy.canHold(13f,0f,12f))
    }
}
