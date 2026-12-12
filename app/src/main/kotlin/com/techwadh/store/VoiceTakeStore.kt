package com.techwadh.store

import android.content.Context
import android.util.AtomicFile
import com.techwadh.engine.VoiceMix
import java.io.File

/** One private, local narration take per scene. A failed replacement preserves the old take. */
object VoiceTakeStore {
    fun file(context:Context,scene:String):File{
        require(scene in listOf("recursive-squares","multiplication-reactor"))
        return File(context.filesDir,"voice-"+scene+".wav")
    }
    @Synchronized fun load(context:Context,scene:String):ShortArray?{
        val f=AtomicFile(file(context,scene))
        if(!f.baseFile.exists()&&!File(f.baseFile.path+".bak").exists())return null
        val bytes=f.openRead().use{input->
            val length=input.channel.size()
            require(length in 46L..(44L+VoiceMix.MAX_SAMPLES*2L))
            val out=ByteArray(length.toInt());var n=0
            while(n<out.size){val k=input.read(out,n,out.size-n);check(k>0);n+=k};out
        }
        return VoiceMix.decodeWav(bytes)
    }
    @Synchronized fun save(context:Context,scene:String,pcm:ShortArray){
        val f=AtomicFile(file(context,scene));val data=VoiceMix.encodeWav(pcm);val stream=f.startWrite()
        try{stream.write(data);f.finishWrite(stream)}catch(e:Throwable){f.failWrite(stream);throw e}
    }
    @Synchronized fun delete(context:Context,scene:String){AtomicFile(file(context,scene)).delete()}
}
