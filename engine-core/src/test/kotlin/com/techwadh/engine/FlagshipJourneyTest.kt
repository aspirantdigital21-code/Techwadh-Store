package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test

class FlagshipJourneyTest{
    @Test fun finiteJourneyAndStationDwell(){
        assertEquals(0.0,FlagshipJourney.sample(0.0).z,1e-9)
        assertEquals(0.0,FlagshipJourney.sample(3.0).speed,1e-9)
        var last=-1.0
        for(i in 0..3900){val s=FlagshipJourney.sample(i/100.0);assertTrue(s.z>=last);assertTrue(s.speed>=0);last=s.z}
        assertEquals(166.0,last,1e-9)
        assertEquals(0.0,FlagshipJourney.sample(39.0).speed,1e-9)
        assertTrue(FlagshipJourney.elevation(94.0)>0)
        assertTrue(FlagshipJourney.elevation(130.0)<0)
    }
}
