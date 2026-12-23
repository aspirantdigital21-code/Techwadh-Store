package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import kotlin.math.*
class SliceSceneTest {
    @Test fun longRunDeterministicAndMonotonic(){
        for(collection in 0..5){
            val a=SliceScene();val b=SliceScene()
            a.collection=collection;b.collection=collection;a.rate=4;b.rate=4;a.reset(0);b.reset(0)
            var prev=a.snapshot()
            repeat(216000){i->
                a.step(i.toLong(),1.0/120);b.step(i.toLong(),1.0/120)
                if(i%120==0){val f=a.snapshot();assertEquals(f,b.snapshot());assertTrue(f.travel>prev.travel&&f.score>=prev.score&&f.speed>=prev.speed-1e-10);assertTrue(f.speed<=4.351);prev=f}
            }
            val f=a.snapshot();assertTrue(f.cuts>5000&&f.dodges>50&&f.score>100000)
            assertEquals(f.events,f.cuts+f.dodges)
            val buf=ByteArrayOutputStream();DataOutputStream(buf).use{f.write(it)}
            assertEquals(f,DataInputStream(ByteArrayInputStream(buf.toByteArray())).use{SliceFrame.read(it)})
        }
    }
    @Test fun exactCutAccountingAndBlockers(){
        val s=SliceScene();s.reset(0)
        repeat(36000){s.step(it.toLong(),1.0/120)}
        val f=s.snapshot();var cuts=0L;var skips=0L
        for(i in 0L..f.index){
            if(SliceCatalog.material(i,0)==SliceCatalog.blocker){if(i*SliceCatalog.spacing+1.8<=f.travel)skips++}
            else for(j in 1..5)if(SliceCatalog.cutDistance(i,j)<=f.travel)cuts++
        }
        assertEquals(cuts,f.cuts);assertEquals(skips,f.dodges)
        assertTrue(skips>0&&cuts>0)
    }
    @Test fun slabGeometryFiniteClosedAndSharedBoundaries(){
        for(shape in 0..4)for(j in 0..5){
            val mesh=SliceGeometry.mesh(shape,j);assertTrue(mesh.size%21==0&&mesh.all{it.isFinite()})
            var capA=0;var capB=0
            for(i in mesh.indices step 7){assertTrue(mesh[i+2]>=SliceCatalog.boundary(j)-.00001&&mesh[i+2]<=SliceCatalog.boundary(j+1)+.00001)
                val len=sqrt(mesh[i+3]*mesh[i+3]+mesh[i+4]*mesh[i+4]+mesh[i+5]*mesh[i+5]);assertEquals(1f,len,.001f)
                if(mesh[i+6]==1f){if(mesh[i+5]<0)capA++ else capB++}
            }
            assertEquals(96,capA);assertEquals(96,capB)
            if(j<5){
                fun edge(a:FloatArray,sign:Float)=a.indices.step(7).filter{a[it+6]==1f&&a[it+5]==sign}.map{listOf(a[it],a[it+1],a[it+2])}.toSet()
                assertEquals(edge(mesh,1f),edge(SliceGeometry.mesh(shape,j+1),-1f))
            }
        }
    }
    @Test fun audioAndStudioExport(){
        val s=StudioSession("slice-forge");try{
            s.configureExport(4,5,2.0);assertEquals(1.0,s.speed,0.0)
            val mix=ConceptAudioTimeline(5,1f);val silent=ConceptAudioTimeline(5,0f)
            for(i in 0 until 150){if(i>0)s.advanceOffline(4);val f=s.snapshot() as SliceFrame;assertEquals(5,f.collection);mix.observe(f,i*1000000000L/30);silent.observe(f,i*1000000000L/30)}
            assertTrue(mix.events>5&&mix.pcm().any{it!=0.toShort()});assertTrue(silent.pcm().all{it==0.toShort()})
            assertEquals(5,(0..4).map{SliceAudio.pcm(it).contentHashCode()}.toSet().size)
        }finally{s.close()}
    }
}
