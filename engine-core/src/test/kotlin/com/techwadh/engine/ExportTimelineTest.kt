package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
class ExportTimelineTest {
    @Test fun exactSchedule(){
        val t=ExportTimeline(30,10);assertEquals(300,t.frames);assertEquals(4,t.ticksPerFrame)
        assertEquals(0L,t.timestampNs(0));assertEquals(9_966_666_666L,t.timestampNs(299))
        val high=ExportTimeline(60,10);assertEquals(2,high.ticksPerFrame);assertEquals(600,high.frames)
    }
    @Test fun offlineSessionStartsFromSeedAndDoesNotAffectLive(){
        val live=StudioSession();live.advanceOffline(120)
        val a=StudioSession();val b=StudioSession()
        a.configureExport(3,2,1.5);b.configureExport(3,2,1.5)
        assertEquals(1,(a.snapshot() as SquareFrame).count)
        repeat(299){a.advanceOffline(4);b.advanceOffline(4);assertEquals(a.snapshot(),b.snapshot())}
        assertEquals(1196L,a.tick);assertEquals(120L,live.tick)
        a.close();b.close();live.close()
    }
}
