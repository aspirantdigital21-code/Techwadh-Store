package com.techwadh.store

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES30 as G
import android.opengl.GLUtils
import com.techwadh.engine.CompressionDesign
import com.techwadh.engine.CompressionFrame
import com.techwadh.engine.CompressionScene
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.random.Random

/** One bounded, batched GLES3 renderer for preview and encoder surfaces.
 * CPU only builds dynamic quad vertices and the small numeric text texture. */
class CompressionPainter:AutoCloseable {
    private val maxVertices=16000
    private val data=ByteBuffer.allocateDirect(maxVertices*9*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var program=0;private var vao=0;private var vbo=0
    private var textProgram=0;private var textVao=0;private var texture=0
    private var map=-1;private var material=-1;private var style=-1;private var shape=-1
    private var image=-1
    private var bitmap:Bitmap?=null
    private var labelKey=""
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL);textAlign=Paint.Align.CENTER}
    private val hsv=FloatArray(3)
    private fun shader(type:Int,src:String):Int{
        val s=G.glCreateShader(type);G.glShaderSource(s,src);G.glCompileShader(s)
        val ok=IntArray(1);G.glGetShaderiv(s,G.GL_COMPILE_STATUS,ok,0)
        if(ok[0]==0){val msg=G.glGetShaderInfoLog(s);G.glDeleteShader(s);error(msg)}
        return s
    }
    private fun link(v:String,f:String):Int{
        val vs=shader(G.GL_VERTEX_SHADER,v)
        val fs=try{shader(G.GL_FRAGMENT_SHADER,f)}catch(e:Exception){G.glDeleteShader(vs);throw e}
        val p=G.glCreateProgram();G.glAttachShader(p,vs);G.glAttachShader(p,fs);G.glLinkProgram(p)
        G.glDeleteShader(vs);G.glDeleteShader(fs)
        val ok=IntArray(1);G.glGetProgramiv(p,G.GL_LINK_STATUS,ok,0)
        if(ok[0]==0){val msg=G.glGetProgramInfoLog(p);G.glDeleteProgram(p);error(msg)}
        return p
    }
    fun initialize(){
        program=link(VERTEX,FRAGMENT);textProgram=link(TEXT_VERTEX,TEXT_FRAGMENT)
        map=G.glGetUniformLocation(program,"uMap");material=G.glGetUniformLocation(program,"uMaterial")
        style=G.glGetUniformLocation(program,"uStyle");shape=G.glGetUniformLocation(program,"uShape")
        image=G.glGetUniformLocation(textProgram,"uImage")
        val n=IntArray(1)
        G.glGenVertexArrays(1,n,0);vao=n[0];G.glGenBuffers(1,n,0);vbo=n[0]
        G.glBindVertexArray(vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,vbo)
        G.glBufferData(G.GL_ARRAY_BUFFER,maxVertices*36,null,G.GL_DYNAMIC_DRAW)
        for(i in 0..3){G.glEnableVertexAttribArray(i);G.glVertexAttribPointer(i,intArrayOf(2,2,4,1)[i],G.GL_FLOAT,false,36,intArrayOf(0,8,16,32)[i])}
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)
        G.glGenVertexArrays(1,n,0);textVao=n[0];G.glGenTextures(1,n,0);texture=n[0]
        check(vao!=0&&vbo!=0&&textVao!=0&&texture!=0)
        G.glBindTexture(G.GL_TEXTURE_2D,texture)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
    }
    private fun mix(a:Int,b:Int,t:Float):Int {
        fun channel(x:Int,y:Int)=(x+(y-x)*t).toInt().coerceIn(0,255)
        return Color.rgb(channel(Color.red(a),Color.red(b)),channel(Color.green(a),Color.green(b)),channel(Color.blue(a),Color.blue(b)))
    }
    private fun hue(h:Float,s:Float,v:Float):Int{
        hsv[0]=((h%360)+360)%360;hsv[1]=s;hsv[2]=v;return Color.HSVToColor(hsv)
    }
    private fun layerColor(d:CompressionDesign,i:Int,n:Int,look:StudioLook):Int{
        val u=i.toFloat()/max(1,n-1)
        if(d.palette==1)return mix(look.first,look.second,u)
        return when(d.material){
            1->mix(0xffb2ebff.toInt(),0xff5974ba.toInt(),u)
            2->mix(0xffffd16a.toInt(),0xffd93522.toInt(),u)
            3->hue(306f+u*190f,.87f,1f)
            4->mix(0xffc8d1cf.toInt(),0xff718993.toInt(),u)
            5->mix(0xffffd596.toInt(),0xff80a8c2.toInt(),u)
            else->hue(u*235f,.9f,1f)
        }
    }
    private fun vertex(x:Double,y:Double,u:Float,v:Float,c:Int,a:Float,k:Int){
        data.put(x.toFloat());data.put(y.toFloat());data.put(u);data.put(v)
        data.put(Color.red(c)/255f);data.put(Color.green(c)/255f);data.put(Color.blue(c)/255f);data.put(a);data.put(k.toFloat())
    }
    private fun quad(x:Double,y:Double,rx:Double,ry:Double,c:Int,a:Float,k:Int,angle:Double=0.0){
        if(data.remaining()<54||rx<=0||ry<=0||a<=0)return
        val co=cos(angle);val si=sin(angle)
        fun p(u:Float,v:Float){vertex(x+u*rx*co-v*ry*si,y+u*rx*si+v*ry*co,u,v,c,a,k)}
        p(-1f,-1f);p(1f,-1f);p(-1f,1f);p(-1f,1f);p(1f,-1f);p(1f,1f)
    }
    fun draw(f:CompressionFrame,w:Int,h:Int,look:StudioLook){
        val d=f.design;val scale=min(w/1.16,h/1.86);val pitch=CompressionScene.pitch(f.health.size)
        G.glDisable(G.GL_DEPTH_TEST);G.glDisable(G.GL_CULL_FACE)
        G.glUseProgram(program);G.glUniform2f(map,(2*scale/w).toFloat(),(2*scale/h).toFloat())
        G.glUniform1i(material,d.material);G.glUniform1i(style,look.style);G.glUniform1i(shape,d.shape)
        data.clear()
        val border=if(d.material==4)0xffced8de.toInt() else mix(0xffa8c6db.toInt(),look.first,.3f)
        quad(.5,.8,.503,.803,border,.17f,5)
        quad(.5,.8,.499,.799,look.background,.96f,5)
        quad(0.0,.8,.0025,.8,border,.8f,5);quad(1.0,.8,.0025,.8,border,.8f,5)
        quad(.5,0.0,.5,.0025,border,.8f,5);quad(.5,1.6,.5,.0025,border,.8f,5)
        for(i in f.cleared until f.health.size){
            val y=CompressionScene.layerY(f.health.size,i)+pitch*.5
            quad(.5,y,.497,pitch*.475,layerColor(d,i,f.health.size,look),1f,0)
        }
        val ceilingColor=if(d.palette==1)mix(look.first,look.second,((sin(f.seconds*.65)+1)*.5).toFloat()) else hue((f.seconds*28).toFloat(),.84f,.94f)
        if(f.ceiling>0f)quad(.5,f.ceiling*.5,.497,f.ceiling*.5,ceilingColor,1f,0)
        val n=d.count;val history=CompressionDesign.trailCounts[d.trail]
        for(i in 0 until n){
            val ballColor=if(d.palette==1)mix(look.first,look.second,((sin(f.seconds*2.4+i)+1)*.5).toFloat()) else hue((f.seconds*95+i*53).toFloat(),.82f,1f)
            for(j in 0 until history){
                val q=(i*history+j)*2;val u=(j+1).toDouble()/history
                quad(f.trail[q].toDouble(),f.trail[q+1].toDouble(),d.radius*(.32+.68*u),d.radius*(.32+.68*u),ballColor,(.38*u*u).toFloat(),2)
            }
            val x=f.balls[i*2].toDouble();val y=f.balls[i*2+1].toDouble()
            if(y<=CompressionScene.HEIGHT+.1){
                quad(x,y,d.radius*1.95,d.radius*1.95,ballColor,.21f,2)
                quad(x,y,d.radius,d.radius,ballColor,1f,1)
            }
        }
        val density=CompressionDesign.particleCounts[d.particles]
        if(density>0)for(b in f.bursts){
            val age=b.age.toDouble();val fade=(1-age/CompressionScene.BURST_LIFE).coerceIn(0.0,1.0)
            val color=layerColor(d,b.layer,f.health.size,look);val rng=Random(b.seed)
            val count=(density*(.65+.35*(b.layer+1)/f.health.size)).toInt()
            for(i in 0 until count){
                val a=rng.nextDouble()*2*PI;val speed=.18+rng.nextDouble()*1.55
                val shard=i%7==0
                val origin=if(shard)rng.nextDouble() else b.x.toDouble()
                val x=origin+cos(a)*speed*age;val y=b.y+sin(a)*speed*age+.44*age*age
                val rad=if(shard).005+rng.nextDouble()*.012 else .0015+rng.nextDouble()*.004
                val rot=rng.nextDouble()*PI+age*(if(i%2==0)6 else -6)
                if(shard)quad(x,y,rad*1.5,rad,color,fade.toFloat(),3,rot)
                else quad(x,y,rad,rad,color,(fade*.9).toFloat(),2)
            }
            if(age<.55){val r=.02+age*1.3;quad(b.x.toDouble(),b.y.toDouble(),r,r,color,((1-age/.55)*.62).toFloat(),4)}
        }
        val count=data.position()/9;data.flip()
        G.glBindVertexArray(vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,vbo)
        G.glBufferSubData(G.GL_ARRAY_BUFFER,0,count*36,data)
        G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_SRC_ALPHA,G.GL_ONE_MINUS_SRC_ALPHA)
        G.glDrawArrays(G.GL_TRIANGLES,0,count);G.glDisable(G.GL_BLEND)
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)
        labels(f,w,h,scale)
    }
    private fun labels(f:CompressionFrame,w:Int,h:Int,scale:Double){
        val bw=min(720,w.coerceAtLeast(1));val bh=(bw.toDouble()*h/w.coerceAtLeast(1)).roundToInt().coerceIn(1,1600)
        val fresh=bitmap?.width!=bw||bitmap?.height!=bh
        if(fresh){bitmap?.recycle();bitmap=Bitmap.createBitmap(bw,bh,Bitmap.Config.ARGB_8888);labelKey=""}
        val b=checkNotNull(bitmap)
        val key=f.variant.toString()+":"+f.parameter+":"+f.cleared+":"+f.health.joinToString(",")+":"+w+":"+h
        G.glActiveTexture(G.GL_TEXTURE0);G.glBindTexture(G.GL_TEXTURE_2D,texture)
        if(key!=labelKey){
            labelKey=key;b.eraseColor(Color.TRANSPARENT);val c=Canvas(b)
            val s=scale*bw/w
            val sy=scale*bh/h
            val pitch=CompressionScene.pitch(f.health.size)
            for(i in f.cleared until f.health.size){
                val y=bh*.5+(CompressionScene.layerY(f.health.size,i)+pitch*.5-.8)*sy
                paint.color=if(f.design.material==4)0xff10212c.toInt() else Color.WHITE
                paint.setShadowLayer(1.1f,0f,.6f,0x80000000.toInt())
                paint.textSize=(pitch*sy*.49).toFloat().coerceAtLeast(6f)
                val label=f.health[i].toString()
                val width=paint.measureText(label);if(width>s*.86)paint.textSize=(paint.textSize*s*.86/width).toFloat()
                c.drawText(label,bw*.5f,(y-(paint.ascent()+paint.descent())*.5).toFloat(),paint)
            }
            if(fresh)GLUtils.texImage2D(G.GL_TEXTURE_2D,0,b,0)else GLUtils.texSubImage2D(G.GL_TEXTURE_2D,0,0,0,b)
        }
        G.glUseProgram(textProgram);G.glUniform1i(image,0);G.glBindVertexArray(textVao)
        G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_ONE,G.GL_ONE_MINUS_SRC_ALPHA)
        G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4);G.glDisable(G.GL_BLEND);G.glBindVertexArray(0)
    }
    override fun close(){
        if(texture!=0)G.glDeleteTextures(1,intArrayOf(texture),0)
        if(vbo!=0)G.glDeleteBuffers(1,intArrayOf(vbo),0)
        if(vao!=0)G.glDeleteVertexArrays(1,intArrayOf(vao),0)
        if(textVao!=0)G.glDeleteVertexArrays(1,intArrayOf(textVao),0)
        if(program!=0)G.glDeleteProgram(program)
        if(textProgram!=0)G.glDeleteProgram(textProgram)
        texture=0;vbo=0;vao=0;textVao=0;program=0;textProgram=0;bitmap?.recycle();bitmap=null;labelKey=""
    }
    companion object {
        private val VERTEX="""
            #version 300 es
            precision highp float;
            precision highp int;
            layout(location=0) in vec2 aPos;
            layout(location=1) in vec2 aLocal;
            layout(location=2) in vec4 aColor;
            layout(location=3) in float aKind;
            uniform vec2 uMap;
            out vec2 vLocal;out vec4 vColor;flat out int vKind;
            void main(){vLocal=aLocal;vColor=aColor;vKind=int(aKind+.5);gl_Position=vec4((aPos.x-.5)*uMap.x,(.8-aPos.y)*uMap.y,0.,1.);}
        """.trimIndent()
        private val FRAGMENT="""
            #version 300 es
            precision highp float;
            precision highp int;
            in vec2 vLocal;in vec4 vColor;flat in int vKind;
            uniform int uMaterial,uStyle,uShape;
            out vec4 frag;
            void main(){
                vec2 p=vLocal;vec3 c=vColor.rgb;float a=vColor.a;
                float r=length(p);float edge=max(abs(p.x),abs(p.y));
                if(vKind==0){
                    float rim=smoothstep(.91,.995,edge);
                    float light=clamp(.5-.5*p.y,0.,1.);
                    vec3 face=c*(.29+.2*light);
                    if(uMaterial==1)face=mix(c*.31,c*.78,pow(light,4.))+vec3(.12)*exp(-pow((p.y+.62)*14.,2.));
                    if(uMaterial==2)face=c*(.25+.55*light)+vec3(.18,.035,.0)*sin(p.x*12.+p.y*5.);
                    if(uMaterial==3)face=c*(.23+.27*light)+vec3(.1,.02,.22)*pow(.5+.5*sin(p.x*18.+p.y*4.),7.);
                    if(uMaterial==4)face=mix(c,vec3(.94),.28);
                    if(uMaterial==5)face=c*(.3+.65*light)+vec3(.24)*exp(-pow((p.y+.25)*4.,2.));
                    if(uStyle==1)face=mix(face,c*.55,.45);
                    if(uStyle==3)rim=max(rim,.28*pow(edge,8.));
                    if(uStyle==4)face*=.45;
                    c=mix(face,min(vec3(1.),c*1.2+.08),rim);
                }else if(vKind==1){
                    if(uShape==1)r=abs(p.x)+abs(p.y);
                    if(uShape==2)r=max(abs(p.y),abs(p.x)*.866+abs(p.y)*.5);
                    a*=1.-smoothstep(.88,1.,r);
                    float z=sqrt(max(0.,1.-min(1.,r*r)));
                    float spec=exp(-dot(p+vec2(.28,.35),p+vec2(.28,.35))*13.);
                    c=c*(.55+.4*z)+vec3(.72)*spec;
                }else if(vKind==2){
                    a*=max(0.,1.-r)*max(0.,1.-r);
                }else if(vKind==3){
                    float polygon=max(abs(p.x)*.75+abs(p.y)*.25,abs(p.y)*.9);
                    a*=1.-smoothstep(.7,1.,polygon);c*=.7+.3*(1.-p.y);
                }else if(vKind==4){
                    a*=exp(-pow((r-.89)*25.,2.))*(1.-smoothstep(.97,1.,r));
                }
                frag=vec4(clamp(c,0.,1.),clamp(a,0.,1.));
            }
        """.trimIndent()
        private val TEXT_VERTEX="""
            #version 300 es
            out vec2 uv;
            void main(){vec2 p=vec2(float(gl_VertexID&1),float((gl_VertexID>>1)&1));uv=vec2(p.x,1.-p.y);gl_Position=vec4(p*2.-1.,0.,1.);}
        """.trimIndent()
        private val TEXT_FRAGMENT="""
            #version 300 es
            precision mediump float;
            in vec2 uv;uniform sampler2D uImage;out vec4 frag;
            void main(){frag=texture(uImage,uv);}
        """.trimIndent()
    }
}
