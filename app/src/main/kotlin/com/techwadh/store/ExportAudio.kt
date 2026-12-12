package com.techwadh.store

import android.media.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Sequential AAC-LC encoding and lossless remux. No microphone or screen capture. */
object ExportAudio {
    fun encode(totalSamples:Int,rate:Int,file:File,checkCancel:()->Unit,read:(Int,Int)->ShortArray){
        val c=MediaCodec.createEncoderByType("audio/mp4a-latm")
        var m:MediaMuxer?=null;var started=false;var codecStarted=false
        try {
            val f=MediaFormat.createAudioFormat("audio/mp4a-latm",rate,1).apply{
                setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE,128000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,8192)
            }
            c.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);c.start();codecStarted=true
            val mux=MediaMuxer(file.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);m=mux
            val info=MediaCodec.BufferInfo();var offset=0;var inputEos=false;var outputEos=false;var track=-1;var written=0;var lastPts=-1L
            var idle=System.nanoTime()
            while(!outputEos){
                checkCancel();var progress=false
                if(!inputEos){
                    val i=c.dequeueInputBuffer(5000)
                    if(i>=0){
                        val b=checkNotNull(c.getInputBuffer(i));b.clear();b.order(ByteOrder.LITTLE_ENDIAN)
                        val n=minOf(b.remaining()/2,4096,totalSamples-offset)
                        val pts=offset*1_000_000L/rate
                        if(offset==totalSamples){c.queueInputBuffer(i,0,0,pts,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEos=true}
                        else{check(n>0);val pcm=read(offset,n);check(pcm.size==n);for(k in 0 until n)b.putShort(pcm[k]);c.queueInputBuffer(i,0,n*2,pts,0);offset+=n}
                        progress=true
                    }
                }
                val i=c.dequeueOutputBuffer(info,5000)
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){check(!started);track=mux.addTrack(c.outputFormat);mux.start();started=true;progress=true}
                else if(i>=0){
                    try{
                        if(info.size>0&&info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0){
                            check(started&&info.presentationTimeUs>=0&&info.presentationTimeUs>lastPts){"Invalid AAC timestamps"}
                            val b=checkNotNull(c.getOutputBuffer(i));b.position(info.offset);b.limit(info.offset+info.size)
                            mux.writeSampleData(track,b,info);lastPts=info.presentationTimeUs;written++
                        }
                        outputEos=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0
                    }finally{c.releaseOutputBuffer(i,false)}
                    progress=true
                }
                if(progress)idle=System.nanoTime()
                check(System.nanoTime()-idle<15_000_000_000L){"AAC encoder stalled"}
            }
            check(started&&written>0&&offset==totalSamples){"AAC track incomplete"}
            mux.stop();started=false
        }finally{
            if(started)runCatching{m?.stop()};runCatching{m?.release()};if(codecStarted)runCatching{c.stop()};runCatching{c.release()}
        }
    }
    fun combine(video:File,audio:File,out:File,checkCancel:()->Unit){
        val v=MediaExtractor();val a=MediaExtractor();var mux:MediaMuxer?=null;var started=false
        try{
            v.setDataSource(video.absolutePath);a.setDataSource(audio.absolutePath)
            check(v.trackCount==1&&a.trackCount==1)
            val m=MediaMuxer(out.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);mux=m
            val vt=m.addTrack(v.getTrackFormat(0));val at=m.addTrack(a.getTrackFormat(0));v.selectTrack(0);a.selectTrack(0)
            m.start();started=true
            val buffer=ByteBuffer.allocateDirect(8*1024*1024);val info=MediaCodec.BufferInfo()
            while(v.sampleTime>=0||a.sampleTime>=0){
                checkCancel()
                val videoNext=a.sampleTime<0||(v.sampleTime>=0&&v.sampleTime<=a.sampleTime)
                val e=if(videoNext)v else a
                buffer.clear();val n=e.readSampleData(buffer,0);check(n in 1..buffer.capacity()){"Invalid remux sample"}
                val flags=if(e.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC!=0)MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                info.set(0,n,e.sampleTime,flags);buffer.position(0);buffer.limit(n)
                m.writeSampleData(if(videoNext)vt else at,buffer,info);e.advance()
            }
            m.stop();started=false
        }finally{if(started)runCatching{mux?.stop()};runCatching{mux?.release()};v.release();a.release()}
    }
    fun validate(file:File,expectedAudio:Boolean,seconds:Int){
        val e=MediaExtractor()
        try{
            e.setDataSource(file.absolutePath);check(e.trackCount==if(expectedAudio)2 else 1)
            if(!expectedAudio)return
            val tracks=(0 until e.trackCount).filter{e.getTrackFormat(it).getString(MediaFormat.KEY_MIME)=="audio/mp4a-latm"}
            check(tracks.size==1){"AAC track missing"}
            val f=e.getTrackFormat(tracks.single());check(f.getInteger(MediaFormat.KEY_SAMPLE_RATE)==48000&&f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==1)
            e.selectTrack(tracks.single());var n=0;var last=-1L;var first=-1L
            while(e.sampleTime>=0){val t=e.sampleTime;if(n==0)first=t;check(t>last);last=t;n++;if(!e.advance())break}
            check(n>0&&first in 0..100_000L&&kotlin.math.abs(last-seconds*1_000_000L)<=150_000L){"AAC timeline duration mismatch"}
        }finally{e.release()}
    }
}
