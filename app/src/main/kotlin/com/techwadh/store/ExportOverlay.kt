package com.techwadh.store
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.opengl.GLES30 as G
import android.opengl.GLUtils
import com.techwadh.engine.ParticleFrame
import com.techwadh.engine.SquareFrame
import com.techwadh.engine.CubeFrame
import com.techwadh.engine.RailFrame
import com.techwadh.engine.FountainFrame
import com.techwadh.engine.FractalFrame
import com.techwadh.engine.StackFrame
import com.techwadh.engine.DominoFrame
import com.techwadh.engine.SliceFrame

/** Cached transparent overlay texture. Canvas draws Unicode and emoji; GLES composites premultiplied alpha. */
class ExportOverlay(private val w:Int,private val h:Int,private var snapshot:TextLayers.ExportLayers):AutoCloseable{
    private val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    private val canvas=Canvas(bitmap)
    private var program=0;private var texture=0;private var vao=0
    private var lastCounter:String?=null
    fun initialize(){
        val vs=shader(G.GL_VERTEX_SHADER,"""#version 300 es
            out vec2 uv;
            void main(){vec2 p=vec2(float(gl_VertexID & 1),float((gl_VertexID >> 1) & 1));gl_Position=vec4(p*2.0-1.0,0.0,1.0);uv=vec2(p.x,1.0-p.y);}
        """.trimIndent())
        val fs=try{shader(G.GL_FRAGMENT_SHADER,"""#version 300 es
            precision mediump float;in vec2 uv;uniform sampler2D image;out vec4 color;
            void main(){color=texture(image,uv);}
        """.trimIndent())}catch(e:Exception){G.glDeleteShader(vs);throw e}
        program=G.glCreateProgram();G.glAttachShader(program,vs);G.glAttachShader(program,fs);G.glLinkProgram(program);G.glDeleteShader(vs);G.glDeleteShader(fs)
        val status=IntArray(1);G.glGetProgramiv(program,G.GL_LINK_STATUS,status,0);check(status[0]!=0){G.glGetProgramInfoLog(program)}
        G.glGenVertexArrays(1,status,0);vao=status[0];G.glGenTextures(1,status,0);texture=status[0];check(vao!=0&&texture!=0)
        G.glBindTexture(G.GL_TEXTURE_2D,texture)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(G.GL_TEXTURE_2D,0,bitmap,0)
    }
    fun update(value:TextLayers.ExportLayers){if(snapshot!=value){snapshot=value;lastCounter=null}}
    fun draw(frame:Any,index:Int){
        if(snapshot.items.isEmpty())return
        val count=when(frame){
            is SliceFrame->frame.label
            is SquareFrame->"${frame.count} tiles  ·  Level ${frame.depth}"
            is ParticleFrame->"${frame.count} / ${frame.limit} particles  ·  ${frame.hits} hits"
            is DominoFrame->frame.label
            is StackFrame->frame.label
            is FractalFrame->frame.label
            is FountainFrame->java.lang.String.format(java.util.Locale.US,"%.1f m drop · %d marbles · %d launches",frame.height,frame.count,if(frame.mechanical)frame.launches else frame.impacts)
            is RailFrame->java.lang.String.format(java.util.Locale.US,"%d wagons · %.1f km/h · %d turns",frame.wagons,frame.velocity*3.6,frame.turns)
            is CubeFrame->"${frame.rolls} rolls · ${frame.fits} fits · ${frame.phase}"
            else->""
        }
        val dynamic=snapshot.items.any{it.id=="live-counter"}
        if(lastCounter==null||(dynamic&&index%6==0&&lastCounter!=count)){
            bitmap.eraseColor(Color.TRANSPARENT)
            for(item in snapshot.items){
                val m=if(item.id=="live-counter")item.copy(text=count) else item
                OverlayComposition.draw(canvas,OverlayComposition.measure(m,w,h,snapshot.pixelsPerSpAt720*w/720f))
            }
            G.glBindTexture(G.GL_TEXTURE_2D,texture);GLUtils.texSubImage2D(G.GL_TEXTURE_2D,0,0,0,bitmap);lastCounter=count
        }
        G.glUseProgram(program);G.glBindVertexArray(vao);G.glActiveTexture(G.GL_TEXTURE0);G.glBindTexture(G.GL_TEXTURE_2D,texture)
        G.glUniform1i(G.glGetUniformLocation(program,"image"),0)
        G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_ONE,G.GL_ONE_MINUS_SRC_ALPHA)
        G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4);G.glDisable(G.GL_BLEND);G.glBindVertexArray(0)
    }
    private fun shader(type:Int,source:String):Int{val s=G.glCreateShader(type);G.glShaderSource(s,source);G.glCompileShader(s);val v=IntArray(1);G.glGetShaderiv(s,G.GL_COMPILE_STATUS,v,0);if(v[0]==0){val log=G.glGetShaderInfoLog(s);G.glDeleteShader(s);error(log)};return s}
    override fun close(){if(texture!=0)G.glDeleteTextures(1,intArrayOf(texture),0);if(vao!=0)G.glDeleteVertexArrays(1,intArrayOf(vao),0);if(program!=0)G.glDeleteProgram(program);bitmap.recycle()}
}
