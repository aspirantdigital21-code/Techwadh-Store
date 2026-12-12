package com.techwadh.store

import android.graphics.Color
import android.opengl.GLES30 as G
import android.opengl.GLSurfaceView
import com.techwadh.engine.StudioSession
import com.techwadh.engine.SquareFrame
import com.techwadh.engine.ParticleFrame
import com.techwadh.engine.ParticleReactor
import com.techwadh.engine.ReactorProfile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** GL thread owns simulation and GPU objects. Context recreation rebuilds all objects.
 * A single instanced draw generates every tile without per-tile CPU allocation.
 */
class SquaresRenderer(initialId:String, private val report: (String, String, String) -> Unit) : GLSurfaceView.Renderer {
    private val initialSceneId=initialId
    private var particleVbo=0
    private val particleData=ByteBuffer.allocateDirect(ParticleReactor.CAPACITY*12).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var uAngle=-1
    private var uVariant=-1;private var uProfile=-1
    private var variant=0
    fun setVariant(value:Int){variant=value.coerceIn(0,4);StudioRuntime.variant(variant);last=0}
    private var program = 0
    private var vao = 0
    private var width = 1
    private var height = 1
    private var last = 0L
    private var lastReport = 0L
    private var gpu = ""
    private var failure = ""
    private var uSide = -1
    private var uMix = -1
    private var uAspect = -1
    private var uPalette = -1
    private var look = StudioLook()
    private var uA = -1; private var uB = -1; private var uBg = -1
    private var uStyle = -1; private var uBackdrop = -1; private var uPass = -1
    private var sampleStart = 0L; private var sampleFrames = 0; private var sampleWorst = 0.0
    private var stats = ""; private var reportedDepth = -1
    fun setLook(value: StudioLook) { look = value }
    private fun color(location: Int, c: Int) = G.glUniform3f(location, Color.red(c)/255f, Color.green(c)/255f, Color.blue(c)/255f)

