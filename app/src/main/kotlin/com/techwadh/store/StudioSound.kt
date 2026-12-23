package com.techwadh.store

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import com.techwadh.engine.ConceptAudio
import com.techwadh.engine.RailwayAudio
import com.techwadh.engine.FractalAudio
import com.techwadh.engine.StackAudio
import com.techwadh.engine.DominoAudio
import com.techwadh.engine.CompressionAudio
import com.techwadh.engine.OdysseyAudio
import com.techwadh.engine.SliceAudio
import com.techwadh.engine.TerraAudio
import com.techwadh.engine.TerraFrame

/** Original synthesized, event-driven SFX. No samples from reference clips. */
class StudioSound(context:Context) {
    private val handler=Handler(Looper.getMainLooper())
    private val audio=context.getSystemService(AudioManager::class.java)
    private val attrs=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val pool=SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attrs).build()
    private val loaded=HashSet<Int>()
    private val ids=IntArray(3)
    private val stackIds=IntArray(6)
    private val dominoIds=IntArray(5)
    private val compressionIds=IntArray(16)
    private val odysseyIds=IntArray(8)
    private val sliceIds=IntArray(5)
    private val terraIds=IntArray(4)
    private val terraMotionPool=SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attrs).build()
    private val terraMotionIds=IntArray(4);private val terraMotionLoaded=HashSet<Int>()
    private var terraMotionStream=0;private var terraMotionKind=-1;private var terraMotionLast=0L
    @Volatile private var terraMotionWanted:TerraAudio.Motion?=null
    private var terraLast=0L
    private var odysseyLast=0L
    private var compressionLast=0L
    private var dominoLast=0L
    private var stackLast=0L
    private var focus=false
    private var requested=false
    private var last=0L
    private var fractalId=0
    private var fractalStream=0
    private var fractalLast=0L
    @Volatile private var fractalWanted=false
    private var railId=0
    private var railStream=0
    private var railLast=0L
    @Volatile private var railSpeed=0.0
    @Volatile var volume=0.90f
    @Volatile var enabled=true
    @Volatile var active=false
        set(value){field=value;handler.post{reconcile()}}
    private val request=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
        .setOnAudioFocusChangeListener({change->
            focus=change==AudioManager.AUDIOFOCUS_GAIN
            if(change==AudioManager.AUDIOFOCUS_LOSS)requested=false
            if(!focus){stopRail();stopFractal();stopTerraMotion();pool.autoPause()}
        },handler).build()
    init{
        pool.setOnLoadCompleteListener{_,id,status->if(status==0)loaded.add(id)}
        for(i in 0..2){
            val f=File(context.cacheDir,"original-sfx-v3-"+i+".wav")
            if(!f.exists())f.writeBytes(wav(i!=0,i==2))
            ids[i]=pool.load(f.absolutePath,1)
        }
        val f=File(context.cacheDir,"railway-original-v1.wav")
        if(!f.exists())f.writeBytes(railWav())
        railId=pool.load(f.absolutePath,1)
        val score=File(context.cacheDir,"fractal-original-score-v1.wav")
        if(!score.exists())score.writeBytes(pcmWav(FractalAudio.loop,FractalAudio.RATE))
        fractalId=pool.load(score.absolutePath,1)
        for(i in stackIds.indices){val cue=File(context.cacheDir,"stack-original-v1-$i.wav");if(!cue.exists())cue.writeBytes(pcmWav(StackAudio.pcm(i),StackAudio.RATE));stackIds[i]=pool.load(cue.absolutePath,1)}
        terraMotionPool.setOnLoadCompleteListener{_,id,status->if(status==0)terraMotionLoaded.add(id)}
        for(i in terraMotionIds.indices){val loop=File(context.cacheDir,"terra-motion-v1-$i.wav");if(!loop.exists())loop.writeBytes(pcmWav(TerraAudio.motionPcm(i),TerraAudio.RATE));terraMotionIds[i]=terraMotionPool.load(loop.absolutePath,1)}
        for(i in sliceIds.indices){val cue=File(context.cacheDir,"slice-original-v1-$i.wav");if(!cue.exists())cue.writeBytes(pcmWav(SliceAudio.pcm(i),SliceAudio.RATE));sliceIds[i]=pool.load(cue.absolutePath,1)}
        for(i in terraIds.indices){val cue=File(context.cacheDir,"terra-original-v1-$i.wav");if(!cue.exists())cue.writeBytes(pcmWav(TerraAudio.pcm(i),TerraAudio.RATE));terraIds[i]=pool.load(cue.absolutePath,1)}
        for(i in odysseyIds.indices){val cue=File(context.cacheDir,"odyssey-original-v1-$i.wav");if(!cue.exists())cue.writeBytes(pcmWav(OdysseyAudio.pcm(i),OdysseyAudio.RATE));odysseyIds[i]=pool.load(cue.absolutePath,1)}
        for(i in compressionIds.indices){val cue=File(context.cacheDir,"compression-original-v1-$i.wav");if(!cue.exists())cue.writeBytes(pcmWav(CompressionAudio.pcm(i),CompressionAudio.RATE));compressionIds[i]=pool.load(cue.absolutePath,1)}
        for(i in dominoIds.indices){val cue=File(context.cacheDir,"domino-original-v2-$i.wav");if(!cue.exists())cue.writeBytes(pcmWav(DominoAudio.pcm(i,2),DominoAudio.RATE));dominoIds[i]=pool.load(cue.absolutePath,1)}
    }
    private fun stopFractal(){if(fractalStream!=0){pool.stop(fractalStream);fractalStream=0}}
    fun silenceFractal(){fractalWanted=false;handler.post{stopFractal()}}
    fun fractal(){
        fractalWanted=true
        val now=SystemClock.elapsedRealtime()
        if(now-fractalLast<100)return
        fractalLast=now
        handler.post{updateFractal()}
    }
    private fun updateFractal(){
        if(!active||!enabled||!focus||!fractalWanted){stopFractal();return}
        if(fractalId !in loaded)return
        val g=volume.coerceIn(0f,1f)
        if(fractalStream==0)fractalStream=pool.play(fractalId,g,g,1,-1,1f)
        else pool.setVolume(fractalStream,g,g)
    }
    private fun stopRail(){if(railStream!=0){pool.stop(railStream);railStream=0}}
    fun rail(speed:Double){
        railSpeed=speed
        val now=SystemClock.elapsedRealtime()
        if(now-railLast<100)return
        railLast=now
        handler.post{updateRail()}
    }
    fun silenceRail(){railSpeed=0.0;handler.post{stopRail()}}
    private fun updateRail(){
        val speed=railSpeed
        if(!active||!enabled||!focus||speed<=.05){stopRail();return}
        if(railId !in loaded)return
        val gain=(volume*RailwayAudio.gain(speed)).toFloat().coerceIn(0f,1f)
        val rate=RailwayAudio.rate(speed).toFloat()
        if(railStream==0)railStream=pool.play(railId,gain,gain,1,-1,rate)
        else{pool.setRate(railStream,rate);pool.setVolume(railStream,gain,gain)}
    }
    private fun railWav():ByteArray{
        return pcmWav(RailwayAudio.loop,RailwayAudio.RATE)
    }
    private fun pcmWav(samples:ShortArray,hz:Int):ByteArray{
        val n=samples.size
        val b=ByteBuffer.allocate(44+n*2).order(ByteOrder.LITTLE_ENDIAN)
        fun tag(s:String){b.put(s.toByteArray(Charsets.US_ASCII))}
        tag("RIFF");b.putInt(36+n*2);tag("WAVE");tag("fmt ");b.putInt(16);b.putShort(1);b.putShort(1);b.putInt(hz);b.putInt(hz*2);b.putShort(2);b.putShort(16);tag("data");b.putInt(n*2)
        for(x in samples)b.putShort(x)
        return b.array()
    }
    private fun reconcile(){
        if(active&&enabled){
            if(!requested){focus=audio.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;requested=focus}
        }else{if(requested)audio.abandonAudioFocusRequest(request);requested=false;focus=false;stopRail();stopFractal();stopTerraMotion();pool.autoPause()}
    }
    private fun stopTerraMotion(){if(terraMotionStream!=0)terraMotionPool.stop(terraMotionStream);terraMotionStream=0;terraMotionKind=-1}
    fun silenceTerra(){terraMotionWanted=null;handler.post{stopTerraMotion()}}
    fun terraMotion(frame:TerraFrame){
        terraMotionWanted=TerraAudio.motion(frame)
        val now=SystemClock.elapsedRealtime();if(now-terraMotionLast<80)return
        terraMotionLast=now
        handler.post{
            val m=terraMotionWanted
            if(m==null||!enabled||!active||!focus||m.gain<.005){stopTerraMotion();return@post}
            val id=terraMotionIds[m.kind];if(id !in terraMotionLoaded)return@post
            val g=(m.gain*volume).toFloat().coerceIn(0f,1f)
            if(terraMotionKind!=m.kind||terraMotionStream==0){stopTerraMotion();terraMotionKind=m.kind;terraMotionStream=terraMotionPool.play(id,g,g,1,-1,m.rate.toFloat())}
            else {terraMotionPool.setRate(terraMotionStream,m.rate.toFloat());terraMotionPool.setVolume(terraMotionStream,g,g)}
        }
    }
    fun slice(kind:Int){handler.post{if(enabled&&active&&focus){val id=sliceIds[kind.coerceIn(0,4)];val g=volume.coerceIn(0f,1f);if(id in loaded&&g>0f)pool.play(id,g,g,1,0,1f)}}}
    fun terra(kind:Int,quiet:Boolean){
        if(!enabled||!active)return
        handler.post{
            val now=SystemClock.elapsedRealtime()
            if(!enabled||!active||!focus||(kind==0&&now-terraLast<75))return@post
            val id=terraIds[kind.coerceIn(0,3)]
            if(id in loaded){terraLast=now;val g=volume.coerceIn(0f,1f)*(if(quiet).40f else 1f);if(g>0f)pool.play(id,g,g,if(kind==0)1 else 2,0,1f)}
        }
    }
    fun odyssey(kind:Int){
        if(!enabled||!active)return
        handler.post{
            val now=SystemClock.elapsedRealtime()
            if(!enabled||!active||!focus||(kind%4<2&&now-odysseyLast<45))return@post
            val id=odysseyIds[kind.coerceIn(0,7)]
            if(id in loaded){odysseyLast=now;val g=volume.coerceIn(0f,1f);if(g>0f)pool.play(id,g,g,if(kind%4>=2)2 else 1,0,1f)}
        }
    }
    fun compression(kind:Int){
        if(!enabled||!active)return
        handler.post{
            val now=SystemClock.elapsedRealtime()
            if(!enabled||!active||!focus||(kind%4!=3&&now-compressionLast<45))return@post
            val id=compressionIds[kind.coerceIn(0,15)]
            if(id in loaded){compressionLast=now;val g=volume.coerceIn(0f,1f);if(g>0f)pool.play(id,g,g,if(kind%4==3)2 else 1,0,1f)}
        }
    }
    fun domino(tone:Int){
        if(!enabled||!active)return
        handler.post{
            val now=SystemClock.elapsedRealtime()
            if(!enabled||!active||!focus||now-dominoLast<30)return@post
            val id=dominoIds[tone.coerceIn(0,4)]
            if(id in loaded){dominoLast=now;val g=volume.coerceIn(0f,1f);if(g>0f)pool.play(id,g,g,1,0,1f)}
        }
    }
    fun stack(kind:Int){
        if(!enabled||!active)return
        handler.post{
            val now=SystemClock.elapsedRealtime()
            if(!enabled||!active||!focus||kind==1&&now-stackLast<30)return@post
            val id=stackIds[kind]
            if(id in loaded){stackLast=now;val g=volume.coerceIn(0f,1f);if(g>0f)pool.play(id,g,g,if(kind>=2)2 else 1,0,1f)}
        }
    }
    fun event(index:Int,impact:Boolean,marble:Boolean=false){
        if(!enabled||!active)return
        handler.post{
            val now=SystemClock.elapsedRealtime()
            if(!enabled||!active||!focus||now-last<(if(marble)38 else 85))return@post
            val id=ids[if(marble)2 else if(impact)1 else 0]
            if(id in loaded){last=now;val rate=ConceptAudio.rate(index,impact)
                val gain=volume.coerceIn(0f,1f);if(gain>0f)pool.play(id,gain,gain,1,0,rate)}
        }
    }
    private fun wav(impact:Boolean,marble:Boolean=false):ByteArray{
        val hz=22050;val n=if(impact)2205 else 4410
        val b=ByteBuffer.allocate(44+n*2).order(ByteOrder.LITTLE_ENDIAN)
        fun tag(s:String){b.put(s.toByteArray(Charsets.US_ASCII))}
        tag("RIFF");b.putInt(36+n*2);tag("WAVE");tag("fmt ");b.putInt(16);b.putShort(1);b.putShort(1);b.putInt(hz);b.putInt(hz*2);b.putShort(2);b.putShort(16);tag("data");b.putInt(n*2)
        for(i in 0 until n){
            b.putShort((if(marble)ConceptAudio.marble(i.toDouble()/hz)else ConceptAudio.sample(i.toDouble()/hz,impact)).toShort())
        }
        return b.array()
    }
}
