package com.techwadh.store

import android.graphics.Color
import android.opengl.GLES30 as G
import android.opengl.Matrix
import com.techwadh.engine.CubeContinuum
import com.techwadh.engine.CubeFrame
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** Context-owned real indexed-by-vertex 3D mesh pass, perspective + depth + direct lighting.
 * Same painter is used by preview and encoder. Contact shadow is an approximation. */
class CubePainter:AutoCloseable{
    private var program=0;private var vao=0;private var vbo=0
    private var modelLoc=-1;private var vpLoc=-1;private var colorLoc=-1;private var eyeLoc=-1;private var styleLoc=-1
    private val model=FloatArray(16);private val view=FloatArray(16);private val projection=FloatArray(16);private val vp=FloatArray(16)
    fun initialize(){
        val vs=shader(G.GL_VERTEX_SHADER, """#version 300 es
            precision highp float;precision highp int;
            layout(location=0) in vec3 aPos;layout(location=1) in vec3 aNormal;
            uniform mat4 uModel,uVP;out vec3 normal;out vec3 world;
            void main(){vec4 p=uModel*vec4(aPos,1.0);world=p.xyz;normal=normalize(mat3(uModel)*aNormal);gl_Position=uVP*p;}
        """.trimIndent())
        val fs=try{shader(G.GL_FRAGMENT_SHADER, """#version 300 es
            precision highp float;precision highp int;
            in vec3 normal;in vec3 world;uniform vec3 uColor,uEye;uniform int uStyle;out vec4 frag;
            void main(){
                vec3 n=normalize(normal);vec3 l=normalize(vec3(-0.6,1.0,0.45));vec3 v=normalize(uEye-world);
                float diffuse=max(dot(n,l),0.0);float spec=pow(max(dot(n,normalize(l+v)),0.0),32.0);
                vec3 c=uColor*(0.34+0.66*diffuse)+vec3(spec*(uStyle==2?0.38:0.12));
                if(uStyle==1)c=uColor*(0.55+0.45*diffuse);
                if(uStyle==3)c=mix(c,uColor,0.4);
                if(uStyle==4)c=uColor*(0.42+0.58*diffuse);
                frag=vec4(clamp(c,0.0,1.0),1.0);
            }
        """.trimIndent())}catch(e:Exception){G.glDeleteShader(vs);throw e}
        program=G.glCreateProgram();G.glAttachShader(program,vs);G.glAttachShader(program,fs);G.glLinkProgram(program)
        G.glDeleteShader(vs);G.glDeleteShader(fs);val n=IntArray(1);G.glGetProgramiv(program,G.GL_LINK_STATUS,n,0);check(n[0]!=0){G.glGetProgramInfoLog(program)}
        modelLoc=G.glGetUniformLocation(program,"uModel");vpLoc=G.glGetUniformLocation(program,"uVP");colorLoc=G.glGetUniformLocation(program,"uColor");eyeLoc=G.glGetUniformLocation(program,"uEye");styleLoc=G.glGetUniformLocation(program,"uStyle")
        val mesh=ArrayList<Float>()
        fun face(nx:Float,ny:Float,nz:Float,ax:Float,ay:Float,az:Float,bx:Float,by:Float,bz:Float){
            for(i in intArrayOf(0,1,2,2,1,3)){
                val a=if(i and 1==0)-0.5f else 0.5f;val b=if(i and 2==0)-0.5f else 0.5f
                mesh.add(nx*0.5f+a*ax+b*bx);mesh.add(ny*0.5f+a*ay+b*by);mesh.add(nz*0.5f+a*az+b*bz);mesh.add(nx);mesh.add(ny);mesh.add(nz)
            }
        }
        face(1f,0f,0f,0f,1f,0f,0f,0f,1f);face(-1f,0f,0f,0f,1f,0f,0f,0f,1f)
        face(0f,1f,0f,1f,0f,0f,0f,0f,1f);face(0f,-1f,0f,1f,0f,0f,0f,0f,1f)
        face(0f,0f,1f,1f,0f,0f,0f,1f,0f);face(0f,0f,-1f,1f,0f,0f,0f,1f,0f)
        val data=ByteBuffer.allocateDirect(mesh.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer();mesh.forEach{data.put(it)};data.flip()
        G.glGenVertexArrays(1,n,0);vao=n[0];G.glGenBuffers(1,n,0);vbo=n[0];check(vao!=0&&vbo!=0)
        G.glBindVertexArray(vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,vbo);G.glBufferData(G.GL_ARRAY_BUFFER,mesh.size*4,data,G.GL_STATIC_DRAW)
        G.glVertexAttribPointer(0,3,G.GL_FLOAT,false,24,0);G.glEnableVertexAttribArray(0);G.glVertexAttribPointer(1,3,G.GL_FLOAT,false,24,12);G.glEnableVertexAttribArray(1)
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)
    }
    fun draw(f:CubeFrame,w:Int,h:Int,look:StudioLook){
        check(program!=0)
        val t=CubeContinuum.tracks[f.variant];val cx=t.w/2f;val cz=t.d/2f
        val aspect=w.toFloat()/h.coerceAtLeast(1)
        val radius=hypot((t.w+2.4).toDouble(),(t.d+2.4).toDouble()).toFloat()/2f
        val distance=radius*1.32f/(tan(Math.toRadians(23.0)).toFloat()*minOf(1f,aspect))
        val az=when(f.variant){1->0.75f;2->1.05f;3->0.55f;4->1.25f;else->0.88f}
        val ex=cx+cos(az)*distance*0.75f;val ey=distance*0.67f;val ez=cz+sin(az)*distance*0.75f
        Matrix.setLookAtM(view,0,ex,ey,ez,cx,0f,cz,0f,1f,0f)
        Matrix.perspectiveM(projection,0,46f,aspect,0.1f,distance*4+20)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glClearDepthf(1f);G.glClear(G.GL_DEPTH_BUFFER_BIT)
        G.glDisable(G.GL_CULL_FACE);G.glUseProgram(program);G.glBindVertexArray(vao)
        G.glUniformMatrix4fv(vpLoc,1,false,vp,0);G.glUniform3f(eyeLoc,ex,ey,ez);G.glUniform1i(styleLoc,look.style)
        box(cx,-1.14f,cz,t.w+2.3f,0.24f,t.d+2.3f,tint(look.background,look.second,0.25f))
        val route=t.cells.toHashSet()
        for(x in -1..t.w+1)for(z in -1..t.d+1){
            if(x==0&&z==0)continue
            val onRoute=(x to z) in route
            val c=if(x==f.targetX&&z==f.targetZ)tint(look.first,Color.WHITE,0.22f) else if(onRoute)tint(look.second,look.first,0.30f) else tint(look.background,look.second,if((x+z)%2==0)0.20f else 0.30f)
            // Deep socket at origin. Neighbor tops are exactly y=0.
            box(x.toFloat(),-0.5f,z.toFloat(),0.96f,1f,0.96f,c)
        }
        if(f.y>=0.49f){
            box(f.x,0.009f,f.z,0.76f,0.012f,0.76f,tint(look.background,Color.BLACK,0.65f))
        }
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,f.x,f.y,f.z)
        if(f.degrees!=0f)Matrix.rotateM(model,0,f.degrees,f.axisX,0f,f.axisZ)
        drawModel(look.first)
        G.glBindVertexArray(0);G.glDisable(G.GL_DEPTH_TEST)
    }
    private fun box(x:Float,y:Float,z:Float,sx:Float,sy:Float,sz:Float,c:Int){
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,x,y,z);Matrix.scaleM(model,0,sx,sy,sz);drawModel(c)
    }
    private fun drawModel(c:Int){G.glUniformMatrix4fv(modelLoc,1,false,model,0);G.glUniform3f(colorLoc,Color.red(c)/255f,Color.green(c)/255f,Color.blue(c)/255f);G.glDrawArrays(G.GL_TRIANGLES,0,36)}
    private fun tint(a:Int,b:Int,t:Float):Int=Color.rgb((Color.red(a)*(1-t)+Color.red(b)*t).toInt(),(Color.green(a)*(1-t)+Color.green(b)*t).toInt(),(Color.blue(a)*(1-t)+Color.blue(b)*t).toInt())
    private fun shader(type:Int,source:String):Int{val s=G.glCreateShader(type);G.glShaderSource(s,source);G.glCompileShader(s);val n=IntArray(1);G.glGetShaderiv(s,G.GL_COMPILE_STATUS,n,0);if(n[0]==0){val log=G.glGetShaderInfoLog(s);G.glDeleteShader(s);error(log)};return s}
    override fun close(){if(vbo!=0)G.glDeleteBuffers(1,intArrayOf(vbo),0);if(vao!=0)G.glDeleteVertexArrays(1,intArrayOf(vao),0);if(program!=0)G.glDeleteProgram(program);vbo=0;vao=0;program=0}
}
