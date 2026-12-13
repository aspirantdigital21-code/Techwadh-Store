package com.techwadh.store

import android.opengl.GLES30 as G
import android.graphics.Color
import com.techwadh.engine.FractalDesign
import com.techwadh.engine.FractalFrame

/** Full-screen quadratic perturbation renderer. No raster assets.
 * Reference orbit is constant per preset; only the relative view changes. */
class FractalPainter(private val preview:Boolean=false):AutoCloseable {
    private var cinematic:CinematicFractalPainter?=null
    private var program=0;private var vao=0;private var cached=-1
    private var uOrbit=-1;private var uPre=-1;private var uSize=-1;private var uSpan=-1
    private var uOffset=-1;private var uAspect=-1;private var uPhase=-1;private var uStyle=-1
    private var uA=-1;private var uB=-1;private var uBg=-1
    private fun shader(kind:Int,src:String):Int{
        val s=G.glCreateShader(kind);G.glShaderSource(s,src);G.glCompileShader(s)
        val ok=IntArray(1);G.glGetShaderiv(s,G.GL_COMPILE_STATUS,ok,0)
        if(ok[0]==0){val log=G.glGetShaderInfoLog(s);G.glDeleteShader(s);error(log)};return s
    }
    fun initialize(){
        val v=shader(G.GL_VERTEX_SHADER,VERTEX)
        val f=try{shader(G.GL_FRAGMENT_SHADER,FRAGMENT)}catch(e:Exception){G.glDeleteShader(v);throw e}
        program=G.glCreateProgram();G.glAttachShader(program,v);G.glAttachShader(program,f);G.glLinkProgram(program);G.glDeleteShader(v);G.glDeleteShader(f)
        val ok=IntArray(1);G.glGetProgramiv(program,G.GL_LINK_STATUS,ok,0);check(ok[0]!=0){G.glGetProgramInfoLog(program)}
        fun loc(name:String)=G.glGetUniformLocation(program,name)
        uOrbit=loc("uOrbit[0]");uPre=loc("uPre");uSize=loc("uSize");uSpan=loc("uSpan");uOffset=loc("uOffset");uAspect=loc("uAspect")
        uPhase=loc("uPhase");uStyle=loc("uStyle");uA=loc("uA");uB=loc("uB");uBg=loc("uBg")
        G.glGenVertexArrays(1,ok,0);vao=ok[0];check(vao!=0)
    }
    private fun color(loc:Int,c:Int)=G.glUniform3f(loc,Color.red(c)/255f,Color.green(c)/255f,Color.blue(c)/255f)
    fun draw(f:FractalFrame,width:Int,height:Int,look:StudioLook){
        if(f.version>=2){
            val p=cinematic?:CinematicFractalPainter(preview).also{new->try{new.initialize();cinematic=new}catch(e:Exception){new.close();throw e}}
            p.draw(f,width,height,look);return
        }
        G.glDisable(G.GL_DEPTH_TEST);G.glDisable(G.GL_BLEND);G.glUseProgram(program);G.glBindVertexArray(vao)
        if(cached!=f.variant){
            val o=FractalDesign.orbit(f.variant)
            G.glUniform2fv(uOrbit,5,o.points,0);G.glUniform1i(uPre,o.pre);G.glUniform1i(uSize,o.size);cached=f.variant
        }
        val off=FractalDesign.centerOffset(f.variant,f.depth)
        G.glUniform1f(uSpan,f.span.toFloat());G.glUniform2f(uOffset,off.first.toFloat(),off.second.toFloat())
        G.glUniform1f(uAspect,width.toFloat()/height.coerceAtLeast(1));G.glUniform1f(uPhase,f.phase.toFloat())
        G.glUniform1i(uStyle,look.style);color(uA,look.first);color(uB,look.second);color(uBg,look.background)
        G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4);G.glBindVertexArray(0)
    }
    override fun close(){
        cinematic?.close();cinematic=null
        if(vao!=0)G.glDeleteVertexArrays(1,intArrayOf(vao),0)
        if(program!=0)G.glDeleteProgram(program);vao=0;program=0;cached=-1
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
            uniform vec2 uOrbit[5];
            uniform int uPre,uSize,uStyle;
            uniform float uSpan,uAspect,uPhase;
            uniform vec2 uOffset;
            uniform vec3 uA,uB,uBg;
            in vec2 vPoint;
            out vec4 frag;
            vec2 cmul(vec2 a,vec2 b){return vec2(a.x*b.x-a.y*b.y,a.x*b.y+a.y*b.x);}
            float sizeOf(vec2 a){return max(abs(a.x),abs(a.y));}
            vec3 palette(float n){
                float t=fract(n*.078+uPhase);
                vec3 rainbow=.5+.5*cos(6.2831853*(t+vec3(0.0,.67,.33)));
                float bands=.5+.5*cos(6.2831853*(n*.21+uPhase));
                float edge=pow(bands,7.0);
                vec3 c;
                if(uStyle==1)c=mix(uA,uB,bands);
                else if(uStyle==2)c=mix(uA*.18,mix(uB,vec3(1.0),edge),pow(bands,.65));
                else if(uStyle==3)c=mix(uBg,mix(uA,uB,t),smoothstep(.08,.86,bands));
                else if(uStyle==4)c=mix(vec3(.012),mix(uA,uB,t),smoothstep(.60,.82,bands));
                else c=mix(rainbow*.34,mix(rainbow,vec3(1.0),edge*.78),.42+.58*bands);
                if(uStyle==0)c=mix(c,mix(uA,uB,t),.16);
                return clamp(c,0.0,1.0);
            }
            void main(){
                vec2 dc=(vPoint*vec2(uAspect,1.0)+uOffset)*uSpan;
                vec2 d=vec2(0.0);vec2 z=vec2(0.0);int k=0;int count=320;
                for(int i=0;i<320;i++){
                    vec2 Z=uOrbit[k];
                    d=2.0*cmul(Z,d)+cmul(d,d)+dc;
                    k++;if(k>=uSize)k=uPre;
                    z=uOrbit[k]+d;
                    if(dot(z,z)>256.0){count=i+1;break;}
                    // Restart against reference Z0=0 when cancellation is significant.
                    if(sizeOf(z)<sizeOf(d)){d=z;k=0;}
                }
                if(count==320){frag=vec4(mix(uBg,uB,.12),1.0);return;}
                float n=float(count)+1.0-log2(max(log2(length(z)),1.0));
                frag=vec4(palette(n),1.0);
            }
        """.trimIndent()
    }
}
