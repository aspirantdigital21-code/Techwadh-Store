package com.techwadh.store

import android.graphics.Color
import android.opengl.GLES30 as G
import com.techwadh.engine.FractalFrame
import com.techwadh.engine.FractalRoutes as R
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** Actual nonperiodic Mandelbrot perturbation. A float texture stores the
 * high-precision reference orbit; each pixel independently iterates its delta.
 * New captures render at full requested export resolution. */
class CinematicFractalPainter(private val preview:Boolean):AutoCloseable{
    private var program=0;private var vao=0
    private val textures=IntArray(5)
    private val sizes=IntArray(5)
    private var fbo=0;private var colorTarget=0;private var targetW=0;private var targetH=0
    private var uOrbit=-1;private var uSize=-1;private var uLimit=-1;private var uSpan=-1;private var uOffset=-1
    private var uAspect=-1;private var uAngle=-1;private var uMirror=-1;private var uPhase=-1;private var uOpacity=-1
    private var uFamily=-1;private var uStyle=-1;private var uA=-1;private var uB=-1;private var uBg=-1
    private fun shader(kind:Int,src:String):Int{
        val s=G.glCreateShader(kind);G.glShaderSource(s,src);G.glCompileShader(s)
        val ok=IntArray(1);G.glGetShaderiv(s,G.GL_COMPILE_STATUS,ok,0)
        if(ok[0]==0){val log=G.glGetShaderInfoLog(s);G.glDeleteShader(s);error(log)}
        return s
    }
    fun initialize(){
        val v=shader(G.GL_VERTEX_SHADER,VERTEX)
        val f=try{shader(G.GL_FRAGMENT_SHADER,FRAGMENT)}catch(e:Exception){G.glDeleteShader(v);throw e}
        program=G.glCreateProgram();G.glAttachShader(program,v);G.glAttachShader(program,f);G.glLinkProgram(program)
        G.glDeleteShader(v);G.glDeleteShader(f)
        val ok=IntArray(1);G.glGetProgramiv(program,G.GL_LINK_STATUS,ok,0);check(ok[0]!=0){G.glGetProgramInfoLog(program)}
        fun loc(s:String)=G.glGetUniformLocation(program,s)
        uOrbit=loc("uOrbit");uSize=loc("uSize");uLimit=loc("uLimit");uSpan=loc("uSpan");uOffset=loc("uOffset")
        uAspect=loc("uAspect");uAngle=loc("uAngle");uMirror=loc("uMirror");uPhase=loc("uPhase");uOpacity=loc("uOpacity")
        uFamily=loc("uFamily");uStyle=loc("uStyle");uA=loc("uA");uB=loc("uB");uBg=loc("uBg")
        G.glGenVertexArrays(1,ok,0);vao=ok[0];check(vao!=0)
    }
    private fun orbitTexture(route:Int){
        G.glActiveTexture(G.GL_TEXTURE0)
        if(textures[route]==0){
            val o=R.orbit(route);val id=IntArray(1);G.glGenTextures(1,id,0);check(id[0]!=0)
            textures[route]=id[0];sizes[route]=o.size
            G.glBindTexture(G.GL_TEXTURE_2D,id[0])
            G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_NEAREST)
            G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_NEAREST)
            G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE)
            G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
            // 1024 x 3, RG32F: minimum GLES3 texture-size limits are sufficient.
            val data=ByteBuffer.allocateDirect(1024*3*2*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            data.put(o.xy);while(data.hasRemaining())data.put(0f);data.flip()
            G.glTexImage2D(G.GL_TEXTURE_2D,0,G.GL_RG32F,1024,3,0,G.GL_RG,G.GL_FLOAT,data)
            check(G.glGetError()==G.GL_NO_ERROR){"Fractal orbit texture upload failed"}
        }else G.glBindTexture(G.GL_TEXTURE_2D,textures[route])
    }
    private fun color(loc:Int,c:Int)=G.glUniform3f(loc,Color.red(c)/255f,Color.green(c)/255f,Color.blue(c)/255f)
    private fun target(w:Int,h:Int){
        if(targetW==w&&targetH==h&&fbo!=0)return
        releaseTarget()
        val id=IntArray(1);G.glGenTextures(1,id,0);colorTarget=id[0]
        G.glBindTexture(G.GL_TEXTURE_2D,colorTarget)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
        G.glTexImage2D(G.GL_TEXTURE_2D,0,G.GL_RGBA8,w,h,0,G.GL_RGBA,G.GL_UNSIGNED_BYTE,null)
        G.glGenFramebuffers(1,id,0);fbo=id[0];check(fbo!=0&&colorTarget!=0)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER,fbo)
        G.glFramebufferTexture2D(G.GL_FRAMEBUFFER,G.GL_COLOR_ATTACHMENT0,G.GL_TEXTURE_2D,colorTarget,0)
        check(G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER)==G.GL_FRAMEBUFFER_COMPLETE){"Fractal preview framebuffer incomplete"}
        targetW=w;targetH=h
    }
    private fun releaseTarget(){
        if(fbo!=0)G.glDeleteFramebuffers(1,intArrayOf(fbo),0)
        if(colorTarget!=0)G.glDeleteTextures(1,intArrayOf(colorTarget),0)
        fbo=0;colorTarget=0;targetW=0;targetH=0
    }
    private fun drawView(v:R.View,aspect:Float,phase:Float,alpha:Float,look:StudioLook){
        orbitTexture(v.route)
        G.glUniform1i(uFamily,R.routes[v.route].family);G.glUniform1i(uOrbit,0);G.glUniform1i(uSize,sizes[v.route]);G.glUniform1i(uLimit,v.iterations)
        G.glUniform1f(uSpan,v.span.toFloat());G.glUniform2f(uOffset,v.x.toFloat(),v.y.toFloat())
        G.glUniform1f(uAspect,aspect);G.glUniform1f(uAngle,v.angle.toFloat());G.glUniform1f(uMirror,if(v.mirror)-1f else 1f)
        G.glUniform1f(uPhase,phase);G.glUniform1f(uOpacity,alpha);G.glUniform1i(uStyle,look.style)
        color(uA,look.first);color(uB,look.second);color(uBg,look.background)
        G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4)
    }
    fun draw(f:FractalFrame,width:Int,height:Int,look:StudioLook){
        val shot=R.shot(f.variant,f.seconds,f.rate,f.version)
        val bound=IntArray(1);G.glGetIntegerv(G.GL_FRAMEBUFFER_BINDING,bound,0)
        // Cap preview pixel work at the approximate reference-video resolution.
        // Export is not downscaled. On-device speed is measured separately.
        val scale=if(preview)min(1.0,sqrt(480.0*854/(width.toDouble()*height))) else 1.0
        val w=(width*scale).roundToInt().coerceAtLeast(1);val h=(height*scale).roundToInt().coerceAtLeast(1)
        val reduced=w!=width||h!=height
        if(reduced){target(w,h);G.glBindFramebuffer(G.GL_FRAMEBUFFER,fbo)}
        G.glViewport(0,0,w,h);G.glDisable(G.GL_DEPTH_TEST);G.glDisable(G.GL_CULL_FACE);G.glDisable(G.GL_BLEND)
        G.glUseProgram(program);G.glBindVertexArray(vao)
        val aspect=width.toFloat()/height.coerceAtLeast(1);val phase=f.phase.toFloat()
        val previous=shot.previous
        if(previous!=null){
            drawView(previous,aspect,phase,1f,look)
            G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_SRC_ALPHA,G.GL_ONE_MINUS_SRC_ALPHA)
        }
        drawView(shot.current,aspect,phase,shot.mix.toFloat(),look)
        G.glDisable(G.GL_BLEND);G.glBindVertexArray(0);G.glBindTexture(G.GL_TEXTURE_2D,0)
        if(reduced){
            G.glBindFramebuffer(G.GL_READ_FRAMEBUFFER,fbo);G.glBindFramebuffer(G.GL_DRAW_FRAMEBUFFER,bound[0])
            G.glBlitFramebuffer(0,0,w,h,0,0,width,height,G.GL_COLOR_BUFFER_BIT,G.GL_LINEAR)
            G.glBindFramebuffer(G.GL_FRAMEBUFFER,bound[0]);G.glViewport(0,0,width,height)
        }
    }
    override fun close(){
        releaseTarget()
        G.glDeleteTextures(textures.size,textures,0);textures.fill(0);sizes.fill(0)
        if(vao!=0)G.glDeleteVertexArrays(1,intArrayOf(vao),0)
        if(program!=0)G.glDeleteProgram(program)
        vao=0;program=0
    }
    companion object{
        private val VERTEX="""
            #version 300 es
            precision highp float;
            precision highp int;
            out vec2 vPoint;
            void main(){
                vec2 p=vec2(float(gl_VertexID&1),float((gl_VertexID>>1)&1))*2.0-1.0;
                vPoint=p*.5;gl_Position=vec4(p,0.0,1.0);
            }
        """.trimIndent()
        private val FRAGMENT="""
            #version 300 es
            precision highp float;
            precision highp int;
            uniform highp sampler2D uOrbit;
            uniform int uSize,uLimit,uStyle,uFamily;
            uniform float uSpan,uAspect,uAngle,uMirror,uPhase,uOpacity;
            uniform vec2 uOffset;
            uniform vec3 uA,uB,uBg;
            in vec2 vPoint;
            out vec4 frag;
            vec2 cmul(vec2 a,vec2 b){return vec2(a.x*b.x-a.y*b.y,a.x*b.y+a.y*b.x);}
            float sizeOf(vec2 a){return max(abs(a.x),abs(a.y));}
            vec2 refAt(int k){return texelFetch(uOrbit,ivec2(k&1023,k>>10),0).rg;}
            vec3 palette(float n){
                float t=fract(n*.105+uPhase);
                vec3 rainbow=.50+.50*cos(6.2831853*(t+vec3(0.0,.67,.33)));
                float wave=.5+.5*cos(6.2831853*(n*.28+uPhase));
                float shine=pow(wave,6.0);
                vec3 c=mix(rainbow*.30,mix(rainbow,vec3(1.0),shine*.75),.35+.65*wave);
                if(uStyle==1)c=mix(uA,uB,wave);
                else if(uStyle==2)c=mix(uA*.12,mix(uB,vec3(1.0),shine),pow(wave,.65));
                else if(uStyle==3)c=mix(uBg,mix(uA,uB,t),smoothstep(.06,.8,wave));
                else if(uStyle==4)c=mix(vec3(.012),mix(uA,uB,t),smoothstep(.55,.75,wave));
                else c=mix(c,mix(uA,uB,t),.12);
                return clamp(c,0.0,1.0);
            }
            void main(){
                vec2 p=vPoint*vec2(uAspect,uMirror);
                float ca=cos(uAngle),sa=sin(uAngle);
                vec2 dc=(mat2(ca,sa,-sa,ca)*p+uOffset)*uSpan;
                vec2 d=vec2(0.0),z=vec2(0.0),Z=refAt(0);
                int k=0,count=0;bool escaped=false;
                for(int i=0;i<2400;i++){
                    if(i>=uLimit)break;
                    vec2 q;
                    if(uFamily==2){
                        vec2 dd=cmul(d,d);
                        q=3.0*cmul(cmul(Z,Z),d)+3.0*cmul(Z,dd)+cmul(dd,d);
                    }else{
                        q=2.0*cmul(Z,d)+cmul(d,d);
                        if(uFamily==1){
                            float a=Z.x*Z.y,b=q.y*.5;
                            q.y=2.0*(a>=0.0?(a+b>=0.0?b:-2.0*a-b):(a+b>0.0?2.0*a+b:-b));
                        }
                    }
                    d=q+dc;
                    k++;Z=refAt(k);z=Z+d;count=i+1;
                    if(dot(z,z)>256.0){escaped=true;break;}
                    if(k>=uSize-1||sizeOf(z)<sizeOf(d)){d=z;k=0;Z=vec2(0.0);}
                }
                if(!escaped){frag=vec4(mix(uBg,uB,.12),uOpacity);return;}
                float n=float(count)+1.0-log2(max(log2(length(z)),1.0))/(uFamily==2?1.5849625:1.0);
                if(uFamily!=0)n=14.0*log(1.0+n)+.038*n;
                frag=vec4(palette(n),uOpacity);
            }
        """.trimIndent()
    }
}
