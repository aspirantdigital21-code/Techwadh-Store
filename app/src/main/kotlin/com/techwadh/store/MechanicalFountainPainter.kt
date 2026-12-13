package com.techwadh.store
import android.graphics.Color
import android.opengl.GLES30 as G
import android.opengl.Matrix
import com.techwadh.engine.FountainDesign as D
import com.techwadh.engine.FountainFrame
import com.techwadh.engine.RailVec as V
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.*

/** Depth-tested original 3D apparatus. Shared studio lighting conventions;
 * sphere meshes, pivot shafts, structural supports and contact-shadow proxies. */
class MechanicalFountainPainter:AutoCloseable{
    private data class Mesh(val vao:Int,val vbo:Int,val count:Int)
    private class Batch {
        var data=FloatArray(19*256);var length=0
        val count get()=length/19
        fun clear(){length=0}
        fun add(p:V,x:V,y:V,z:V,c:Int){
            if(length+19>data.size)data=data.copyOf(data.size*2)
            fun v(a:V,w:Float){data[length++]=a.x.toFloat();data[length++]=a.y.toFloat();data[length++]=a.z.toFloat();data[length++]=w}
            v(x,0f);v(y,0f);v(z,0f);v(p,1f)
            data[length++]=Color.red(c)/255f;data[length++]=Color.green(c)/255f;data[length++]=Color.blue(c)/255f
        }
    }
    private class Stream(val id:Int){
        var count=0
        var scratch:FloatBuffer?=null
        fun upload(batch:Batch,usage:Int){
            count=batch.count
            var b=scratch
            if(b==null||b.capacity()<batch.length){
                b=ByteBuffer.allocateDirect(max(19,batch.data.size)*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                scratch=b
            }
            val buffer=checkNotNull(b)
            buffer.clear();buffer.put(batch.data,0,batch.length);buffer.flip()
            G.glBindBuffer(G.GL_ARRAY_BUFFER,id)
            G.glBufferData(G.GL_ARRAY_BUFFER,batch.length*4,buffer,usage)
        }
    }

