package com.techwadh.store

import android.graphics.Bitmap
import android.opengl.GLES30 as G
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Immutable still for the export job. Retained across Activity recreation only. */
object FrozenPreview {
    @Volatile var bitmap:Bitmap?=null
    /** Called only from the current GL renderer while its context is current. */
    fun render(painter:ScenePainter,frame:Any,look:StudioLook,variant:Int,width:Int,height:Int):Bitmap{
        val oldFramebuffer=IntArray(1);G.glGetIntegerv(G.GL_FRAMEBUFFER_BINDING,oldFramebuffer,0)
        val oldViewport=IntArray(4);G.glGetIntegerv(G.GL_VIEWPORT,oldViewport,0)
        val fb=IntArray(1);val tex=IntArray(1);val depth=IntArray(1)
        try{
            G.glGenFramebuffers(1,fb,0);G.glGenTextures(1,tex,0);G.glGenRenderbuffers(1,depth,0)
            check(fb[0]!=0&&tex[0]!=0&&depth[0]!=0){"Still framebuffer allocation failed"}
            G.glBindFramebuffer(G.GL_FRAMEBUFFER,fb[0])
            G.glBindTexture(G.GL_TEXTURE_2D,tex[0])
            G.glTexImage2D(G.GL_TEXTURE_2D,0,G.GL_RGBA8,width,height,0,G.GL_RGBA,G.GL_UNSIGNED_BYTE,null)
            G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR)
            G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
            G.glFramebufferTexture2D(G.GL_FRAMEBUFFER,G.GL_COLOR_ATTACHMENT0,G.GL_TEXTURE_2D,tex[0],0)
            G.glBindRenderbuffer(G.GL_RENDERBUFFER,depth[0])
            G.glRenderbufferStorage(G.GL_RENDERBUFFER,G.GL_DEPTH_COMPONENT16,width,height)
            G.glFramebufferRenderbuffer(G.GL_FRAMEBUFFER,G.GL_DEPTH_ATTACHMENT,G.GL_RENDERBUFFER,depth[0])
            check(G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER)==G.GL_FRAMEBUFFER_COMPLETE){"Still framebuffer incomplete"}
            painter.draw(frame,width,height,look,variant)
            val bytes=ByteBuffer.allocateDirect(width*height*4).order(ByteOrder.nativeOrder())
            G.glReadPixels(0,0,width,height,G.GL_RGBA,G.GL_UNSIGNED_BYTE,bytes)
            check(G.glGetError()==G.GL_NO_ERROR){"Still pixel read failed"}
            val argb=IntArray(width*height)
            for(y in 0 until height)for(x in 0 until width){
                val i=((height-1-y)*width+x)*4
                argb[y*width+x]=(0xff shl 24) or ((bytes.get(i).toInt() and 255) shl 16) or ((bytes.get(i+1).toInt() and 255) shl 8) or (bytes.get(i+2).toInt() and 255)
            }
            return Bitmap.createBitmap(argb,width,height,Bitmap.Config.ARGB_8888)
        }finally{
            G.glBindFramebuffer(G.GL_FRAMEBUFFER,oldFramebuffer[0])
            G.glBindRenderbuffer(G.GL_RENDERBUFFER,0);G.glBindTexture(G.GL_TEXTURE_2D,0)
            if(depth[0]!=0)G.glDeleteRenderbuffers(1,depth,0)
            if(tex[0]!=0)G.glDeleteTextures(1,tex,0)
            if(fb[0]!=0)G.glDeleteFramebuffers(1,fb,0)
            G.glViewport(oldViewport[0],oldViewport[1],oldViewport[2],oldViewport[3])
        }
    }
}
