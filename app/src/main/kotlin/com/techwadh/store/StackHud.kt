package com.techwadh.store
import android.graphics.*
import android.opengl.GLES30 as G
import android.opengl.GLUtils
import com.techwadh.engine.StackFrame
import com.techwadh.engine.StackDesign
import kotlin.math.*

/** Native game HUD rendered into the same GL frame in preview and export. */
class StackHud:AutoCloseable{
    private var program=0;private var vao=0;private var texture=0
    private var bitmap:Bitmap?=null;private var key=""
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    fun initialize(){
        fun shader(type:Int,src:String):Int{
            val id=G.glCreateShader(type);G.glShaderSource(id,src);G.glCompileShader(id)
            val ok=IntArray(1);G.glGetShaderiv(id,G.GL_COMPILE_STATUS,ok,0);check(ok[0]!=0){G.glGetShaderInfoLog(id)};return id
        }
        val v=shader(G.GL_VERTEX_SHADER,"""#version 300 es
            out vec2 uv;
            void main(){vec2 p=vec2(float(gl_VertexID&1),float((gl_VertexID>>1)&1));uv=vec2(p.x,1.0-p.y);gl_Position=vec4(p*2.0-1.0,0.0,1.0);}
        """.trimIndent())
        val f=shader(G.GL_FRAGMENT_SHADER,"""#version 300 es
            precision mediump float;
            in vec2 uv;uniform sampler2D image;out vec4 color;
            void main(){color=texture(image,uv);}
        """.trimIndent())
        program=G.glCreateProgram();G.glAttachShader(program,v);G.glAttachShader(program,f);G.glLinkProgram(program);G.glDeleteShader(v);G.glDeleteShader(f)
        val n=IntArray(1);G.glGetProgramiv(program,G.GL_LINK_STATUS,n,0);check(n[0]!=0){G.glGetProgramInfoLog(program)}
        G.glGenVertexArrays(1,n,0);vao=n[0];G.glGenTextures(1,n,0);texture=n[0]
        G.glBindTexture(G.GL_TEXTURE_2D,texture)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
    }
    fun draw(f:StackFrame,w:Int,h:Int){
        val bw=min(720,w.coerceAtLeast(1));val bh=(bw.toDouble()*h/w.coerceAtLeast(1)).roundToInt().coerceIn(1,1600)
        val new=bitmap?.width!=bw||bitmap?.height!=bh
        if(new){bitmap?.recycle();bitmap=Bitmap.createBitmap(bw,bh,Bitmap.Config.ARGB_8888);key=""}
        val b=checkNotNull(bitmap)
        val charge=if(f.power>0)f.power/StackDesign.POWER_TIME else f.charge/StackDesign.CHARGE
        val token="${f.level}:${f.total}:${f.score}:${f.cleared}:${f.status}:${f.automatic}:${(charge*60).toInt()}:${f.power>0}"
        G.glActiveTexture(G.GL_TEXTURE0);G.glBindTexture(G.GL_TEXTURE_2D,texture)
        if(token!=key){
            key=token;b.eraseColor(Color.TRANSPARENT)
            val c=Canvas(b);val scale=min(bw/480f,bh/410f);c.scale(scale,scale)
            val W=bw/scale;val H=bh/scale
            fun rect(x:Float,y:Float,r:Float,bot:Float,col:Int,radius:Float){paint.color=col;paint.style=Paint.Style.FILL;c.drawRoundRect(x,y,r,bot,radius,radius,paint)}
            fun text(s:String,x:Float,y:Float,size:Float,col:Int=Color.WHITE){paint.style=Paint.Style.FILL;paint.color=col;paint.textSize=size;paint.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL);paint.textAlign=Paint.Align.CENTER;c.drawText(s,x,y,paint)}
            val dark=0xd9172536.toInt();val green=0xff65e1ca.toInt();val fire=0xffffad42.toInt()
            rect(W*.12f,14f,W*.88f,100f,dark,18f)
            text("LEVEL ${f.level}",W*.24f,42f,17f);text("${f.score}",W*.50f,48f,30f);text("NEXT ${f.level+1}",W*.76f,42f,17f)
            rect(W*.17f,67f,W*.83f,75f,0xff3a4b5e.toInt(),4f)
            if(f.cleared>0)rect(W*.17f,67f,W*(.17f+.66f*f.cleared/f.total),75f,green,4f)
            text("${f.cleared} / ${f.total} LAYERS",W*.5f,91f,11f,0xffd1e2ed.toInt())
            val cx=W-49;val cy=134f;paint.style=Paint.Style.FILL;paint.color=dark;c.drawCircle(cx,cy,29f,paint)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=4f;paint.color=0xff506277.toInt();c.drawCircle(cx,cy,24f,paint)
            paint.color=if(f.power>0)fire else green;paint.strokeCap=Paint.Cap.ROUND
            c.drawArc(cx-24,cy-24,cx+24,cy+24,-90f,(charge*360).toFloat(),false,paint)
            text(if(f.power>0){if(f.power<.4)"!" else "FIRE"}else "POWER",cx,cy+4,10f)
            if(f.status!=0){
                rect(W*.10f,H*.43f,W*.90f,H*.60f,dark,20f)
                text(if(f.status==2)"LEVEL COMPLETE" else "STACK CRASH",W*.5f,H*.49f,24f,if(f.status==2)green else fire)
                text(if(f.automatic)"Next run automatically" else  if(f.status==2)"Tap to continue" else "Tap to retry",W*.5f,H*.55f,17f)
            }
            rect(W*.12f,H-47,W*.88f,H-14,dark,14f)
            text(if(f.automatic)"AUTO · CINEMATIC RUN" else  "HOLD TO SMASH  •  RELEASE TO BOUNCE",W*.5f,H-25,if(f.automatic)15f else 12f)
            if(new)GLUtils.texImage2D(G.GL_TEXTURE_2D,0,b,0)else GLUtils.texSubImage2D(G.GL_TEXTURE_2D,0,0,0,b)
        }
        G.glUseProgram(program);G.glBindVertexArray(vao);G.glUniform1i(G.glGetUniformLocation(program,"image"),0)
        G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_ONE,G.GL_ONE_MINUS_SRC_ALPHA);G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4);G.glDisable(G.GL_BLEND);G.glBindVertexArray(0)
    }
    override fun close(){if(texture!=0)G.glDeleteTextures(1,intArrayOf(texture),0);if(vao!=0)G.glDeleteVertexArrays(1,intArrayOf(vao),0);if(program!=0)G.glDeleteProgram(program);texture=0;vao=0;program=0;bitmap?.recycle();bitmap=null}
}
