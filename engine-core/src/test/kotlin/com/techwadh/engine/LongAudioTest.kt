package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
class LongAudioTest {
    @Test fun blocksMatchWholeAndLongOffsets(){
        val a=ConceptAudioTimeline(2,1f);a.event(120_000_000,2,false);a.event(260_000_000,3,true)
        val full=a.pcm()
        for(i in full.indices step 4096)assertArrayEquals(full.copyOfRange(i,minOf(i+4096,full.size)),a.block(i,minOf(4096,full.size-i)))
        val b=ConceptAudioTimeline(600,1f);b.event(599_000_000_000L,2,false)
        assertEquals(28_800_000,b.totalSamples);assertTrue(b.block(599*48000,4096).any{it!=0.toShort()})
        assertTrue(b.block(0,4096).all{it==0.toShort()})
        val t=ExportTimeline(60,600);assertEquals(36000,t.frames);assertEquals(599_983_333_333L,t.timestampNs(35999))
    }
}
