package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import kotlin.math.*
class OdysseySceneTest{
    @Test fun catalogAndExactScale(){
        assertEquals(20,FruitCatalog.all.size);assertEquals(20,FruitCatalog.all.map{it.name}.toSet().size)
        val orange=OdysseyDesign()
        assertEquals(336,orange.goal);assertEquals(.063496,10.0.pow(orange.logSize(1)),1e-6)
        assertEquals(.04,10.0.pow(orange.logSize(3)),1e-10)
        for(f in FruitCatalog.all.indices)for(div in 0..3)for(target in 0..4)for(size in 0..3){
            val d=OdysseyDesign(fruit=f,division=div,target=target,size=size)
            assertEquals(d,OdysseyDesign.decode(d.encode()))
            assertTrue(d.logSize(d.goal)<=OdysseyDesign.targetLogs[target]+1e-9)
            assertTrue(d.logSize(d.goal-1)>OdysseyDesign.targetLogs[target]-1e-9)
        }
    }
    @Test fun manualSeekAndJournal(){
        val s=OdysseyScene();s.variant=OdysseyDesign(mode=1).encode()
        repeat(240){s.step(it.toLong(),1.0/120)};assertEquals(0,s.snapshot().cuts)
        s.request(1);repeat(120){s.step(it.toLong(),1.0/120)};assertEquals(1,s.snapshot().cuts)
        s.seek(100);s.request(-1);repeat(120){s.step(it.toLong(),1.0/120)};val f=s.snapshot();assertEquals(99,f.cuts)
        val b=ByteArrayOutputStream();DataOutputStream(b).use{f.write(it)}
        val g=DataInputStream(ByteArrayInputStream(b.toByteArray())).use{OdysseyFrame.read(it)}
        assertEquals(f,g)
    }
    @Test fun automaticReverseAndLoop(){
        for(mode in listOf(0,3,4)){
            val s=OdysseyScene();s.variant=OdysseyDesign(mode=mode,target=0).encode();s.parameter=4
            repeat(2400){s.step(it.toLong(),1.0/120)}
            val f=s.snapshot();assertTrue(f.events>0);assertTrue(f.cuts in 0..f.design.goal)
            if(mode==0)assertTrue(f.finished&&f.cuts==f.design.goal)
            if(mode==3)assertTrue(f.finished&&f.cuts==0)
            if(mode==4)assertTrue(f.round>0)
        }
    }
    @Test fun visualChangeAndAudio(){
        val s=OdysseyScene();s.seek(10);s.variant=OdysseyDesign(camera=2,theme=1).encode();assertEquals(10,s.snapshot().cuts)
        for(i in 0..7)assertTrue(OdysseyAudio.pcm(i).any{it.toInt()!=0})
        assertTrue(OdysseyScale.format(-35.0).contains("10^-35"))
    }
}
