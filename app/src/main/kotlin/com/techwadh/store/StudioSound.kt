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
import kotlin.math.*

/** Original synthesized, event-driven SFX. No samples from reference clips. */
class StudioSound(context:Context) {
    private val handler=Handler(Looper.getMainLooper())
    private val audio=context.getSystemService(AudioManager::class.java)
    private val attrs=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val pool=SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attrs).build()
    private val loaded=HashSet<Int>()
    private val ids=IntArray(2)
    private var focus=false
    private var requested=false
    private var last=0L
    @Volatile var volume=0.90f
    @Volatile var enabled=true
    @Volatile var active=false
        set(value){field=value;handler.post{reconcile()}}
    private val request=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
        .setOnAudioFocusChangeListener({change->
            focus=change==AudioManager.AUDIOFOCUS_GAIN
            if(change==AudioManager.AUDIOFOCUS_LOSS)requested=false
            if(!focus)pool.autoPause()
        },handler).build()
    init{
        pool.setOnLoadCompleteListener{_,id,status->if(status==0)loaded.add(id)}
        for(i in 0..1){
            val f=File(context.cacheDir,"original-sfx-v2-"+i+".wav")
            if(!f.exists())f.writeBytes(wav(i==1))
            ids[i]=pool.load(f.absolutePath,1)
        }
    }
    private fun reconcile(){
        if(active&&enabled){
            if(!requested){focus=audio.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;requested=focus}
        }else{if(requested)audio.abandonAudioFocusRequest(request);requested=false;focus=false;pool.autoPause()}
    }
    fun event(index:Int,impact:Boolean){
        if(!enabled||!active)return
        handler.post{
            val now=SystemClock.elapsedRealtime()
            if(!enabled||!active||!focus||now-last<85)return@post
            val id=ids[if(impact)1 else 0]
            if(id in loaded){last=now;val rate=if(impact)0.85f+index.coerceIn(1,4)*0.08f else 0.8f+index.coerceIn(0,4)*0.13f
                val gain=volume.coerceIn(0f,1f);if(gain>0f)pool.play(id,gain,gain,1,0,rate)}
        }
    }
    private fun wav(impact:Boolean):ByteArray{
        val hz=22050;val n=if(impact)2205 else 4410
        val b=ByteBuffer.allocate(44+n*2).order(ByteOrder.LITTLE_ENDIAN)
        fun tag(s:String){b.put(s.toByteArray(Charsets.US_ASCII))}
        tag("RIFF");b.putInt(36+n*2);tag("WAVE");tag("fmt ");b.putInt(16);b.putShort(1);b.putShort(1);b.putInt(hz);b.putInt(hz*2);b.putShort(2);b.putShort(16);tag("data");b.putInt(n*2)
        for(i in 0 until n){
            val t=i.toDouble()/hz;val a=min(1.0,t/0.004)*exp(-t*(if(impact)48 else 16))
            val f=if(impact)310.0 else 620.0
            val wave=sin(2*PI*f*t)+0.27*sin(2*PI*f*2.41*t)
            b.putShort((wave*a*22000).toInt().coerceIn(-32767,32767).toShort())
        }
        return b.array()
    }
}
