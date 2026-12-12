package com.techwadh.store

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.media.*
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.*
import com.techwadh.engine.VoiceMix
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/** Explicit foreground microphone recording. No service, upload or recording on launch. */
class VoiceOverActivity:Activity(){
    private lateinit var scene:String
    private lateinit var status:TextView
    private lateinit var record:Button
    private lateinit var listen:Button
    private lateinit var delete:Button
    private lateinit var meter:ProgressBar
    private var stop:AtomicBoolean?=null
    private var discard:AtomicBoolean?=null
    private var player:MediaPlayer?=null
    private var focus:AudioFocusRequest?=null
    private var resumed=false
    private var take:ShortArray?=null
    private val rate=VoiceMix.RATE
    private fun dp(n:Int)=(n*resources.displayMetrics.density+0.5f).toInt()
    private fun seconds(n:Int)=String.format(Locale.US,"%.1f s",n.toDouble()/rate)
    private fun refresh(message:String?=null){
        val recording=stop!=null
        record.text=if(recording)"Stop & save" else if(take==null)"Record voice-over" else "Record new take"
        record.isEnabled=stop?.get()!=true
        listen.text=if(player!=null)"Stop playback" else "Listen to take"
        listen.isEnabled=!recording&&take!=null
        delete.isEnabled=!recording&&player==null&&take!=null
        status.text=message?:take?.let{"Saved local take · "+seconds(it.size)}?:"No recording yet"
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        scene=intent.getStringExtra("scene")?.takeIf{it in listOf("recursive-squares","multiplication-reactor")}?:run{finish();return}
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(0xff101a30.toInt());setPadding(dp(20),dp(20),dp(20),dp(20))}
        if(android.os.Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener{v,i->val b=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout());v.setPadding(b.left+dp(20),b.top+dp(20),b.right+dp(20),b.bottom+dp(20));i}
        val scroll=ScrollView(this);scroll.addView(root);setContentView(scroll)
        fun text(s:String,size:Float,color:Int=Color.WHITE)=TextView(this).apply{text=s;textSize=size;setTextColor(color);setPadding(0,dp(10),0,dp(10))}
        fun button(s:String,action:()->Unit)=Button(this).apply{text=s;isAllCaps=false;setOnClickListener{action()};root.addView(this,LinearLayout.LayoutParams(-1,-2))}
        root.addView(text("VOICE-OVER STUDIO",24f,0xff69e7d2.toInt()))
        root.addView(text(if(scene=="recursive-squares")"Recursive Squares" else "Multiplication Reactor",18f))
        root.addView(text("Record up to 30 seconds. One take per concept, saved only on this phone. A successful new take replaces the previous one. Narration starts at the selected offset during export.",14f))
        status=text("",18f);root.addView(status)
        meter=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{max=100;progressTintList=ColorStateList.valueOf(0xff69e7d2.toInt());contentDescription="Microphone level"}
        root.addView(meter,LinearLayout.LayoutParams(-1,dp(16)))
        record=button("Record voice-over"){
            val flag=stop
            if(flag!=null){flag.set(true);refresh("Saving take…")}
            else if(take!=null){AlertDialog.Builder(this).setTitle("Replace voice-over?").setMessage("The existing take is retained until a new recording is saved.").setNegativeButton("Cancel",null).setPositiveButton("Record"){_,_->requestRecord()}.show()}
            else requestRecord()
        }
        listen=button("Listen to take"){if(player!=null){stopPlayback();refresh()}else playTake()}
        delete=button("Delete take"){AlertDialog.Builder(this).setTitle("Delete local narration?").setNegativeButton("Cancel",null).setPositiveButton("Delete"){_,_->VoiceTakeStore.delete(this,scene);take=null;refresh()}.show()}
        button("Back to studio"){finish()}
        val result=runCatching{VoiceTakeStore.load(this,scene)}
        take=result.getOrNull();refresh(result.exceptionOrNull()?.let{"Cannot read take: "+it.message})
    }
    private fun requestRecord(){
        if(!resumed||stop!=null)return
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),71);return}
        startRecord()
    }
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==71){
            if(grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED)refresh("Microphone allowed · tap Record to start")
            else refresh("Microphone permission denied. Existing take is unchanged.")
        }
    }
    @SuppressLint("MissingPermission")
    private fun startRecord(){
        if(!resumed||stop!=null||checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return
        stopPlayback()
        val stopFlag=AtomicBoolean(false);val discardFlag=AtomicBoolean(false);stop=stopFlag;discard=discardFlag
        refresh("Starting microphone…");meter.progress=0
        Thread({
            val result=runCatching{
                val min=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
                check(min>0){"48 kHz microphone input unavailable"}
                val recorder=AudioRecord(MediaRecorder.AudioSource.MIC,rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,maxOf(min*2,8192))
                try{
                    check(recorder.state==AudioRecord.STATE_INITIALIZED){"Microphone initialization failed"}
                    check(!discardFlag.get()){"Recording interrupted"}
                    recorder.startRecording();check(recorder.recordingState==AudioRecord.RECORDSTATE_RECORDING){"Microphone unavailable"}
                    val pcm=ShortArray(VoiceMix.MAX_SAMPLES);val chunk=ShortArray(1024);var n=0;var lastUi=0L;var lastData=System.nanoTime()
                    val deadline=System.nanoTime()+32_000_000_000L
                    while(n<pcm.size&&!stopFlag.get()&&!discardFlag.get()&&System.nanoTime()<deadline){
                        val got=recorder.read(chunk,0,minOf(chunk.size,pcm.size-n),AudioRecord.READ_NON_BLOCKING)
                        check(got>=0){"Microphone read failed: "+got}
                        if(got==0){check(System.nanoTime()-lastData<3_000_000_000L){"Microphone stalled"};Thread.sleep(8);continue}
                        lastData=System.nanoTime();System.arraycopy(chunk,0,pcm,n,got);n+=got
                        if(lastData-lastUi>=100_000_000L){
                            lastUi=lastData;val count=n;var peak=0;for(i in 0 until got)peak=maxOf(peak,abs(chunk[i].toInt()));val level=peak*100/32768
                            runOnUiThread{if(resumed&&stop===stopFlag&&!stopFlag.get()){status.text="Recording · "+seconds(count)+" / 30 s";meter.progress=level}}
                        }
                    }
                    check(!discardFlag.get()){"Recording interrupted"}
                    check(n>=rate/4){"Recording too short"}
                    pcm.copyOf(n)
                }finally{runCatching{recorder.stop()};recorder.release()}
            }
            runOnUiThread{
                if(stop===stopFlag){
                    stop=null;discard=null
                    if(!isDestroyed){
                        meter.progress=0
                        if(resumed&&!discardFlag.get()){
                            result.onSuccess{pcm->runCatching{VoiceTakeStore.save(this,scene,pcm)}.onSuccess{take=pcm;refresh()}.onFailure{refresh("Save failed: "+it.message)}}
                                .onFailure{refresh("Recording failed: "+it.message)}
                        }else refresh("Recording interrupted · previous take retained")
                    }
                }
            }
        },"TechWadhVoiceRecord").start()
    }
    private fun playTake(){
        if(!resumed||stop!=null||take==null)return
        stopPlayback()
        runCatching{
            val manager=getSystemService(AudioManager::class.java)
            val attrs=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            val request=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).setOnAudioFocusChangeListener{change->if(change!=AudioManager.AUDIOFOCUS_GAIN){stopPlayback();refresh()}}.build()
            check(manager.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED){"Audio focus unavailable"}
            focus=request
            val p=MediaPlayer();player=p;p.setAudioAttributes(attrs)
            VoiceTakeStore.file(this,scene).inputStream().use{p.setDataSource(it.fd)}
            p.setOnCompletionListener{stopPlayback();refresh()}
            p.setOnErrorListener{_,_,_->stopPlayback();refresh("Playback failed");true}
            p.prepare();p.start();refresh("Playing saved take")
        }.onFailure{stopPlayback();refresh("Playback failed: "+it.message)}
    }
    private fun stopPlayback(){player?.let{runCatching{it.release()}};player=null;focus?.let{getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it)};focus=null}
    override fun onResume(){super.onResume();resumed=true;StudioRuntime.suppressSound(true)}
    override fun onPause(){resumed=false;discard?.set(true);stop?.set(true);stopPlayback();super.onPause()}
    override fun onDestroy(){discard?.set(true);stop?.set(true);stopPlayback();StudioRuntime.suppressSound(false);super.onDestroy()}
}