    private var program=0
    private var box:Mesh?=null;private var cylinder:Mesh?=null;private var sphere:Mesh?=null
    private var boxStream:Stream?=null;private var cylinderStream:Stream?=null;private var sphereStream:Stream?=null
    private val boxes=Batch();private val cylinders=Batch();private val spheres=Batch()
    private var vpLoc=-1;private var eyeLoc=-1;private var fogLoc=-1;private var styleLoc=-1
    private var terrainLoc=-1;private var shiftLoc=-1;private var glassLoc=-1;private var atmosphereLoc=-1
    private val view=FloatArray(16);private val projection=FloatArray(16);private val vp=FloatArray(16)
    private val X=V(1.0,0.0,0.0);private val Y=V(0.0,1.0,0.0);private val Z=V(0.0,0.0,1.0)
    private fun rgb(r:Int,g:Int,b:Int)=Color.rgb(r.coerceIn(0,255),g.coerceIn(0,255),b.coerceIn(0,255))
    private fun mix(a:Int,b:Int,t:Double)=rgb((Color.red(a)*(1-t)+Color.red(b)*t).toInt(),(Color.green(a)*(1-t)+Color.green(b)*t).toInt(),(Color.blue(a)*(1-t)+Color.blue(b)*t).toInt())
    private fun shader(type:Int,src:String):Int{
        val id=G.glCreateShader(type);G.glShaderSource(id,src);G.glCompileShader(id)
        val result=IntArray(1);G.glGetShaderiv(id,G.GL_COMPILE_STATUS,result,0)
        if(result[0]==0){val log=G.glGetShaderInfoLog(id);G.glDeleteShader(id);error(log)}
        return id
    }
    fun initialize(){
        val vs=shader(G.GL_VERTEX_SHADER,"""#version 300 es
            precision highp float;
            precision highp int;
            layout(location=0) in vec3 aPos;layout(location=1) in vec3 aNormal;
            layout(location=2) in vec4 m0;layout(location=3) in vec4 m1;
            layout(location=4) in vec4 m2;layout(location=5) in vec4 m3;
            layout(location=6) in vec3 aColor;layout(location=7) in vec3 aTerrainColor;
            uniform highp int uTerrain;uniform float uShift;
            uniform mat4 uVP;out vec3 vNormal;out vec3 vWorld;out vec3 vColor;
            void main(){
                if(uTerrain==1){vec4 p=vec4(aPos+vec3(0.0,uShift,0.0),1.0);vNormal=aNormal;vWorld=p.xyz;vColor=aTerrainColor;gl_Position=uVP*p;return;}
                mat4 m=mat4(m0,m1,m2,m3);vec4 p=m*vec4(aPos,1.0);
                vec3 s=vec3(dot(m0.xyz,m0.xyz),dot(m1.xyz,m1.xyz),dot(m2.xyz,m2.xyz));
                vNormal=normalize(mat3(m)*(aNormal/max(s,vec3(0.000001))));
                vWorld=p.xyz;vColor=aColor;gl_Position=uVP*p;
            }
        """.trimIndent())
        val fs=try{shader(G.GL_FRAGMENT_SHADER,"""#version 300 es
            precision highp float;
            precision highp int;
            in vec3 vNormal;in vec3 vWorld;in vec3 vColor;
            uniform vec3 uEye,uFog;uniform highp int uStyle,uTerrain;uniform highp int uGlass,uAtmosphere;out vec4 frag;
            void main(){
                vec3 n=normalize(vNormal),v=normalize(uEye-vWorld);
                vec3 sun=normalize(vec3(-0.55,0.88,0.38));
                float diffuse=max(dot(n,sun),0.0);
                float fill=max(dot(n,normalize(vec3(0.65,0.4,-0.65))),0.0);
                float spec=pow(max(dot(n,normalize(v+sun)),0.0),uStyle==2?64.0:28.0);
                float rim=pow(1.0-max(dot(n,v),0.0),3.0);
                vec3 c=vColor*(0.45+0.55*diffuse+0.16*fill)+vec3(spec*(uStyle==2?0.42:0.12)+rim*0.035);
                if(uStyle==1)c=vColor*(0.56+0.44*diffuse);
                if(uStyle==3)c=mix(c,vColor,0.27)+vColor*rim*0.13;
                if(uStyle==4)c=vColor*(0.30+0.58*diffuse)+vec3(rim*0.12);
                if(uTerrain==1)c=vColor*(0.60+0.43*diffuse+0.10*fill);
                float dist=length(uEye-vWorld);
                float fog=uTerrain==1?smoothstep(65.0,190.0,dist):smoothstep(100.0,190.0,dist)*0.38;
                if(uAtmosphere==1){c*=vec3(0.49,0.83,0.97);fog=smoothstep(15.0,95.0,dist)*0.75;}
                if(uAtmosphere==2){c*=vec3(0.47,0.59,0.79);if(uTerrain==0)c+=vColor*0.12;}
                vec3 outColor=clamp(mix(c,uFog,fog*0.8),0.0,1.0);
                frag=vec4(outColor,uGlass==1?0.14+0.13*rim:1.0);
            }
        """.trimIndent())}catch(e:Exception){G.glDeleteShader(vs);throw e}
        program=G.glCreateProgram();G.glAttachShader(program,vs);G.glAttachShader(program,fs);G.glLinkProgram(program)
        G.glDeleteShader(vs);G.glDeleteShader(fs)
        val n=IntArray(1);G.glGetProgramiv(program,G.GL_LINK_STATUS,n,0);check(n[0]!=0){G.glGetProgramInfoLog(program)}
        vpLoc=G.glGetUniformLocation(program,"uVP");eyeLoc=G.glGetUniformLocation(program,"uEye");fogLoc=G.glGetUniformLocation(program,"uFog");styleLoc=G.glGetUniformLocation(program,"uStyle")
        terrainLoc=G.glGetUniformLocation(program,"uTerrain");shiftLoc=G.glGetUniformLocation(program,"uShift")
        box=mesh(false);cylinder=mesh(true);sphere=mesh(true,true)
        glassLoc=G.glGetUniformLocation(program,"uGlass");atmosphereLoc=G.glGetUniformLocation(program,"uAtmosphere")
        fun stream():Stream{G.glGenBuffers(1,n,0);check(n[0]!=0);return Stream(n[0])}
        boxStream=stream();cylinderStream=stream();sphereStream=stream()
    }

