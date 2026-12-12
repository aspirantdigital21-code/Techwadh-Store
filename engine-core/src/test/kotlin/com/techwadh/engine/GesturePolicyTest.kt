package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test

class GesturePolicyTest {
    @Test fun zonesAndPriority(){
        assertEquals(GestureZone.BOTTOM,GesturePolicy.zone(1f,950f,500f,1000f,64f))
        assertEquals(GestureZone.TOP,GesturePolicy.zone(1f,100f,500f,1000f,64f))
        assertEquals(GestureZone.LEFT,GesturePolicy.zone(50f,500f,500f,1000f,64f))
        assertEquals(GestureZone.RIGHT,GesturePolicy.zone(450f,500f,500f,1000f,64f))
        assertEquals(GestureZone.CENTER,GesturePolicy.zone(250f,500f,500f,1000f,64f))
    }
    @Test fun directionAndDeadZone(){
        assertEquals(90f,GesturePolicy.signedTravel(GestureZone.LEFT,3f,-90f,24f)!!,0f)
        assertEquals(-80f,GesturePolicy.signedTravel(GestureZone.CENTER,-80f,2f,24f)!!,0f)
        assertNull(GesturePolicy.signedTravel(GestureZone.RIGHT,80f,-10f,24f))
        assertNull(GesturePolicy.signedTravel(GestureZone.BOTTOM,0f,90f,24f))
        assertNull(GesturePolicy.signedTravel(GestureZone.TOP,40f,40f,24f))
        assertTrue(GesturePolicy.tap(4f,3f,150,12f))
        assertFalse(GesturePolicy.tap(4f,3f,400,12f))
    }
    @Test fun mappingsAndWrapping(){
        assertEquals(GestureAction.VOLUME,GesturePolicy.default(GestureZone.LEFT))
        assertEquals(GestureAction.SPEED,GesturePolicy.default(GestureZone.RIGHT))
        assertEquals(GestureAction.CAP,GesturePolicy.default(GestureZone.TOP))
        assertEquals(GestureAction.LOOK,GesturePolicy.default(GestureZone.CENTER))
        assertEquals(5,GesturePolicy.cycle(0,-1,6));assertEquals(0,GesturePolicy.cycle(5,1,6))
    }
}
