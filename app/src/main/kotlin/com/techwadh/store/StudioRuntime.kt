package com.techwadh.store

import android.content.Context
import com.techwadh.engine.*

/** Process-local single simulation owner. Foreground GL and background service never
 * advance simultaneously. No GPU work is needed while the Activity is invisible. */
object StudioRuntime {
    private var session:StudioSession?=null
    private var visible=false
    private var exporting=false
    private var background=false
    private var labAudio=false
    private var sound:StudioSound?=null
    private var stackEvents:LongArray?=null
    private var lastDepth=-1
    private var lastHits=-1L
    private var lastCompressionBreaks=-1L
    private var lastOdysseyEvents=-1L
    private var lastSliceEvents=-1L
    private var lastTerraEvents=-1L
    private var terraRecords:android.content.SharedPreferences?=null
    private var terraRecordKey="";private var terraBest=0L;private var terraSaved=0L;private var terraSaveAt=0L
    private var terraGhostDir:java.io.File?=null;private var terraGhostKey="";private var terraGhostSaved=Double.POSITIVE_INFINITY
    private var lastRolls=-1L;private var lastFits=-1L
    private fun clearEvents(){lastSliceEvents=-1;terraGhostKey="";lastTerraEvents=-1;lastOdysseyEvents=-1;lastCompressionBreaks=-1;stackEvents=null;sound?.silenceRail();sound?.silenceFractal();sound?.silenceTerra();lastDepth=-1;lastHits=-1;lastRolls=-1;lastFits=-1}
    private fun initialParameter(id:String)=when(id){"recursive-squares"->4;"cube-continuum","helix-railway","marble-fountain","fractal-studio","stack-smash","domino-cascade","chromatic-compression","scale-odyssey","slice-forge"->2;"terra-roll"->0;else->3}
    private var parameter=4
    data class State(val id:String,val playing:Boolean,val speed:Double,val parameter:Int)
    @Synchronized fun initialize(context:Context,id:String){
        if(session==null){session=StudioSession(id);parameter=initialParameter(id)}
        if(sound==null)sound=StudioSound(context.applicationContext)
        if(terraRecords==null)terraRecords=context.applicationContext.getSharedPreferences("terra-records-v1",Context.MODE_PRIVATE)
        if(terraGhostDir==null)terraGhostDir=java.io.File(context.filesDir,"terra-ghosts-v1")
    }
    @Synchronized fun state():State {val s=checkNotNull(session);return State(s.id,s.playing,s.speed,parameter)}
    @Synchronized fun setVisible(value:Boolean){visible=value;if(!value)saveTerraRecord();updateAudio()}
    @Synchronized fun setExporting(value:Boolean){exporting=value;updateAudio()}
    @Synchronized fun setBackground(value:Boolean){background=value;updateAudio()}
    @Synchronized fun isBackground()=background
    @Synchronized fun setSound(value:Boolean){sound?.enabled=value;LiveCapture.setEnabled(value);updateAudio()}
    @Synchronized fun setVolume(value:Float){sound?.volume=value.coerceIn(0f,1f);LiveCapture.setGain(value)}
    @Synchronized fun variant(value:Int){session?.let{it.variant(value);if(it.id=="terra-roll"&&TerraDesign.decode(value).fantasy&&it.speed>1.0)it.speed=1.0};clearEvents()}
    @Synchronized fun setLabAudio(value:Boolean){labAudio=value;updateAudio()}
    private fun updateAudio(){sound?.active=!labAudio&&!exporting&&(visible||background)}
    @Synchronized fun terraInput(x:Float,z:Float,active:Boolean,braking:Boolean){session?.terraInput(x,z,active,braking)}
    @Synchronized fun terraJump(){session?.terraJump()}
    @Synchronized fun terraBoost(active:Boolean){session?.terraBoost(active)}
    private fun saveTerraRecord(){if(terraRecordKey.isNotEmpty()&&terraBest>terraSaved){terraRecords?.edit()?.putLong(terraRecordKey,terraBest)?.apply();terraSaved=terraBest}}
    private fun ghostFile(key:String):android.util.AtomicFile?=terraGhostDir?.let{dir->dir.mkdirs();android.util.AtomicFile(java.io.File(dir,key+".bin"))}
    private fun loadTerraGhost(key:String,s:StudioSession){
        terraGhostKey=key;terraGhostSaved=Double.POSITIVE_INFINITY
        val file=ghostFile(key)?:return
        if(!file.baseFile.isFile)return
        runCatching{java.io.DataInputStream(file.openRead()).use{TerraGhost.read(it)}}.onSuccess{g->terraGhostSaved=g.seconds;s.terraLoadGhost(g)}
    }
    private fun saveTerraGhost(key:String,s:StudioSession){
        val g=s.terraGhost()?:return;if(g.seconds>=terraGhostSaved)return
        val file=ghostFile(key)?:return
        runCatching{val out=file.startWrite();try{val data=java.io.DataOutputStream(out);g.write(data);data.flush();file.finishWrite(out);terraGhostSaved=g.seconds}catch(e:Exception){file.failWrite(out);throw e}}
    }
    @Synchronized fun terraRetry(){session?.terraRetry();session?.playing=true}
    @Synchronized fun odysseySeek(cuts:Int){session?.odysseySeek(cuts);lastOdysseyEvents=-1}
    @Synchronized fun odysseyCut(direction:Int){session?.odysseyCut(direction);session?.playing=true}
    @Synchronized fun stackInput(down:Boolean){session?.stackInput(down)}
    @Synchronized fun stackAuto(value:Boolean){session?.stackAuto(value)}
    @Synchronized fun stackAutomatic()=session?.stackAutomatic()?:false
    @Synchronized fun play(value:Boolean){session?.playing=value;if(!value){session?.terraInput(0f,0f,false,false);session?.terraBoost(false);session?.stackInput(false);sound?.silenceRail();sound?.silenceFractal();sound?.silenceTerra()}}
    @Synchronized fun speed(value:Double){session?.let{it.speed=if((it.snapshot() as? TerraFrame)?.design?.fantasy==true)value.coerceAtMost(1.0)else value}}
    @Synchronized fun parameter(value:Int){session?.parameter(value);parameter=if(session?.id=="terra-roll")0 else value;clearEvents()}
    @Synchronized fun reset(){session?.reset();clearEvents()}
    @Synchronized fun select(id:String){val s=checkNotNull(session);if(s.id!=id){s.switchTo(id);parameter=initialParameter(id);clearEvents()}}
    @Synchronized fun frame(elapsed:Long,fromBackground:Boolean):Any {
        val s=checkNotNull(session)
        val shouldAdvance=!exporting&&(if(fromBackground) background&&!visible else visible)
        if(shouldAdvance)s.advanceLive(elapsed.coerceAtLeast(0))
        var f=s.snapshot()
        if(f is TerraFrame){
            val d=f.design;val key="${d.course}:${if(f.rankedManual)0 else 1}:${d.route}:${d.difficulty}:${f.parameter}:${d.chaos}:${d.expanded}:${d.finalCourse}:${f.continuous}"
            if(key!=terraRecordKey){saveTerraRecord();terraRecordKey=key;terraBest=terraRecords?.getLong(key,0L)?:0L;terraSaved=terraBest}
            if(d.course!=2&&d.mode!=4){val ghostKey="c${d.course}-m${d.mode}-r${d.route}-d${d.difficulty}-p${f.parameter}-s${d.size}-w${d.mass}";if(terraGhostKey!=ghostKey)loadTerraGhost(ghostKey,s);if(f.status==2)saveTerraGhost(ghostKey,s)}
            terraBest=maxOf(terraBest,f.score);val now=android.os.SystemClock.elapsedRealtime()
            if(f.status!=0||now-terraSaveAt>1500){saveTerraRecord();terraSaveAt=now}
            f=f.copy(bestScore=terraBest)
        }
        if(shouldAdvance&&s.playing){
            when(f){
                is SliceFrame->{if(lastSliceEvents>=0&&f.events>lastSliceEvents)sound?.slice(f.cue);lastSliceEvents=f.events}
                is TerraFrame->{sound?.terraMotion(f);if(lastTerraEvents>=0&&f.events>lastTerraEvents&&f.design.sound<2)sound?.terra(f.cue,f.design.sound==1);lastTerraEvents=f.events}
                is OdysseyFrame->{if(lastOdysseyEvents>=0&&f.events>lastOdysseyEvents&&f.design.sound<2)sound?.odyssey(f.design.sound*4+f.cue);lastOdysseyEvents=f.events}
                is CompressionFrame->{
                    val event=if(lastCompressionBreaks>=0&&f.breaks>lastCompressionBreaks)3 else if(lastHits>=0&&f.hits>lastHits)f.cue.coerceIn(0,2) else -1
                    if(event>=0)sound?.compression(f.design.audio*4+event)
                    lastHits=f.hits;lastCompressionBreaks=f.breaks
                }
                is DominoFrame->{if(lastHits>=0&&f.impacts>lastHits)sound?.domino(f.tone);lastHits=f.impacts}
                is StackFrame->{val old=stackEvents;if(old!=null){val cue=listOf(5,4,2,3,1,0).firstOrNull{f.events[it]>old[it]};if(cue!=null)sound?.stack(cue)};stackEvents=f.events}
                is FractalFrame->{if(f.version>=3)sound?.fractal()}
                is SquareFrame->{if(lastDepth>=0&&f.depth!=lastDepth)sound?.event(f.depth,false);lastDepth=f.depth}
                is ParticleFrame->{if(lastHits>=0&&f.hits>lastHits)sound?.event((f.hits-lastHits).coerceAtMost(4).toInt(),true);lastHits=f.hits}
                is FountainFrame->{if(lastHits>=0&&f.impacts>lastHits)sound?.event(f.heightIndex.coerceIn(1,4),true,f.mechanical);lastHits=f.impacts}
                is RailFrame->{if(f.upgraded)sound?.rail(f.velocity*s.speed) else if(lastHits>=0&&f.joints>lastHits)sound?.event(2,true);lastHits=f.joints}
                is CubeFrame->{if(lastFits>=0&&f.fits>lastFits)sound?.event(1,false)else if(lastRolls>=0&&f.rolls>lastRolls)sound?.event(1,true);lastRolls=f.rolls;lastFits=f.fits}
            }
        }
        return f
    }
}
