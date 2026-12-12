package com.techwadh.store

import android.opengl.GLES30 as G
import android.opengl.GLSurfaceView
import com.techwadh.engine.FixedStepClock
import com.techwadh.engine.RecursiveSquares
import com.techwadh.engine.SquareFrame
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** GL thread owns simulation and GPU objects. Context recreation rebuilds all objects.
 * A single instanced draw generates every tile without per-tile CPU allocation.
 */
class SquaresRenderer(private val report: (SquareFrame, String) -> Unit) : GLSurfaceView.Renderer {
    private val clock = FixedStepClock()
    private val scene = RecursiveSquares()
    private var program = 0
    private var vao = 0
    private var width = 1
    private var height = 1
    private var last = 0L
    private var lastReport = 0L
    private var gpu = ""
    private var failure = ""
    private var seed = 0L
    private var uSide = -1
    private var uMix = -1
    private var uAspect = -1
    private var uPalette = -1

    fun setPlaying(value: Boolean) { scene.playing = value; last = 0 }
    fun setDepth(value: Int) { scene.maxDepth = value; scene.seek(value); scene.playing = false; last = 0 }
    fun setSpeed(value: Double) { scene.speed = value }
    fun reset() { scene.reset(seed); clock.reset(); last = 0 }
    fun nextPalette() { seed++; scene.reset(seed); clock.reset(); last = 0 }
    fun resumeClock() { last = 0 }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        last = 0; lastReport = 0; program = 0; vao = 0; failure = ""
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
            val names = IntArray(1); G.glGenVertexArrays(1,names,0); vao=names[0]
            check(vao != 0) { "VAO allocation failed" }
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
        if (last != 0L && program != 0) clock.advanceLive((now-last).coerceAtLeast(0)) { tick,dt -> scene.step(tick,dt) }
        last=now
        val frame=scene.snapshot()
        G.glClear(G.GL_COLOR_BUFFER_BIT)
        if (program != 0) {
            G.glUseProgram(program); G.glBindVertexArray(vao)
            G.glUniform1i(uSide,frame.side); G.glUniform1f(uMix,frame.fraction)
            G.glUniform2f(uAspect,minOf(1f,height.toFloat()/width),minOf(1f,width.toFloat()/height))
            G.glUniform1i(uPalette,frame.palette)
            G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP,0,4,frame.count)
            G.glBindVertexArray(0)
        }
        if (now-lastReport >= 250_000_000L) {
            lastReport=now
            report(frame,if (failure.isEmpty()) gpu else failure)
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
            uniform int uSide;
            uniform float uMix;
            uniform vec2 uAspect;
            out vec2 vUv;
            out vec2 vGrid;
            out float vLight;
            void main() {
                vec2 corner = vec2(float(gl_VertexID & 1),float((gl_VertexID >> 1) & 1));
                ivec2 tile=ivec2(gl_InstanceID % uSide,gl_InstanceID / uSide);
                float side=float(uSide);
                vec2 fine=(vec2(tile)+0.5)/side;
                // At a new level, nine child tiles tile their parent without gaps;
                // then progressively reveal the subdivision with an expanding gutter.
                float eased=uMix*uMix*(3.0-2.0*uMix);
                float gutter=mix(0.0,0.105,eased);
                vec2 p=(fine+(corner-0.5)*(1.0-gutter)/side-0.5)*1.78;
                gl_Position=vec4(p*uAspect,0.0,1.0);
                vUv=corner;
                vGrid=fine;
                vLight=eased;
            }
        """.trimIndent()
        private val FRAGMENT = """
            #version 300 es
            precision highp float;
            uniform int uPalette;
            in vec2 vUv;
            in vec2 vGrid;
            in float vLight;
            out vec4 fragColor;
            void main() {
                vec3 a=vec3(0.10,0.78,0.72), b=vec3(0.25,0.34,0.96);
                if(uPalette==1){a=vec3(1.0,0.58,0.23);b=vec3(0.80,0.19,0.48);}
                if(uPalette==2){a=vec3(0.54,0.96,0.30);b=vec3(0.04,0.46,0.74);}
                float gradient=clamp((vGrid.x+vGrid.y)*0.5,0.0,1.0);
                vec3 color=mix(a,b,gradient);
                float edge=min(min(vUv.x,1.0-vUv.x),min(vUv.y,1.0-vUv.y));
                float bevel=mix(1.0,0.55+0.45*smoothstep(0.0,0.13,edge),vLight);
                float sheen=1.0+0.13*(1.0-vUv.y)*vLight;
                fragColor=vec4(color*bevel*sheen,1.0);
            }
        """.trimIndent()
    }
}