    private fun mesh(round:Boolean,spherical:Boolean=false):Mesh{
        val vertices=ArrayList<Float>()
        fun tri(a:V,b:V,c:V,n:V){for(p in listOf(a,b,c)){vertices.add(p.x.toFloat());vertices.add(p.y.toFloat());vertices.add(p.z.toFloat());vertices.add(n.x.toFloat());vertices.add(n.y.toFloat());vertices.add(n.z.toFloat())}}
        fun quad(a:V,b:V,c:V,d:V,n:V){tri(a,b,c,n);tri(a,c,d,n)}
        if(spherical){
            fun point(i:Int,j:Int):V{val a=PI*i/12;val b=2*PI*j/20;return V(.5*sin(a)*cos(b),.5*cos(a),.5*sin(a)*sin(b))}
            fun smooth(a:V,b:V,c:V){for(p in listOf(a,b,c)){vertices.add(p.x.toFloat());vertices.add(p.y.toFloat());vertices.add(p.z.toFloat());vertices.add((p.x*2).toFloat());vertices.add((p.y*2).toFloat());vertices.add((p.z*2).toFloat())}}
            for(i in 0 until 12)for(j in 0 until 20){val a=point(i,j);val b=point(i,j+1);val c=point(i+1,j+1);val d=point(i+1,j);smooth(a,b,c);smooth(a,c,d)}
        }else if(!round){
            for((n,a,b) in listOf(Triple(X,Y,Z),Triple(X*(-1.0),Y,Z),Triple(Y,X,Z),Triple(Y*(-1.0),X,Z),Triple(Z,X,Y),Triple(Z*(-1.0),X,Y))){
                val p=n*.5;quad(p-a*.5-b*.5,p+a*.5-b*.5,p+a*.5+b*.5,p-a*.5+b*.5,n)
            }
        }else{
            val sides=20
            for(i in 0 until sides){
                val a=2*PI*i/sides;val b=2*PI*(i+1)/sides
                val p=V(.5*cos(a),0.0,.5*sin(a));val q=V(.5*cos(b),0.0,.5*sin(b))
                val n=V(cos((a+b)/2),0.0,sin((a+b)/2))
                quad(p-Y*.5,q-Y*.5,q+Y*.5,p+Y*.5,n)
                tri(Y*.5,p+Y*.5,q+Y*.5,Y);tri(Y*(-.5),p-Y*.5,q-Y*.5,Y*(-1.0))
            }
        }
        val data=ByteBuffer.allocateDirect(vertices.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        vertices.forEach{data.put(it)};data.flip()
        val n=IntArray(1);G.glGenVertexArrays(1,n,0);val a=n[0]
        G.glGenBuffers(1,n,0);val b=n[0]
        try{
            check(a!=0&&b!=0)
            G.glBindVertexArray(a);G.glBindBuffer(G.GL_ARRAY_BUFFER,b)
            G.glBufferData(G.GL_ARRAY_BUFFER,vertices.size*4,data,G.GL_STATIC_DRAW)
            G.glVertexAttribPointer(0,3,G.GL_FLOAT,false,24,0);G.glEnableVertexAttribArray(0)
            G.glVertexAttribPointer(1,3,G.GL_FLOAT,false,24,12);G.glEnableVertexAttribArray(1)
            return Mesh(a,b,vertices.size/6)
        }catch(e:Exception){if(a!=0)G.glDeleteVertexArrays(1,intArrayOf(a),0);if(b!=0)G.glDeleteBuffers(1,intArrayOf(b),0);throw e}
        finally{G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)}
    }

