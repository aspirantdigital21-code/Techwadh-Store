package com.techwadh.store
import android.opengl.GLES30 as G
import android.graphics.Color
import com.techwadh.engine.FountainDesign
import com.techwadh.engine.FountainFrame
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** GL-context-owned 2.5D marble stage shared by preview and export. */
class FountainPainter:AutoCloseable{
    private var program=0;private var vao=0;private var vbo=0
    private val data=ByteBuffer.allocateDirect(1024*7*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var n=0
    private var uView=-1;private var uA=-1;private var uB=-1;private var uStyle=-1
    private fun shader(type:Int,source:String):Int{
        val id=G.glCreateShader(type);G.glShaderSource(id,source);G.glCompileShader(id)
        val status=IntArray(1);G.glGetShaderiv(id,G.GL_COMPILE_STATUS,status,0)
        if(status[0]==0){val log=G.glGetShaderInfoLog(id);G.glDeleteShader(id);error(log)}
        return id
    }
    fun initialize(){
        val vs=shader(G.GL_VERTEX_SHADER,VERTEX)
        val fs=try{shader(G.GL_FRAGMENT_SHADER,FRAGMENT)}catch(t:Exception){G.glDeleteShader(vs);throw t}
        program=G.glCreateProgram();G.glAttachShader(program,vs);G.glAttachShader(program,fs);G.glLinkProgram(program)
        G.glDeleteShader(vs);G.glDeleteShader(fs);val ok=IntArray(1);G.glGetProgramiv(program,G.GL_LINK_STATUS,ok,0);check(ok[0]!=0){G.glGetProgramInfoLog(program)}
        uView=G.glGetUniformLocation(program,"uView");uA=G.glGetUniformLocation(program,"uA");uB=G.glGetUniformLocation(program,"uB");uStyle=G.glGetUniformLocation(program,"uStyle")
        G.glGenVertexArrays(1,ok,0);vao=ok[0];G.glGenBuffers(1,ok,0);vbo=ok[0];check(vao!=0&&vbo!=0)
        G.glBindVertexArray(vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,vbo);G.glBufferData(G.GL_ARRAY_BUFFER,1024*28,null,G.GL_DYNAMIC_DRAW)
        G.glVertexAttribPointer(0,4,G.GL_FLOAT,false,28,0);G.glEnableVertexAttribArray(0);G.glVertexAttribDivisor(0,1)
        G.glVertexAttribPointer(1,3,G.GL_FLOAT,false,28,16);G.glEnableVertexAttribArray(1);G.glVertexAttribDivisor(1,1)
        G.glBindVertexArray(0)
    }
    private fun item(x:Double,y:Double,hx:Double,hy:Double,angle:Double,mix:Double,kind:Double){
        check(n<1024);for(v in doubleArrayOf(x,y,hx,hy,angle,mix,kind))data.put(v.toFloat());n++
    }
    private fun rect(x:Double,y:Double,hx:Double,hy:Double,angle:Double=0.0,mix:Double=.5)=item(x,y,hx,hy,angle,mix,0.0)
    private fun color(location:Int,c:Int)=G.glUniform3f(location,Color.red(c)/255f,Color.green(c)/255f,Color.blue(c)/255f)
    fun draw(f:FountainFrame,width:Int,height:Int,look:StudioLook){
        val p=FountainDesign.profiles[f.variant];data.clear();n=0
        rect(0.0,-.18,4.12,.22,mix=.18)
        rect(0.0,.04,4.1,.055,mix=.86)
        rect(-4.08,.31,.065,.31,mix=.6);rect(4.08,.31,.065,.31,mix=.6)
        for(i in 1..9){rect(3.92,i.toDouble(),.11,.013,mix=.25);if(i%2==0)rect(3.92,i.toDouble(),.18,.022,mix=.55)}
        rect(4.01,4.55,.012,4.48,mix=.2)
        for((i,q) in p.plates.withIndex()){
            rect(q.x,q.y*.5,.105,q.y*.5,mix=.28)
            rect(q.x,q.y,q.length*.5,.085,q.angle,.86)
            item(q.x,q.y,.12,.12,0.0,.10,1.0)
            if(i in p.sources){
                val sy=FountainDesign.sourceY(q,f.height)
                rect(q.x,sy+.25,.37,.13,mix=.74);rect(q.x,sy+.10,.16,.12,mix=.92)
                for(k in 0..8)rect(q.x-.29,sy-k*.25,.018,.063,mix=.25)
            }
        }
        val r=FountainDesign.RADIUS
        for(i in 0 until f.count){
            val x=f.packed[i*3].toDouble();val y=f.packed[i*3+1].toDouble();val m=f.packed[i*3+2].toDouble()
            item(x,-.014,r*1.36,r*.24,0.0,m,2.0)
            item(x,y,r*1.13,r*1.13,0.0,m,1.0)
        }
        data.flip();G.glUseProgram(program);G.glBindVertexArray(vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,vbo)
        G.glBufferSubData(G.GL_ARRAY_BUFFER,0,n*28,data)
        val ratio=width.toDouble().coerceAtLeast(1.0)/height.coerceAtLeast(1)
        val worldW=max(8.9,10.0*ratio);val worldH=worldW/ratio
        G.glUniform2f(uView,(2/worldW).toFloat(),(2/worldH).toFloat());color(uA,look.first);color(uB,look.second);G.glUniform1i(uStyle,look.style)
        G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_SRC_ALPHA,G.GL_ONE_MINUS_SRC_ALPHA)
        G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP,0,4,n);G.glDisable(G.GL_BLEND);G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)
    }
    override fun close(){if(vbo!=0)G.glDeleteBuffers(1,intArrayOf(vbo),0);if(vao!=0)G.glDeleteVertexArrays(1,intArrayOf(vao),0);if(program!=0)G.glDeleteProgram(program);vbo=0;vao=0;program=0}
    companion object{
        private val VERTEX="""
            #version 300 es
            precision highp float;
            precision highp int;
            layout(location=0) in vec4 aRect;
            layout(location=1) in vec3 aInfo;
            uniform vec2 uView;
            out vec2 vLocal;
            out float vMix;
            flat out int vKind;
            void main(){
                vec2 p=vec2(float(gl_VertexID&1),float((gl_VertexID>>1)&1))*2.0-1.0;
                float a=aInfo.x;vec2 d=p*aRect.zw;
                vec2 world=aRect.xy+mat2(cos(a),sin(a),-sin(a),cos(a))*d;
                gl_Position=vec4((world-vec2(0.0,4.45))*uView,0.0,1.0);
                vLocal=p;vMix=aInfo.y;vKind=int(aInfo.z+.5);
            }
        """.trimIndent()
        private val FRAGMENT="""
            #version 300 es
            precision highp float;
            precision highp int;
            uniform vec3 uA,uB;
            uniform int uStyle;
            in vec2 vLocal;
            in float vMix;
            flat in int vKind;
            out vec4 frag;
            void main(){
                vec3 c=mix(uA,uB,vMix);
                if(vKind==2){float r=length(vLocal);if(r>1.0)discard;frag=vec4(0.0,0.0,0.0,(1.0-r)*.18);return;}
                if(vKind==1){
                    float r=length(vLocal);if(r>1.0)discard;
                    vec3 normal=vec3(vLocal,sqrt(max(0.0,1.0-r*r)));
                    float light=max(0.0,dot(normal,normalize(vec3(-.45,.72,1.0))));
                    float spec=pow(max(0.0,dot(normal,normalize(vec3(-.3,.45,1.0)))),24.0);
                    if(uStyle==1)c*=.92;
                    else if(uStyle==3)c=mix(c*.38,c*1.4,smoothstep(.4,1.0,r));
                    else if(uStyle==4){if(r<.72)discard;}
                    else c=c*(.34+.72*light)+vec3(spec*(uStyle==2?.95:.52));
                    frag=vec4(clamp(c,0.0,1.0),1.0-smoothstep(.94,1.0,r));return;
                }
                float edge=1.0-max(abs(vLocal.x),abs(vLocal.y));
                c=mix(c*.45,c*(.85+.24*vLocal.y),smoothstep(0.0,.13,edge));
                frag=vec4(clamp(c,0.0,1.0),1.0);
            }
        """.trimIndent()
    }
}
