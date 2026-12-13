package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
class FractalAudioTest{
    @Test fun loopAndExport(){
        val pcm=FractalAudio.loop
        assertEquals(192000,pcm.size)
        assertTrue(pcm.any{it>3000}&&pcm.any{it< -3000})
        assertTrue(pcm.all{it.toInt() in -30000..30000})
        assertTrue(kotlin.math.abs(pcm.first().toInt()-pcm.last().toInt())<100)
        val audio=ConceptAudioTimeline(2,1f)
        audio.observe(FractalFrame(0,2,0.0,3),0)
        audio.observe(FractalFrame(0,2,1.0,3),1_000_000_000)
        val p=audio.block(0,48000)
        assertTrue(p.any{it>1000})
        assertArrayEquals(p.copyOfRange(12000,14000),audio.block(12000,2000))
        val mute=ConceptAudioTimeline(1,0f)
        mute.observe(FractalFrame(0,2,0.0,3),0)
        assertTrue(mute.block(0,48000).all{it==0.toShort()})
    }
}
