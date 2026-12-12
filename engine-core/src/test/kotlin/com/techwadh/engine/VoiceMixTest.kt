package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test

class VoiceMixTest {
    @Test fun wavRoundTrip(){
        val samples=shortArrayOf(0,-32768,32767,123,-456)
        assertArrayEquals(samples,VoiceMix.decodeWav(VoiceMix.encodeWav(samples)))
    }
    @Test(expected=IllegalArgumentException::class) fun rejectInvalidWav(){
        val b=VoiceMix.encodeWav(shortArrayOf(1,2));b[24]=0;VoiceMix.decodeWav(b)
    }
    @Test fun offsetAndDuck(){
        val fx=ShortArray(48000){1000};val voice=ShortArray(4800){2000}
        val m=VoiceMix.mix(fx,voice,100,0.5f,true)
        assertEquals(48000,m.size);assertEquals(1000,m[4799].toInt());assertEquals(1300,m[4800].toInt());assertEquals(1000,m[9600].toInt())
    }
    @Test fun headroomAndTrim(){
        val m=VoiceMix.mix(shortArrayOf(30000,-30000),shortArrayOf(30000,-30000,100),0,1f,false)
        assertEquals(2,m.size);assertEquals(32767,m[0].toInt());assertEquals(-32767,m[1].toInt())
    }
    @Test fun mutedVoiceDoesNotDuck(){
        val fx=shortArrayOf(1234,-1234)
        assertArrayEquals(fx,VoiceMix.mix(fx,shortArrayOf(3000,3000),0,0f,true))
    }
}
