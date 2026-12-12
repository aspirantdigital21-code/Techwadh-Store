package com.techwadh.store

import android.media.*
import android.os.Build
import android.opengl.EGL14 as E
import android.opengl.EGLExt
import android.opengl.GLES20 as G
import java.io.File

/** A short isolated surface-to-AVC/mux test, not a studio scene export. */
object EncoderProbe {
    fun run(cache:File,w:Int=720,h:Int=1280,fps:Int=30,mime:String="video/avc"):String {
        require(w in 2..3840&&h in 2..3840&&fps in listOf(30,60)&&mime in listOf("video/avc","video/hevc"))
        val frames=fps
        val file=File.createTempFile("codec-probe-", ".mp4",cache)
        var codec:MediaCodec?=null;var mux:MediaMuxer?=null;var input:android.view.Surface?=null
        var display=E.EGL_NO_DISPLAY;var context=E.EGL_NO_CONTEXT;var surface=E.EGL_NO_SURFACE
        var started=false;var codecStarted=false;var track=-1;var written=0;var eos=false
        try {
            val format=MediaFormat.createVideoFormat(mime,w,h).apply{
                setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE,(w.toLong()*h*fps/7).coerceIn(2_000_000L,35_000_000L).toInt());setInteger(MediaFormat.KEY_FRAME_RATE,fps);setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
            }
            val c=MediaCodec.createEncoderByType(mime);codec=c
            c.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
            val ins=c.createInputSurface();input=ins;c.start();codecStarted=true
            val m=MediaMuxer(file.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);mux=m
            display=E.eglGetDisplay(E.EGL_DEFAULT_DISPLAY);check(display!=E.EGL_NO_DISPLAY)
            check(E.eglInitialize(display,IntArray(1),0,IntArray(1),0))
            val configs=arrayOfNulls<android.opengl.EGLConfig>(1);val count=IntArray(1)
            val attrs=intArrayOf(E.EGL_RED_SIZE,8,E.EGL_GREEN_SIZE,8,E.EGL_BLUE_SIZE,8,E.EGL_RENDERABLE_TYPE,E.EGL_OPENGL_ES2_BIT,E.EGL_SURFACE_TYPE,E.EGL_WINDOW_BIT,0x3142,1,E.EGL_NONE)
            check(E.eglChooseConfig(display,attrs,0,configs,0,1,count,0)&&count[0]>0)
            val cfg=checkNotNull(configs[0])
            context=E.eglCreateContext(display,cfg,E.EGL_NO_CONTEXT,intArrayOf(E.EGL_CONTEXT_CLIENT_VERSION,2,E.EGL_NONE),0);check(context!=E.EGL_NO_CONTEXT)
            surface=E.eglCreateWindowSurface(display,cfg,ins,intArrayOf(E.EGL_NONE),0);check(surface!=E.EGL_NO_SURFACE)
            check(E.eglMakeCurrent(display,surface,surface,context))
            val info=MediaCodec.BufferInfo()
            fun drain(wait:Long) {
                while(!eos){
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
            val start=System.nanoTime()
            repeat(frames){i->
                drain(0);G.glViewport(0,0,w,h);G.glClearColor(i/(frames-1f),0.30f,1f-i/(frames-1f),1f);G.glClear(G.GL_COLOR_BUFFER_BIT)
                check(EGLExt.eglPresentationTimeANDROID(display,surface,i*1_000_000_000L/fps));check(E.eglSwapBuffers(display,surface));drain(0)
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
                e.selectTrack(0);var samples=0
                while(e.sampleTime>=0){samples++;if(!e.advance())break}
                check(samples==frames){"MP4 sample count "+samples}
                val decode=if(Build.VERSION.SDK_INT<27){
                    "decode preview skipped on API 26 (requires API 27+)"
                }else{
                    val retriever=MediaMetadataRetriever()
                    var a:android.graphics.Bitmap?=null
                    var b:android.graphics.Bitmap?=null
                    try {
                        retriever.setDataSource(file.absolutePath)
                        a=retriever.getScaledFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST,64,64)
                        b=retriever.getScaledFrameAtTime(750_000,MediaMetadataRetriever.OPTION_CLOSEST,64,64)
                        if(a==null||b==null)"decode inconclusive" else if(a.getPixel(32,32)==b.getPixel(32,32))"decoded frames identical" else "two distinct decoded frames"
                    }catch(ex:Exception){"decode failed: "+ex.javaClass.simpleName}
                    finally{a?.recycle();b?.recycle();retriever.release()}
                }
                return "PASS encode/mux · "+w+"×"+h+" @ "+fps+" · "+mime+" · "+samples+" frames · "+file.length()+" bytes\n"+c.name+" · "+((System.nanoTime()-start)/1_000_000)+" ms\n"+decode+"; scene export/playback not tested."
            } finally {e.release()}
        } finally {
            if(display!=E.EGL_NO_DISPLAY){E.eglMakeCurrent(display,E.EGL_NO_SURFACE,E.EGL_NO_SURFACE,E.EGL_NO_CONTEXT);if(surface!=E.EGL_NO_SURFACE)E.eglDestroySurface(display,surface);if(context!=E.EGL_NO_CONTEXT)E.eglDestroyContext(display,context);E.eglTerminate(display);E.eglReleaseThread()}
            if(started)runCatching{mux?.stop()};runCatching{mux?.release()};if(codecStarted)runCatching{codec?.stop()};runCatching{codec?.release()};runCatching{input?.release()};file.delete()
        }
    }
}