    private fun draw(mesh:Mesh,stream:Stream){
        if(stream.count==0)return
        G.glBindVertexArray(mesh.vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,stream.id)
        for(i in 0..3){val a=i+2;G.glVertexAttribPointer(a,4,G.GL_FLOAT,false,76,i*16);G.glEnableVertexAttribArray(a);G.glVertexAttribDivisor(a,1)}
        G.glVertexAttribPointer(6,3,G.GL_FLOAT,false,76,64);G.glEnableVertexAttribArray(6);G.glVertexAttribDivisor(6,1)
        G.glDrawArraysInstanced(G.GL_TRIANGLES,0,mesh.count,stream.count)
    }

    private fun block(p:V,w:Double,h:Double,d:Double,c:Int)=boxes.add(p,X*w,Y*h,Z*d,c)
    private fun post(p:V,r:Double,h:Double,c:Int)=cylinders.add(p,X*(2*r),Y*h,Z*(2*r),c)
    private fun ball(p:V,r:Double,c:Int)=spheres.add(p,X*(2*r),Y*(2*r),Z*(2*r),c)
    private fun axle(p:V,r:Double,d:Double,c:Int)=cylinders.add(p,X*(2*r),Z*d,Y*(2*r),c)
    fun draw(f:FountainFrame,width:Int,height:Int,look:StudioLook){
        boxes.clear();cylinders.clear();spheres.clear()
        val rigs=D.rigs[f.variant];val single=rigs.size==1
        val steel=rgb(141,156,171);val dark=rgb(40,48,61);val bronze=rgb(215,157,67);val polished=rgb(210,220,230)
        val ground=rgb(100,107,114);val top=rgb(170,174,177)
        block(V(0.0,-.33,0.0),8.5,.60,6.3,ground)
        block(V(0.0,-.07,0.0),8.36,.12,6.16,top)
        for(z in listOf(-3.02,3.02))block(V(0.0,.03,z),8.36,.08,.11,dark)
        for(x in listOf(-4.14,4.14))block(V(x,.03,0.0),.11,.08,6.16,dark)
        for((i,r) in rigs.withIndex()){
            val q=f.levers[i*2].toDouble();val cs=cos(q);val sn=sin(q)
            val beam=V(r.dir*cs,sn,0.0);val up=V(-r.dir*sn,cs,0.0)
            val p=V(r.x,r.y,r.z);val sourceX=D.sourceX(r);val sy=D.sourceY(r,f.height)
            // Forked pivot stand, bearing caps and bolted foot plate.
            block(V(r.x,.08,r.z),.75,.16,1.02,dark)
            for(z in listOf(r.z-.42,r.z+.42)){
                block(V(r.x,r.y*.48,z),.20,r.y*.96,.19,steel)
                axle(V(r.x,r.y,z),.19,.22,dark)
                axle(V(r.x,r.y,z),.105,.26,polished)
                for(x in listOf(r.x-.25,r.x+.25))post(V(x,.18,z),.055,.075,polished)
            }
            axle(p,.095,1.04,steel)
            boxes.add(p,beam*(2*r.arm+.18),up*.13,Z*.65,bronze)
            boxes.add(p+up*.083,beam*(2*r.arm+.12),up*.036,Z*.62,polished)
            for(sign in listOf(-1.0,1.0)){
                val pad=p+beam*(sign*r.arm*.82)+up*.115
                cylinders.add(pad,beam*.44,up*.10,Z*.62,if(sign<0)dark else bronze)
            }
            val a=r.arm*.86
            if(f.levers[i*2+1]>.5)ball(p+beam*a+up*(D.LARGE+.07),D.LARGE,polished)
            // Open feed nozzle on a rear structural mast, leaving the rainbow stream visible.
            val mastZ=r.z-.64
            block(V(sourceX,sy*.5,mastZ),.13,sy,.16,steel)
            block(V(sourceX,sy+.28,r.z-.30),.18,.14,.77,steel)
            post(V(sourceX,sy+.31,r.z),.35,.20,bronze)
            post(V(sourceX,sy+.14,r.z),.22,.21,dark)
            for(k in 0..((sy-.5).toInt()))block(V(sourceX-.10,k+.4,mastZ+.09),.20,.026,.032,bronze)
        }
        val palette=intArrayOf(rgb(237,65,74),rgb(246,164,46),rgb(246,216,66),rgb(43,191,118),rgb(32,181,218),rgb(62,104,232),rgb(157,71,224),rgb(232,95,178))
        for(i in 0 until f.count){
            val x=f.packed[i*3].toDouble();val y=f.packed[i*3+1].toDouble();val t=f.packed[i*3+2];val z=f.depth[i].toDouble()
            val rad=if(t<0)D.LARGE else D.SMALL
            val c=if(t<0)polished else mix(palette[(t*palette.size).toInt().coerceIn(0,palette.lastIndex)],mix(look.first,look.second,t.toDouble()),.20)
            if(t<0||y<.6){val spread=rad*(1.0+min(y,2.0)*.35);spheres.add(V(x+.045*y,.004,z-.035*y),X*(spread*2),Y*.009,Z*(spread*1.7),rgb(70,75,80))}
            ball(V(x,y,z),rad,c)
        }
        checkNotNull(boxStream).upload(boxes,G.GL_STREAM_DRAW)
        checkNotNull(cylinderStream).upload(cylinders,G.GL_STREAM_DRAW)
        checkNotNull(sphereStream).upload(spheres,G.GL_STREAM_DRAW)
        val aspect=width.toDouble().coerceAtLeast(1.0)/height.coerceAtLeast(1)
        val highest=rigs.maxOf{D.sourceY(it,f.height)}+.8
        val worldH=max(highest+1.7,(if(single)5.4 else 8.8)/aspect)
        val worldW=worldH*aspect
        val cx=if(single)-.7 else 0.0;val cy=highest*.43
        val eye=V(cx+5.0,cy+5.0,16.0)
        Matrix.setLookAtM(view,0,eye.x.toFloat(),eye.y.toFloat(),eye.z.toFloat(),cx.toFloat(),cy.toFloat(),0f,0f,1f,0f)
        Matrix.orthoM(projection,0,(-worldW*.5).toFloat(),(worldW*.5).toFloat(),(-worldH*.5).toFloat(),(worldH*.5).toFloat(),.1f,60f)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glClearDepthf(1f);G.glClear(G.GL_DEPTH_BUFFER_BIT)
        G.glDisable(G.GL_CULL_FACE);G.glUseProgram(program)
        G.glUniformMatrix4fv(vpLoc,1,false,vp,0);G.glUniform3f(eyeLoc,eye.x.toFloat(),eye.y.toFloat(),eye.z.toFloat())
        G.glUniform3f(fogLoc,Color.red(look.background)/255f,Color.green(look.background)/255f,Color.blue(look.background)/255f)
        G.glUniform1i(styleLoc,2);G.glUniform1i(terrainLoc,0);G.glUniform1i(glassLoc,0);G.glUniform1i(atmosphereLoc,0)
        draw(checkNotNull(box),checkNotNull(boxStream));draw(checkNotNull(cylinder),checkNotNull(cylinderStream))
        G.glUniform1i(styleLoc,if(look.style==1)1 else 2)
        draw(checkNotNull(sphere),checkNotNull(sphereStream))
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0);G.glDisable(G.GL_DEPTH_TEST)
    }
    override fun close(){
        for(m in listOfNotNull(box,cylinder,sphere)){G.glDeleteVertexArrays(1,intArrayOf(m.vao),0);G.glDeleteBuffers(1,intArrayOf(m.vbo),0)}
        for(s in listOfNotNull(boxStream,cylinderStream,sphereStream))G.glDeleteBuffers(1,intArrayOf(s.id),0)
        if(program!=0)G.glDeleteProgram(program)
        program=0;box=null;cylinder=null;sphere=null;boxStream=null;cylinderStream=null;sphereStream=null
    }
}
