package com.techwadh.store

import android.media.*
import android.os.Build
import android.content.Context
import android.content.ContentValues
import android.provider.MediaStore
import android.os.Environment
import android.net.Uri
import com.techwadh.engine.StudioSession
import com.techwadh.engine.ExportTimeline
import com.techwadh.engine.ConceptAudioTimeline
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.CancellationException
import java.util.UUID
import android.opengl.EGL14 as E
import android.opengl.EGLExt
import android.opengl.GLES30 as G
import java.io.File

/** Independent deterministic scene export. Never records the device screen or touches live session. */
object SceneExporter {
    data class Profile(val width:Int,val height:Int,val fps:Int){
        val title:String get()="$width × $height · $fps FPS"
    }
    val profiles=listOf(Profile(720,1280,30),Profile(720,1280,60),Profile(1080,1920,30),Profile(1080,1920,60),Profile(1440,2560,30))
    data class Request(val scene:String,val look:StudioLook,val variant:Int,val parameter:Int,val speed:Double,val layers:TextLayers.ExportLayers,
        val profile:Profile,val seconds:Int,val mime:String,val audio:Boolean,val gain:Float,val recorded:LiveCapture.Take?=null,val terraReplayCamera:Int?=null,val trimStartSeconds:Int=0,val terraReplayHud:Int?=null,val edit:com.techwadh.engine.StudioEditPlan?=null,val overlayTrack:Int=0,val soundtrack:Int=0,val musicGain:Float=.25f)
    data class Result(val uri:Uri,val name:String,val frames:Int,val bytes:Long)
    fun run(ctx:Context,request:Request,cancel:AtomicBoolean,progress:(Int)->Unit):Result{
        check(Build.VERSION.SDK_INT>=29){"Gallery export requires Android 10+"}
        require(request.profile in profiles&&request.mime in listOf("video/avc","video/hevc"))
        val (w,h,fps)=request.profile;val mime=request.mime
        val timeline=ExportTimeline(fps,request.seconds);val frames=timeline.frames
        require(request.recorded==null||fps==30){"Recorded sessions export at 30 FPS"}
        require(request.trimStartSeconds>=0&& (request.recorded?.let{request.trimStartSeconds+request.seconds<=it.seconds}?: (request.trimStartSeconds==0))){"Invalid clip range"}
        val estimate=(w.toLong()*h*fps/7).coerceIn(2_000_000L,35_000_000L)*request.seconds/8
        check(ctx.cacheDir.usableSpace>estimate*3+128L*1024*1024){"Not enough space for temporary and final MP4 files"}
        require(request.edit==null||request.recorded!=null&&request.edit.seconds==request.seconds&&request.edit.clips.last().end<=request.recorded.seconds)
        require(request.overlayTrack in 0..2&&request.soundtrack in 0..2&&request.musicGain.isFinite()&&request.musicGain in 0f..1f)
        val audioTimeline=if(request.audio||request.soundtrack!=0)ConceptAudioTimeline(request.seconds,request.gain) else null
        val file=File.createTempFile("scene-export-", ".mp4",ctx.cacheDir)
        var audioFile:File?=null;var combinedFile:File?=null
        var reader:LiveCapture.Reader?=null
        var session:StudioSession?=null;var painter:ScenePainter?=null;var overlay:ExportOverlay?=null
        fun checkCancel(){if(cancel.get())throw CancellationException("Export cancelled")}
        var codec:MediaCodec?=null;var mux:MediaMuxer?=null;var input:android.view.Surface?=null
        var display=E.EGL_NO_DISPLAY;var context=E.EGL_NO_CONTEXT;var surface=E.EGL_NO_SURFACE
        var started=false;var codecStarted=false;var track=-1;var written=0;var eos=false
        try {
            val format=MediaFormat.createVideoFormat(mime,w,h).apply{
                setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE,(w.toLong()*h*fps/7).coerceIn(2_000_000L,35_000_000L).toInt());setInteger(MediaFormat.KEY_FRAME_RATE,fps);setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
                setInteger(MediaFormat.KEY_MAX_B_FRAMES,0)
            }
            val c=MediaCodec.createEncoderByType(mime);codec=c
            c.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
            val ins=c.createInputSurface();input=ins;c.start();codecStarted=true
            val m=MediaMuxer(file.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);mux=m
            display=E.eglGetDisplay(E.EGL_DEFAULT_DISPLAY);check(display!=E.EGL_NO_DISPLAY)
            check(E.eglInitialize(display,IntArray(1),0,IntArray(1),0))
            val configs=arrayOfNulls<android.opengl.EGLConfig>(1);val count=IntArray(1)
            val attrs=intArrayOf(E.EGL_RED_SIZE,8,E.EGL_GREEN_SIZE,8,E.EGL_BLUE_SIZE,8,E.EGL_DEPTH_SIZE,if(request.scene=="cube-continuum"||request.scene=="helix-railway"||request.scene=="marble-fountain"||request.scene=="stack-smash"||request.scene=="domino-cascade"||request.scene=="terra-roll"||request.scene=="slice-forge"||request.recorded!=null)16 else 0,E.EGL_RENDERABLE_TYPE,0x40,E.EGL_SURFACE_TYPE,E.EGL_WINDOW_BIT,0x3142,1,E.EGL_NONE)
            check(E.eglChooseConfig(display,attrs,0,configs,0,1,count,0)&&count[0]>0)
            val cfg=checkNotNull(configs[0])
            context=E.eglCreateContext(display,cfg,E.EGL_NO_CONTEXT,intArrayOf(E.EGL_CONTEXT_CLIENT_VERSION,3,E.EGL_NONE),0);check(context!=E.EGL_NO_CONTEXT)
            surface=E.eglCreateWindowSurface(display,cfg,ins,intArrayOf(E.EGL_NONE),0);check(surface!=E.EGL_NO_SURFACE)
            check(E.eglMakeCurrent(display,surface,surface,context))
            val s=StudioSession(request.scene);session=s;s.configureExport(request.parameter,request.variant,request.speed)
            reader=request.recorded?.let{LiveCapture.Reader(it.file)}
            val p=ScenePainter();painter=p;p.initialize()
            val o=ExportOverlay(w,h,request.layers);overlay=o;o.initialize()
            val info=MediaCodec.BufferInfo()
            fun drain(wait:Long) {
                while(!eos){
                    checkCancel()
                    val i=c.dequeueOutputBuffer(info,wait)
                    if(i==MediaCodec.INFO_TRY_AGAIN_LATER)return
                    if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){check(!started);track=m.addTrack(c.outputFormat);m.start();started=true}
                    else if(i>=0){
                        try {
                            if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0){
                                check(started);val data=checkNotNull(c.getOutputBuffer(i));data.position(info.offset);data.limit(info.offset+info.size);m.writeSampleData(track,data,info);written++
                            }
                            eos=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0
                        } finally { c.releaseOutputBuffer(i,false) }
                    }
                }
            }
            repeat(frames){i->
                checkCancel();drain(0)
                val recorded=reader?.at(request.edit?.sourceFrame(i)?: (i+request.trimStartSeconds*30))
                if(recorded==null&&i>0)s.advanceOffline(timeline.ticksPerFrame)
                val original=recorded?.frame?:s.snapshot()
                val frame=if(original is com.techwadh.engine.TerraFrame)original.copy(variant=original.design.copy(camera=request.edit?.cameraAt(i)?:request.terraReplayCamera?:original.design.camera).encode(),hudOverride=request.terraReplayHud?:-1) else original
                if(request.audio)audioTimeline?.observe(frame,timeline.timestampNs(i),request.gain*(recorded?.gain?:1f))
                if(recorded!=null)when(request.overlayTrack){0->o.update(recorded.layers);1->o.update(request.layers);2->o.update(TextLayers.ExportLayers(emptyList(),1f))}
                p.draw(frame,w,h,recorded?.look?:request.look,recorded?.variant?:request.variant);o.draw(frame,i)
                check(G.glGetError()==G.GL_NO_ERROR){"OpenGL export error"}
                check(EGLExt.eglPresentationTimeANDROID(display,surface,timeline.timestampNs(i)));check(E.eglSwapBuffers(display,surface));drain(0)
                if(i%10==0)progress(i*80/frames)
            }
            c.signalEndOfInputStream()
            val deadline=System.nanoTime()+10_000_000_000L
            while(!eos && System.nanoTime()<deadline)drain(10_000)
            check(eos && written==frames){"EOS or frame count: "+written+"/"+frames}
            m.stop();started=false;m.release();mux=null
            val e=MediaExtractor()
            try {
                e.setDataSource(file.absolutePath);check(e.trackCount==1)
                val f=e.getTrackFormat(0);check(f.getString(MediaFormat.KEY_MIME)==mime)
                check(f.getInteger(MediaFormat.KEY_WIDTH)==w && f.getInteger(MediaFormat.KEY_HEIGHT)==h)
                e.selectTrack(0);var samples=0;var previous=-1L
                while(e.sampleTime>=0){check(e.sampleTime>previous){"Non-increasing video timestamps"};previous=e.sampleTime;samples++;if(!e.advance())break}
                check(samples==frames){"MP4 sample count "+samples}
                check(kotlin.math.abs(previous-timeline.timestampNs(frames-1)/1000L)<=40_000L){"Unexpected video duration"}
            } finally {e.release()}
            // Release GPU/codec before opening audio encoder or decoder.
            o.close();overlay=null;p.close();painter=null
            E.eglMakeCurrent(display,E.EGL_NO_SURFACE,E.EGL_NO_SURFACE,E.EGL_NO_CONTEXT)
            E.eglDestroySurface(display,surface);surface=E.EGL_NO_SURFACE
            E.eglDestroyContext(display,context);context=E.EGL_NO_CONTEXT
            E.eglTerminate(display);display=E.EGL_NO_DISPLAY;E.eglReleaseThread()
            c.stop();codecStarted=false;c.release();codec=null;ins.release();input=null
            progress(82)
            val output=if(audioTimeline!=null){
                val af=File.createTempFile("scene-audio-", ".mp4",ctx.cacheDir);audioFile=af
                ExportAudio.encode(audioTimeline.totalSamples,audioTimeline.sampleRate,af,::checkCancel){offset,count->com.techwadh.engine.StudioEditPlan.mix(audioTimeline.block(offset,count),offset,audioTimeline.sampleRate,request.soundtrack,request.musicGain,audioTimeline.totalSamples)}
                progress(92)
                val cf=File.createTempFile("scene-av-", ".mp4",ctx.cacheDir);combinedFile=cf
                ExportAudio.combine(file,af,cf,::checkCancel);cf
            }else file
            ExportAudio.validate(output,request.audio||request.soundtrack!=0,request.seconds)
            val retriever=MediaMetadataRetriever()
            try{retriever.setDataSource(output.absolutePath);val bitmap=retriever.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);checkNotNull(bitmap){"Cannot decode first frame"};bitmap.recycle()}finally{retriever.release()}
            checkCancel()
            val name="TechWadh-"+request.scene+"-"+UUID.randomUUID().toString().take(8)+".mp4"
            val bytes=output.length();check(bytes>0)
            val uri=publish(ctx,output,name,cancel)
            progress(100);return Result(uri,name,frames,bytes)
        } finally {
            if(display!=E.EGL_NO_DISPLAY&&context!=E.EGL_NO_CONTEXT&&surface!=E.EGL_NO_SURFACE){runCatching{overlay?.close()};runCatching{painter?.close()}}
            runCatching{reader?.close()};runCatching{session?.close()}
            if(display!=E.EGL_NO_DISPLAY){E.eglMakeCurrent(display,E.EGL_NO_SURFACE,E.EGL_NO_SURFACE,E.EGL_NO_CONTEXT);if(surface!=E.EGL_NO_SURFACE)E.eglDestroySurface(display,surface);if(context!=E.EGL_NO_CONTEXT)E.eglDestroyContext(display,context);E.eglTerminate(display);E.eglReleaseThread()}
            if(started)runCatching{mux?.stop()};runCatching{mux?.release()};if(codecStarted)runCatching{codec?.stop()};runCatching{codec?.release()};runCatching{input?.release()};file.delete();audioFile?.delete();combinedFile?.delete()
        }
    }
    @android.annotation.TargetApi(29)
    private fun publish(ctx:Context,file:File,name:String,cancel:AtomicBoolean):Uri{
        val resolver=ctx.contentResolver
        val values=ContentValues().apply{put(MediaStore.Video.Media.DISPLAY_NAME,name);put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/TechWadh Store");put(MediaStore.Video.Media.IS_PENDING,1)}
        val uri=checkNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values)){"Cannot create gallery entry"}
        try{
            val out=checkNotNull(resolver.openOutputStream(uri,"w"))
            file.inputStream().use{input->out.use{output->val buffer=ByteArray(65536);while(true){if(cancel.get())throw CancellationException("Export cancelled");val n=input.read(buffer);if(n<0)break;output.write(buffer,0,n)}}}
            if(cancel.get())throw CancellationException("Export cancelled")
            check(resolver.update(uri,ContentValues().apply{put(MediaStore.Video.Media.IS_PENDING,0)},null,null)==1){"Gallery publication failed"}
            return uri
        }catch(e:Throwable){resolver.delete(uri,null,null);throw e}
    }
}