    fun setPlaying(value: Boolean) { StudioRuntime.play(value);last=0 }
    fun setDepth(value: Int) { StudioRuntime.parameter(value);last=0 }
    fun setSpeed(value: Double) { StudioRuntime.speed(value) }
    fun reset() { StudioRuntime.reset();last=0 }
    fun select(id:String){StudioRuntime.select(id);reportedDepth=-1;resumeClock()}
    fun closeScene()=Unit
    fun resumeClock() { last = 0; sampleStart=0; sampleFrames=0; sampleWorst=0.0 }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        last = 0; lastReport = 0; program = 0; vao = 0; failure = ""; sampleStart=0; sampleFrames=0; sampleWorst=0.0; stats=""; reportedDepth=-1
        gpu = (G.glGetString(G.GL_RENDERER) ?: "Unknown GPU") + " | " + (G.glGetString(G.GL_VERSION) ?: "")
        G.glClearColor(0.025f,0.04f,0.075f,1f)
        try {
            val vs = shader(G.GL_VERTEX_SHADER, VERTEX)
            val fs = try { shader(G.GL_FRAGMENT_SHADER, FRAGMENT) } catch (e: Exception) { G.glDeleteShader(vs); throw e }
            program = G.glCreateProgram()
            G.glAttachShader(program,vs); G.glAttachShader(program,fs); G.glLinkProgram(program)
            G.glDeleteShader(vs); G.glDeleteShader(fs)
            val status = IntArray(1); G.glGetProgramiv(program,G.GL_LINK_STATUS,status,0)
            check(status[0] != 0) { G.glGetProgramInfoLog(program) }
            uSide=G.glGetUniformLocation(program,"uSide"); uMix=G.glGetUniformLocation(program,"uMix")
            uAspect=G.glGetUniformLocation(program,"uAspect"); uPalette=G.glGetUniformLocation(program,"uPalette")
            uA=G.glGetUniformLocation(program,"uA"); uB=G.glGetUniformLocation(program,"uB")
            uBg=G.glGetUniformLocation(program,"uBg"); uStyle=G.glGetUniformLocation(program,"uStyle")
            uBackdrop=G.glGetUniformLocation(program,"uBackdrop"); uPass=G.glGetUniformLocation(program,"uPass")
            val names = IntArray(1); G.glGenVertexArrays(1,names,0); vao=names[0]
            check(vao != 0) { "VAO allocation failed" }
            uAngle=G.glGetUniformLocation(program,"uAngle");uVariant=G.glGetUniformLocation(program,"uVariant");uProfile=G.glGetUniformLocation(program,"uProfile")
            G.glBindVertexArray(vao)
            G.glGenBuffers(1,names,0);particleVbo=names[0]
            check(particleVbo!=0){"Particle buffer allocation failed"}
            G.glBindBuffer(G.GL_ARRAY_BUFFER,particleVbo)
            G.glBufferData(G.GL_ARRAY_BUFFER,ParticleReactor.CAPACITY*12,null,G.GL_DYNAMIC_DRAW)
            G.glVertexAttribPointer(0,3,G.GL_FLOAT,false,12,0)
            G.glEnableVertexAttribArray(0);G.glVertexAttribDivisor(0,1)
            G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)
        } catch (e: Exception) {
            if (program != 0) G.glDeleteProgram(program)
            program=0; failure="Renderer error: " + (e.message ?: e.javaClass.simpleName)
        }
    }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width=w.coerceAtLeast(1); height=h.coerceAtLeast(1)
        G.glViewport(0,0,width,height)
    }
    override fun onDrawFrame(gl: GL10?) {
        val now=System.nanoTime()
        val elapsed=if(last==0L||program==0)0L else (now-last).coerceAtLeast(0)
        if (last != 0L) {
            if (sampleStart == 0L) sampleStart = last
            sampleFrames++
            sampleWorst = maxOf(sampleWorst, (now-last)/1e6)
            if (now-sampleStart >= 1_000_000_000L) {
                val fps=sampleFrames*1e9/(now-sampleStart)
                stats=java.lang.String.format(java.util.Locale.US,"%.1f callback fps · max %.1f ms",fps,sampleWorst)
                sampleStart=now; sampleFrames=0; sampleWorst=0.0
            }
        }
        last=now
        val frame=StudioRuntime.frame(elapsed,false)
        G.glClear(G.GL_COLOR_BUFFER_BIT)
        if (program != 0) {
            G.glUseProgram(program); G.glBindVertexArray(vao)
            G.glUniform2f(uAspect,minOf(1f,height.toFloat()/width),minOf(1f,width.toFloat()/height))
            color(uA,look.first); color(uB,look.second); color(uBg,look.background)
            G.glUniform1i(uStyle,look.style); G.glUniform1i(uBackdrop,look.backdrop)
            G.glUniform1i(uPass,0); G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4)
            when(frame){
                is SquareFrame->{
                    G.glUniform1i(uVariant,variant);G.glUniform1i(uSide,frame.side);G.glUniform1f(uMix,frame.fraction)
                    G.glUniform1i(uPass,1);G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP,0,4,frame.count)
                }
                is ParticleFrame->{
                    val p=ReactorProfile.variants[frame.variant]
                    G.glUniform1i(uVariant,frame.variant);G.glUniform4f(uProfile,p.teeth.toFloat(),p.amplitude.toFloat(),p.outerLobes.toFloat(),p.outerAmplitude.toFloat())
                    G.glUniform1f(uAngle,frame.angle);G.glUniform1i(uPass,2);G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4)
                    particleData.clear();particleData.put(frame.packed);particleData.flip()
                    G.glBindBuffer(G.GL_ARRAY_BUFFER,particleVbo)
                    G.glBufferSubData(G.GL_ARRAY_BUFFER,0,frame.count*12,particleData)
                    G.glUniform1i(uPass,3);G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP,0,4,frame.count)
                    G.glBindBuffer(G.GL_ARRAY_BUFFER,0)
                }
            }
            G.glBindVertexArray(0)
        }
        val metric=when(frame){is SquareFrame->frame.depth;is ParticleFrame->frame.count;else->0}
        if(metric!=reportedDepth && now-lastReport>=100_000_000L || now-lastReport>=500_000_000L){
            lastReport=now;reportedDepth=metric
            val title=when(frame){
                is SquareFrame->java.text.NumberFormat.getIntegerInstance().format(frame.count)+" tiles  ·  Level "+frame.depth
                is ParticleFrame->java.text.NumberFormat.getIntegerInstance().format(frame.count)+" / "+frame.limit+" particles  ·  "+frame.hits+" hits"
                else->""
            }
            report(StudioRuntime.state().id,title,if(failure.isEmpty())gpu+"\n"+stats else failure)
        }
    }
    private fun shader(type: Int, source: String): Int {
        val id=G.glCreateShader(type); G.glShaderSource(id,source); G.glCompileShader(id)
        val status=IntArray(1); G.glGetShaderiv(id,G.GL_COMPILE_STATUS,status,0)
        if (status[0]==0) { val log=G.glGetShaderInfoLog(id); G.glDeleteShader(id); error(log) }
        return id
    }
    companion object {
        private val VERTEX = """
            #version 300 es
            precision highp float;
            precision highp int;
            layout(location=0) in vec3 aParticle;
            uniform int uSide;
            uniform int uVariant;
            uniform float uMix;
            uniform vec2 uAspect;
            uniform int uPass;
            out vec2 vUv;
            out vec2 vGrid;
            out float vLight;
            void main() {
                vec2 corner = vec2(float(gl_VertexID & 1),float((gl_VertexID >> 1) & 1));
                if(uPass==0){gl_Position=vec4(corner*2.0-1.0,0.0,1.0);vUv=corner;vGrid=corner;vLight=1.0;return;}
                if(uPass==2){gl_Position=vec4((corner*2.0-1.0)*uAspect,0.0,1.0);vUv=corner;vGrid=corner;vLight=1.0;return;}
                if(uPass==3){vec2 p=aParticle.xy+(corner*2.0-1.0)*0.014;gl_Position=vec4(p*uAspect,0.0,1.0);vUv=corner;vGrid=vec2(aParticle.z);vLight=1.0;return;}
                ivec2 tile=ivec2(gl_InstanceID % uSide,gl_InstanceID / uSide);
                float side=float(uSide);
                vec2 fine=(vec2(tile)+0.5)/side;
                // At a new level, nine child tiles tile their parent without gaps;
                // then progressively reveal the subdivision with an expanding gutter.
                float eased=uMix*uMix*(3.0-2.0*uMix);
                float gutter=mix(0.025,0.13,eased);
                vec2 center=fine-0.5;
                vec2 local=(corner-0.5)*(1.0-gutter)/side;
                if(uVariant==1){center=mat2(0.7071,0.7071,-0.7071,0.7071)*center*0.72;local=mat2(0.7071,0.7071,-0.7071,0.7071)*local*0.72;}
                if(uVariant==2){float phase=clamp(eased*1.5-length(center)*0.65,0.0,1.0);local*=mix(0.13,1.0,smoothstep(0.0,1.0,phase));}
                if(uVariant==3){float phase=clamp(eased*1.6-fine.y*0.58,0.0,1.0);local*=mix(0.14,1.0,smoothstep(0.0,1.0,phase));center.x+=sin(fine.y*6.283)*0.035*(1.0-eased);}
                if(uVariant==4){float twist=(1.0-eased)*1.1*(1.0-length(center));mat2 rot=mat2(cos(twist),sin(twist),-sin(twist),cos(twist));center=rot*center*0.82;local=rot*local*0.82;}
                vec2 p=(center+local)*1.78;
                gl_Position=vec4(p*uAspect,0.0,1.0);
                vUv=corner;
                vGrid=fine;
                vLight=eased;
            }
        """.trimIndent()
        private val FRAGMENT = """
            #version 300 es
            precision highp float;
            precision highp int;
            uniform int uPalette;
            uniform vec3 uA,uB,uBg;
            uniform float uAngle;
            uniform vec4 uProfile;
            uniform int uPass,uStyle,uBackdrop;
            in vec2 vUv;
            in vec2 vGrid;
            in float vLight;
            out vec4 fragColor;
            void main() {
                if(uPass==0){
                    vec3 c=uBg;
                    if(uBackdrop==1){float glow=1.0-smoothstep(0.0,0.82,length(vUv-vec2(0.46,0.58)));c=mix(uBg,min(vec3(1.0),uBg*1.25+0.10),glow);}
                    if(uBackdrop==2)c=mix(uBg*0.58,min(vec3(1.0),uBg*1.22+0.05),vUv.y);
                    if(uBackdrop==3){vec2 g=abs(fract(vUv*vec2(18.0,24.0))-0.5);float line=smoothstep(0.465,0.49,max(g.x,g.y));c=mix(uBg,mix(uBg,vec3(0.65),0.25),line);}
                    fragColor=vec4(c,1.0);return;
                }
                if(uPass==2){
                    vec2 p=vUv*2.0-1.0;float d=length(p);float a=atan(p.y,p.x);
                    float gear=0.215+uProfile.y*cos(uProfile.x*(a-uAngle));
                    float ring=1.0-smoothstep(0.005,0.012,abs(d-(0.86+uProfile.w*cos(uProfile.z*a))));
                    float rim=1.0-smoothstep(0.005,0.013,abs(d-gear));
                    if(d>gear && ring<0.01 && rim<0.01)discard;
                    vec3 c=mix(uBg*0.65,uB*0.58,0.4+0.5*cos(a-uAngle));
                    if(d<0.10)c=mix(c,uA,0.65);
                    c=mix(c,uA,max(ring,rim));fragColor=vec4(c,1.0);return;
                }
                if(uPass==3){
                    vec2 p=vUv*2.0-1.0;float d=length(p);if(d>1.0)discard;
                    vec3 c=mix(uA,uB,vGrid.x);
                    float z=sqrt(max(0.0,1.0-d*d));
                    float lit=clamp(dot(vec3(p,z),normalize(vec3(-0.5,0.7,1.0))),0.0,1.0);
                    if(uStyle==0)c*=0.45+0.65*lit;
                    else if(uStyle==2)c=mix(c*0.65,vec3(1.0),pow(lit,12.0)*0.65);
                    else if(uStyle==3)c=mix(c*0.42,c*1.4,smoothstep(0.55,1.0,d));
                    else if(uStyle==4){if(d<0.72)discard;}
                    fragColor=vec4(clamp(c,0.0,1.0),1.0);return;
                }
                float gradient=clamp((vGrid.x+vGrid.y)*0.5,0.0,1.0);
                vec3 c=mix(uA,uB,gradient);
                float edge=min(min(vUv.x,1.0-vUv.x),min(vUv.y,1.0-vUv.y));
                float bevel=smoothstep(0.0,0.16,edge);
                if(uStyle==0)c=c*(0.60+0.40*bevel)*(0.88+0.27*vUv.y);
                else if(uStyle==1)c=c*(0.95+0.05*vUv.y);
                else if(uStyle==2){float shine=pow(max(0.0,1.0-abs(vUv.y+vUv.x*0.35-0.90)*2.0),9.0);c=mix(c*0.62,c,bevel);c=mix(c,vec3(1.0),0.40*shine+0.16*(1.0-bevel));}
                else if(uStyle==3){float rim=1.0-smoothstep(0.01,0.20,edge);c=mix(c*0.33,min(vec3(1.0),c*1.5+0.18),rim);}
                else if(uStyle==4){float rim=1.0-smoothstep(0.07,0.15,edge);c=mix(uBg,c,rim);}
                fragColor=vec4(clamp(c,0.0,1.0),1.0);
            }
        """.trimIndent()
    }
}
