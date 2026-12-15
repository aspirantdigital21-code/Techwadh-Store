package com.techwadh.engine
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import kotlin.math.*
class TerraSceneTest {
    @Test fun catalogAndGeometry(){
        for(route in 0..5)for(size in 0..2)for(p in 0..4)for(round in 0..2){
            val d=TerraDesign(route=route,size=size);assertEquals(d,TerraDesign.decode(d.encode()))
            val t=TerraTrack.create(d,p,round)
            assertEquals(TerraDesign.lengths[p],t.modules.size);assertTrue(t.boxes.size<300)
            assertTrue(t.nativeBoxes().all{it.isFinite()})
            assertTrue(t.boxes.all{it.hx>0&&it.hy>0&&it.hz>0})
            for(j in 0..12){val a=FloatArray(t.moving.size*7);t.motion(j*.27,a);assertTrue(a.all{it.isFinite()})}
        }
    }
    @Test fun extendedDesignAndScoreLedger(){
        for(c in 0..2)for(d in 0..2)for(control in 0..1){val x=TerraDesign(course=c,difficulty=d,controls=control);assertEquals(x,TerraDesign.decode(x.encode()))}
        val score=TerraScore();score.progress(10);val a=score.score;score.progress(5);assertEquals(a,score.score)
        assertTrue(score.collect(9));val b=score.score;assertFalse(score.collect(9));assertEquals(b,score.score)
        score.shift(3);assertFalse(score.collect(0));assertTrue(score.collect(1));assertTrue(score.score>b)
        score.fall();assertEquals(1,score.combo);val energy=score.energy;assertTrue(score.boost(.5));assertTrue(score.energy<energy)
        val d=TerraDesign(course=2);val old=TerraTrack.create(d,0,0,0);val next=TerraTrack.create(d,0,0,3)
        for(i in 0..2){assertEquals(old.modules[i+3].type,next.modules[i].type);assertEquals(old.modules[i+3].phase,next.modules[i].phase,0f)}
        val ghost=TerraGhost(1.0,listOf(floatArrayOf(0f,1f,2f)));val out=ByteArrayOutputStream();DataOutputStream(out).use{ghost.write(it)}
        val read=DataInputStream(ByteArrayInputStream(out.toByteArray())).use{TerraGhost.read(it)};assertEquals(ghost.seconds,read.seconds,0.0);assertArrayEquals(ghost.points[0],read.points[0],0f)
    }
    @Test fun nativeJumpAndContinuousRebase(){
        val d=TerraDesign(course=2);val t=TerraTrack.create(d,0,0,0);val h=TerraNative.create(t.nativeBoxes(),d.radius,2f);assertTrue(h!=0L)
        val state=FloatArray(12);val motion=FloatArray(t.moving.size*7)
        try{
            TerraNative.reset(h,0f,d.radius+.035f,2.5f,state)
            var time=0.0
            repeat(100){time+=1.0/120;t.motion(time,motion);TerraNative.step(h,1f/120,0f,5f,motion,state)}
            assertTrue(state[10]>.5f);assertTrue(TerraNative.jump(h,5.6f));assertFalse(TerraNative.jump(h,5.6f))
            repeat(18){time+=1.0/120;t.motion(time,motion);TerraNative.step(h,1f/120,0f,0f,motion,state)}
            assertTrue(state[1]>d.radius+.4f);assertTrue(state[8]>0f)
            // Test coordinate shift independent of gameplay traversal.
            val before=state.copyOf();val next=TerraTrack.create(d,0,0,1)
            assertTrue(TerraNative.rebase(h,next.nativeBoxes(time),24f,state))
            assertEquals(before[2]-24f,state[2],.001f);assertEquals(before[0],state[0],.001f)
            assertEquals(before[1],state[1],.001f);for(i in 3..9)assertEquals(before[i],state[i],.001f)
        }finally{TerraNative.destroy(h)}
    }
    @Test fun chaosProfilesGeometryAndSpeed(){
        val old=TerraDesign(course=2,mode=2,difficulty=2,controls=1)
        assertEquals(old,TerraDesign.decode(old.encode()))
        for(profile in 1..6){
            val d=TerraDesign(course=2,chaos=profile,camera=4)
            assertEquals(d,TerraDesign.decode(d.encode()))
            var speed=0f
            for(score in listOf(0L,1000L,5000L,15000L,30000L,60000L,120000L)){
                val next=TerraChaos.speed(score,profile);assertTrue(next>speed);assertTrue(next<=21.5f);speed=next
            }
            val a=TerraTrack.create(d,0,0,0);val b=TerraTrack.create(d,0,0,3)
            assertEquals(48f,a.length,0f)
            for(i in 0..2){assertEquals(a.modules[i+3].type,b.modules[i].type);assertEquals(a.modules[i+3].phase,b.modules[i].phase,0f)}
        }
        for(type in 24..39){
            val a=TerraChaos.geometry(type,0f,.2f)
            assertTrue(a.isNotEmpty());assertTrue(a.all{it.hx>0&&it.hy>0&&it.hz>0})
            assertTrue(a.all{it.pose(1.0).x.isFinite()&&it.pose(1.0).y.isFinite()})
        }
        assertEquals(68,TerraTrack.names.size)
        assertEquals(7,(0L..41L).map{TerraChaos.realm(it)}.toSet().size)
    }
    @Test fun nativeChaosHighJumpAndObstacleTraversal(){
        val d=TerraDesign(course=2,chaos=5)
        for(type in 24..39){
            val global=(0..2000).first{TerraChaos.type(it,d.chaos,d.route)==type}
            val track=TerraTrack.create(d,0,0,global)
            for(score in listOf(0L,60000L)){
                var success=false;var furthest=0f;var peak=0f
                for(attempt in 0..2){
                    if(success)break
                    val h=TerraNative.create(track.nativeBoxes(),d.radius,2f);assertTrue(h!=0L)
                    val s=FloatArray(12);val motion=FloatArray(track.moving.size*7)
                    try{
                        TerraNative.reset(h,0f,d.radius+.035f,2.5f,s)
                        var time=0.0;var jumped=false
                        repeat(attempt*120){time+=1.0/120;track.motion(time,motion);TerraNative.step(h,1f/120,0f,0f,motion,s)}
                        for(i in 0 until 3600){
                            time+=1.0/120;val c=TerraPilot.command(track,d,s,time,score)
                            if(c.jump&&!jumped&&TerraNative.jump(h,c.jumpVelocity))jumped=true
                            track.motion(time,motion);TerraNative.step(h,1f/120,c.ax,c.az,motion,s)
                            assertTrue(s.all{it.isFinite()});furthest=max(furthest,s[2]);peak=max(peak,s[1])
                            if(s[2]>=46f&&s[1]>-1f){success=true;break}
                            if(s[1]<-5f||abs(s[0])>10f)break
                        }
                    }finally{TerraNative.destroy(h)}
                }
                assertTrue("Fantasy sector ${TerraTrack.names[type]}, score=$score, z=$furthest peak=$peak",success)
                if(type==29)assertTrue("Mega jump must exceed 3m",peak>3f)
            }
        }
    }
    @Test fun expansionCatalogAndNativeTraversal(){
        val d=TerraDesign(course=2,chaos=5,studio=1)
        val maxDesign=TerraDesign.decode(TerraDesign.choices.fold(1L){a,b->a*b.size}.minus(1).toInt())
        assertEquals(maxDesign,TerraDesign.decode(maxDesign.encode()))
        for(studio in 0..3){val v=d.copy(studio=studio);assertEquals(v,TerraDesign.decode(v.encode()))}
        assertTrue(TerraChaos.speed(60000,5,true)>TerraChaos.speed(60000,5))
        val a=TerraTrack.create(d,0,0,0);val b=TerraTrack.create(d,0,0,3)
        for(i in 0..2){assertEquals(a.modules[i+3].type,b.modules[i].type);assertEquals(a.modules[i+3].phase,b.modules[i].phase,0f)}
        for(type in 40..63){
            val global=(0..3000).first{TerraChaos.type(it,d.chaos,d.route,true)==type}
            val track=TerraTrack.create(d,0,0,global)
            assertTrue(track.boxes.all{it.hx>0&&it.hy>0&&it.hz>0})
            for(score in listOf(0L,60000L)){
                var success=false;var furthest=0f;var peak=0f
                for(attempt in 0..2){
                    if(success)break
                    val h=TerraNative.create(track.nativeBoxes(),d.radius,2f);assertTrue(h!=0L)
                    val s=FloatArray(12);val motion=FloatArray(track.moving.size*7)
                    try{
                        TerraNative.reset(h,0f,d.radius+.035f,2.5f,s)
                        var time=0.0;var jumped=false
                        repeat(attempt*120){time+=1.0/120;track.motion(time,motion);TerraNative.step(h,1f/120,0f,0f,motion,s)}
                        for(i in 0 until 3600){
                            time+=1.0/120;val c=TerraPilot.command(track,d,s,time,score)
                            if(c.jump&&!jumped&&TerraNative.jump(h,c.jumpVelocity))jumped=true
                            track.motion(time,motion);TerraNative.step(h,1f/120,c.ax,c.az,motion,s)
                            assertTrue(s.all{it.isFinite()});furthest=max(furthest,s[2]);peak=max(peak,s[1])
                            if(s[2]>=46f&&s[1]>-1f){success=true;break}
                            if(s[1]<-5f||abs(s[0])>10f)break
                        }
                    }finally{TerraNative.destroy(h)}
                }
                assertTrue("Expansion sector ${TerraTrack.names[type]}, score=$score, z=$furthest peak=$peak",success)
                if(type==44)assertTrue("Sky vault must exceed 4m",peak>4f)
            }
        }
    }
    @Test fun expansionContinuousRun(){
        val s=TerraScene()
        try{
            s.variant=TerraDesign(course=2,chaos=5,studio=1,camera=4).encode();s.parameter=0;s.reset(0)
            var previous=0L
            repeat(21600){i->s.step(i.toLong(),1.0/120);if(i%60==0){val f=s.snapshot();assertTrue(f.automatic&&f.ball.all{it.isFinite()});assertTrue(f.score>=previous);previous=f.score}}
            val f=s.snapshot();assertTrue("Expanded stream failed: sector=${f.streamStart+f.checkpoint} attempts=${f.attempts}",f.streamStart>0)
            assertTrue(f.jumps>0&&f.score>0);assertEquals(1,f.hud);assertEquals(3,f.copy(hudOverride=3).hud);assertEquals(f.design,f.copy(hudOverride=3).design)
        }finally{s.close()}
    }
    @Test fun ultimateMeshStuntsAndFallingBridge(){
        val d=TerraDesign(course=2,chaos=5,studio=1,ultimate=true)
        assertEquals(d,TerraDesign.decode(d.encode()))
        assertTrue(d.encode()<0);assertTrue(d.option(2,4).ultimate)
        assertTrue(TerraChaos.speed(60000L,5,true,true)>TerraChaos.speed(60000L,5,true))
        for(type in 64..67){
            val global=(0..3000).first{TerraChaos.type(it,5,0,true,true)==type}
            val track=TerraTrack.create(d,0,0,global)
            val h=TerraNative.createAdvanced(track.nativeBoxes(),track.triangles(),d.radius,2f);assertTrue(h!=0L)
            val s=FloatArray(12);val motion=FloatArray(track.moving.size*7);val bridge=FloatArray(track.breakable.size*7)
            try{
                TerraNative.reset(h,0f,d.radius+.035f,2.5f,s)
                assertTrue("Native shape cast must see track",TerraNative.probe(h,0f,3f,2.5f,0f,-4f,0f,.2f)<1f)
                assertEquals("Clear upward shape cast",1f,TerraNative.probe(h,0f,3f,2.5f,0f,4f,0f,.2f),.001f)
                var time=0.0;var peak=0f;var reverse=false;var success=false;var fallen=false;var extremeX=0f
                for(i in 0 until 7200){
                    time+=1.0/120;val c=TerraPilot.command(track,d,s,time,50000L)
                    track.motion(time,motion)
                    if(c.guided)TerraNative.guidedStep(h,1f/120,c.ax,c.ay,c.az,motion,s)else TerraNative.step(h,1f/120,c.ax,c.az,motion,s)
                    assertTrue(s.all{it.isFinite()});peak=max(peak,s[1]);extremeX=max(extremeX,abs(s[0]));reverse=reverse||(s[9]<-3f&&s[1]>4f)
                    if(type==66){TerraNative.bridgePoses(h,bridge);fallen=fallen||bridge.indices.any{it%7==1&&bridge[it]<-1f}}
                    if(s[2]>=46f&&s[1]>-1f){success=true;break}
                    if(s[1]<-5f||abs(s[0])>12f)break
                }
                assertTrue("Ultimate sector ${TerraTrack.names[type]} failed z=${s[2]} peak=$peak",success)
                if(type==64){assertTrue("Loop apex",peak>7f);assertTrue("Inverted backtracking",reverse)}
                if(type==65){assertTrue("Corkscrew apex",peak>4f);assertTrue("Corkscrew lateral excursion",extremeX>2f)}
                if(type==66)assertTrue("Actual released slab under gravity",fallen)
            }finally{TerraNative.destroy(h)}
        }
    }
    @Test fun stableCreatureBoundsAndStreamOverlap(){
        val d=TerraDesign(course=2,chaos=5,studio=1,ultimate=true)
        for(route in 0..5)for(origin in 0..12 step 3){
            val a=TerraTrack.create(d.copy(route=route),0,0,origin,true)
            val b=TerraTrack.create(d.copy(route=route),0,0,origin+3,true)
            val hulls=a.boxes.filter{it.material in 21..24}
            assertTrue(hulls.all{abs(it.base.x)-it.hx>3.65f&&it.base.y-it.hy>1f})
            val overlap=hulls.filter{it.base.z>=144f}.map{it.copy(base=it.base.copy(z=it.base.z-144f))}
            assertEquals("Creature overlap route=$route origin=$origin",overlap,b.boxes.filter{it.material in 21..24&&it.base.z<144f})
            assertTrue(TerraTrack.create(d.copy(route=route),0,0,origin).boxes.none{it.material in 21..24})
        }
    }
    @Test fun stableSkyVaultIntermediateScores(){
        val d=TerraDesign(course=2,chaos=5,studio=1,ultimate=true)
        val t=TerraTrack.create(d,0,0,4,true)
        for(score in listOf(0L,4000L,12000L,60000L)){
            val h=TerraNative.createAdvanced(t.nativeBoxes(),t.triangles(),d.radius,2f);assertTrue(h!=0L)
            val s=FloatArray(12);val motion=FloatArray(t.moving.size*7)
            try{
                TerraNative.reset(h,0f,d.radius+.035f,2.5f,s)
                var time=0.0;var peak=0f;var jumped=false;var completed=false
                for(i in 0 until 2400){
                    time+=1.0/120;val c=TerraPilot.command(t,d,s,time,score)
                    if(c.jump&&!jumped&&TerraNative.jump(h,c.jumpVelocity))jumped=true
                    t.motion(time,motion);TerraNative.step(h,1f/120,c.ax,c.az,motion,s)
                    peak=max(peak,s[1])
                    if(s[2]>=46f&&s[1]>-1f){completed=true;break}
                    if(s[1]<-5f)break
                }
                assertTrue("Sky Vault score=$score z=${s[2]} peak=$peak",completed&&jumped&&peak>3.7f)
            }finally{TerraNative.destroy(h)}
        }
    }
    @Test fun stableDragonAttackClearance(){
        val d=TerraDesign(course=2,chaos=5,studio=1,ultimate=true)
        for(type in listOf(24,40)){
            val sector=(0..3000).first{TerraChaos.type(it,5,0,true,true)==type}
            val t=TerraTrack.create(d,0,0,sector,true)
            val attacks=t.hazards.filter{it.base.z<48f}
            for(score in listOf(0L,12000L,60000L)){
                val h=TerraNative.createAdvanced(t.nativeBoxes(),t.triangles(),d.radius,2f);assertTrue(h!=0L)
                val s=FloatArray(12);val motion=FloatArray(t.moving.size*7)
                try{
                    TerraNative.reset(h,0f,d.radius+.035f,2.5f,s)
                    var time=0.0;var jumped=false;var complete=false;var clearance=100f
                    for(i in 0 until 2400){
                        time+=1.0/120;val c=TerraPilot.command(t,d,s,time,score)
                        if(c.jump&&!jumped&&TerraNative.jump(h,c.jumpVelocity))jumped=true
                        t.motion(time,motion);TerraNative.step(h,1f/120,c.ax,c.az,motion,s)
                        for(o in attacks){val p=o.pose(time)
                            val dx=max(0f,abs(s[0]-p.x)-o.hx);val dy=max(0f,abs(s[1]-p.y)-o.hy);val dz=max(0f,abs(s[2]-p.z)-o.hz)
                            clearance=min(clearance,sqrt(dx*dx+dy*dy+dz*dz)-d.radius)
                        }
                        if(s[2]>=46f&&s[1]>-1f){complete=true;break}
                        if(s[1]<-5f)break
                    }
                    assertTrue("Dragon $type score=$score clearance=$clearance z=${s[2]}",complete&&jumped&&clearance>=.015f)
                }finally{TerraNative.destroy(h)}
            }
        }
    }
    @Test fun stableLiveStreamingRegression(){
        for(route in listOf(0,1,3)){
            val s=TerraScene()
            try{
                s.variant=TerraDesign(course=2,chaos=5,studio=1,ultimate=true,camera=4,route=route).encode();s.parameter=0;s.reset(0)
                var previous=0L;var idle=0;var longest=0
                repeat(14400){i->s.step(i.toLong(),1.0/120);if(i%30==0){val f=s.snapshot()
                    assertTrue(f.stable&&f.ball.all{it.isFinite()}&&f.score>=previous);previous=f.score
                    if(f.status==0&&hypot(hypot(f.ball[7],f.ball[8]),f.ball[9])<.5f)idle++ else idle=0
                    longest=max(longest,idle)
                }}
                val f=s.snapshot();assertTrue("Route $route failed sustained progress: sector=${f.streamStart+f.checkpoint}",f.streamStart>0&&f.streamStart+f.checkpoint>=8)
                assertTrue("Route $route stalled for ${longest*.25}s",longest<=12)
                val bytes=ByteArrayOutputStream();DataOutputStream(bytes).use{f.writeUltimate(it)}
                val saved=DataInputStream(ByteArrayInputStream(bytes.toByteArray())).use{TerraFrame.readStable(it)}
                assertTrue(saved.stable);assertArrayEquals(f.ball,saved.ball,0f)
            }finally{s.close()}
        }
    }
    @Test fun ultimateCaptureAndStreaming(){
        val s=TerraScene()
        try{s.variant=TerraDesign(course=2,chaos=5,studio=1,ultimate=true,camera=4).encode();s.parameter=0;s.reset(0)
            var previous=0L
            repeat(21600){i->s.step(i.toLong(),1.0/120);if(i%60==0){val f=s.snapshot();assertTrue(f.ball.all{it.isFinite()});assertTrue(f.score>=previous);previous=f.score}}
            val f=s.snapshot();assertTrue("Ultimate stream failed: sector=${f.streamStart+f.checkpoint} attempts=${f.attempts}",f.streamStart>0)
            val bytes=ByteArrayOutputStream();DataOutputStream(bytes).use{f.writeUltimate(it)}
            val restored=DataInputStream(ByteArrayInputStream(bytes.toByteArray())).use{TerraFrame.readUltimate(it)}
            assertEquals(f.variant,restored.variant);assertArrayEquals(f.ball,restored.ball,0f);assertArrayEquals(f.bridge,restored.bridge,0f)
        }finally{s.close()}
    }
    @Test fun studioEditTracks(){
        val plan=StudioEditPlan.parse("2-5,9-13","0:4,3:2,6:0",20)
        assertEquals(7,plan.seconds);assertEquals(60,plan.sourceFrame(0));assertEquals(149,plan.sourceFrame(89));assertEquals(270,plan.sourceFrame(90));assertEquals(389,plan.sourceFrame(209))
        assertEquals(4,plan.cameraAt(89));assertEquals(2,plan.cameraAt(90));assertEquals(0,plan.cameraAt(180))
        assertTrue(runCatching{StudioEditPlan.parse("4-7,5-8","",10)}.isFailure)
        assertTrue(runCatching{StudioEditPlan.parse("0-5","6:0",10)}.isFailure)
        val base=ShortArray(1000);assertArrayEquals(base,StudioEditPlan.mix(base,2000,24000,0,.5f,24000))
        for(k in 1..2){val mixed=StudioEditPlan.mix(base,2000,24000,k,.5f,24000);assertTrue(mixed.any{it!=0.toShort()});assertArrayEquals(mixed,StudioEditPlan.mix(base,2000,24000,k,.5f,24000))}
    }
    @Test fun originalFantasyPilotCompatibility(){
        val d=TerraDesign(course=2,chaos=5,mode=1,camera=4)
        for(route in 0..5){val v=d.copy(route=route);val old=TerraTrack.create(v,0,0,0);val fixed=TerraTrack.create(v,0,0,0,true)
            for(m in old.modules)for(local in listOf(2.5f,12f,18f,23f,31f,44f))for(speed in listOf(4f,8f,15f)){
                val s=FloatArray(12);s[1]=v.radius;s[2]=m.start+local;s[9]=speed;s[10]=1f
                assertEquals(TerraPilot.command(old,v,s,.7,12000L),TerraPilot.command(fixed,v,s,.7,12000L))
            }
        }
    }
    @Test fun nativeChaosContinuousRun(){
        val s=TerraScene()
        try{
            s.variant=TerraDesign(course=2,chaos=5,mode=1,camera=4).encode();s.parameter=0;s.reset(0)
            s.input(0f,-1f,true,true)
            var previous=0L;var high=0f
            repeat(21600){i->s.step(i.toLong(),1.0/120);if(i%60==0){
                val f=s.snapshot();assertTrue(f.automatic);assertTrue(f.ball.all{it.isFinite()});assertTrue(f.score>=previous);previous=f.score;high=max(high,f.ball[9])
            }}
            val f=s.snapshot();assertTrue("Chaos stream failed: sector=${f.streamStart+f.checkpoint} attempts=${f.attempts}",f.streamStart>0)
            assertTrue(f.jumps>0&&f.coins>0&&f.score>0&&high>8f)
            val bytes=ByteArrayOutputStream();DataOutputStream(bytes).use{f.write(it)}
            val restored=DataInputStream(ByteArrayInputStream(bytes.toByteArray())).use{TerraFrame.read(it)}
            assertEquals(f.variant,restored.variant);assertEquals(f.streamStart,restored.streamStart);assertEquals(f.score,restored.score);assertArrayEquals(f.ball,restored.ball,0f)
        }finally{s.close()}
    }
    @Test fun nativeEndlessProgressAndScores(){
        val scene=TerraScene()
        try{scene.variant=TerraDesign(course=2).encode();scene.parameter=0;scene.reset(0)
            var previous=0L;var streamed=false;var jumped=false
            repeat(21600){i->scene.step(i.toLong(),1.0/120);if(i%60==0){val f=scene.snapshot();assertTrue(f.ball.all{it.isFinite()});assertTrue(f.score>=previous);previous=f.score;streamed=streamed||f.streamStart>0;jumped=jumped||f.jumps>0}}
            val f=scene.snapshot();assertTrue("Endless course must stream at least one window; sector=${f.streamStart+f.checkpoint} attempts=${f.attempts}",streamed)
            assertTrue(jumped);assertTrue(f.coins>0);assertTrue(f.score>0);assertTrue(f.status!=2)
        }finally{scene.close()}
    }
    @Test fun nativeEndlessManualLivesAndReset(){
        val s=TerraScene()
        try{s.variant=TerraDesign(course=2,mode=0,difficulty=2).encode();s.reset(0)
            assertTrue(s.snapshot().rankedManual);assertEquals(1,s.snapshot().lives)
            s.retry();assertEquals(3,s.snapshot().status);assertEquals(0,s.snapshot().lives)
            s.retry();assertEquals(0,s.snapshot().status);assertEquals(1,s.snapshot().lives);assertEquals(0L,s.snapshot().score)
            s.variant=TerraDesign(course=2,mode=1,difficulty=2).encode();assertFalse(s.snapshot().rankedManual)
            s.variant=TerraDesign(course=2,mode=0,difficulty=2).encode();assertFalse(s.snapshot().rankedManual)
            s.reset(0);assertTrue(s.snapshot().rankedManual)
        }finally{s.close()}
    }
    @Test fun nativeRollingAndManualRelease(){
        val s=TerraScene();try{s.variant=TerraDesign(mode=0).encode();s.reset(0)
            s.input(0f,1f,true);repeat(110){s.step(it.toLong(),1.0/120)}
            val f=s.snapshot();assertTrue("Actual forward motion",f.ball[2]>3.5f)
            assertTrue("Actual rotation",abs(f.ball[3])>.01f||abs(f.ball[5])>.01f)
            s.input(0f,0f,false,true);repeat(120){s.step(it.toLong(),1.0/120)}
            assertTrue(s.snapshot().ball.all{it.isFinite()})
            val data=ByteArrayOutputStream();DataOutputStream(data).use{s.snapshot().write(it)}
            val g=DataInputStream(ByteArrayInputStream(data.toByteArray())).use{TerraFrame.read(it)}
            assertArrayEquals(s.snapshot().ball,g.ball,0f);assertEquals(s.snapshot().events,g.events)
        }finally{s.close()}
    }
    @Test fun actualNativeModuleTraversal(){
        val d=TerraDesign()
        val t=TerraTrack.create(d,3,0)
        for(module in t.modules){
            var success=false;var best=module.start;var attempts=0
            for(attempt in 0..2){
                if(success)break
                attempts++
                val h=TerraNative.create(t.nativeBoxes(),d.radius,TerraDesign.masses[d.mass]);assertTrue(h!=0L)
                val s=FloatArray(12);val motion=FloatArray(t.moving.size*7)
                try{
                    TerraNative.reset(h,0f,d.radius+.035f,module.start+2.5f,s)
                    // Wait in the safe entry zone with brake to vary hazard phase.
                    var time=0.0
                    repeat(attempt*150){
                        time+=1.0/120;t.motion(time,motion)
                        TerraNative.step(h,1f/120,0f,0f,motion,s)
                    }
                    for(i in 0 until 5400){
                        time+=1.0/120
                        val c=TerraPilot.command(t,d,s,time)
                        t.motion(time,motion);TerraNative.step(h,1f/120,c.ax,c.az,motion,s)
                        assertTrue(s.all{it.isFinite()})
                        best=max(best,s[2])
                        if(s[2]>=module.start+23f&&s[1]>-1f){success=true;break}
                        if(s[1]<-5f||abs(s[0])>10f)break
                    }
                }finally{TerraNative.destroy(h)}
            }
            assertTrue("Native module ${TerraTrack.names[module.type]} failed: best z=$best start=${module.start} attempts=$attempts",success)
        }
    }
    @Test fun nativeStuntModules(){
        val d=TerraDesign(course=1);val t=TerraTrack.create(d,3,0)
        for(module in t.modules){
            var success=false;var furthest=module.start
            for(attempt in 0..2){
                if(success)break
                val h=TerraNative.create(t.nativeBoxes(),d.radius,2f);assertTrue(h!=0L)
                val s=FloatArray(12);val motion=FloatArray(t.moving.size*7)
                try{
                    TerraNative.reset(h,0f,d.radius+.035f,module.start+2.5f,s);var time=0.0;var jumpAt=-100f
                    repeat(attempt*150){time+=1.0/120;t.motion(time,motion);TerraNative.step(h,1f/120,0f,0f,motion,s)}
                    for(i in 0 until 5400){
                        time+=1.0/120;val c=TerraPilot.command(t,d,s,time)
                        if(c.jump&&s[2]-jumpAt>4f&&TerraNative.jump(h,5.6f))jumpAt=s[2]
                        t.motion(time,motion);TerraNative.step(h,1f/120,c.ax,c.az,motion,s)
                        assertTrue(s.all{it.isFinite()});furthest=max(furthest,s[2])
                        if(s[2]>=module.start+23f&&s[1]>-1f){success=true;break}
                        if(s[1]<-5f||abs(s[0])>10f)break
                    }
                }finally{TerraNative.destroy(h)}
            }
            assertTrue("Stunt module ${TerraTrack.names[module.type]} failed; z=$furthest start=${module.start}",success)
        }
    }
    @Test fun nativeAutoProgressAndDeterminism(){
        val a=TerraScene();val b=TerraScene()
        try{a.parameter=0;b.parameter=0;a.reset(0);b.reset(0)
            var progress=0f;var airborne=false
            repeat(14400){i->a.step(i.toLong(),1.0/120);b.step(i.toLong(),1.0/120)
                if(i%60==0){val f=a.snapshot();val g=b.snapshot();assertTrue(f.ball.all{it.isFinite()});assertArrayEquals(f.ball,g.ball,1e-4f);assertEquals(f.attempts,g.attempts)
                    progress=max(progress,f.ball[2]);if(f.ball[10]<.5f&&f.ball[1]>1f)airborne=true}
            }
            assertTrue("Pilot must physically traverse the entire six-module classic course; z=$progress attempts=${a.snapshot().attempts} checkpoint=${a.snapshot().checkpoint}",a.snapshot().status==2)
            assertTrue("Native ramp must cause an airborne phase",airborne)
            println("Terra native pilot: maxZ=$progress attempts=${a.snapshot().attempts} checkpoint=${a.snapshot().checkpoint} airborne=$airborne status=${a.snapshot().status}")
        }finally{a.close();b.close()}
    }
}
