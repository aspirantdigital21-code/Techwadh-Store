package com.techwadh.store
import android.graphics.Color
import android.opengl.GLES30 as G
import android.opengl.Matrix
import com.techwadh.engine.StackDesign as D
import com.techwadh.engine.StackFrame
import com.techwadh.engine.StackShape
import com.techwadh.engine.RailVec as V
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.*

/** Depth-tested original 3D apparatus. Shared studio lighting conventions;
 * sphere meshes, pivot shafts, structural supports and contact-shadow proxies. */
class StackPainter:AutoCloseable{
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
            if(count==0)return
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
    private var sector:Mesh?=null;private var sectorStream:Stream?=null
    private val sectors=Batch()
    private val shapeBatches=Array(3){Batch()}
    private val shapeMeshes=Array(5){arrayOfNulls<Mesh>(StackShape.types(it))}
    private val shapeStreams=arrayOfNulls<Stream>(3)
    private val hud=StackHud()
    private val scenery=StackScenery()
    private var waveMesh:Mesh?=null;private var waveStream:Stream?=null
    private val waves=Batch()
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
        box=mesh(false);cylinder=mesh(true);sphere=mesh(true,true);sector=mesh(false,false,true);waveMesh=mesh(false,false,false,true)
        glassLoc=G.glGetUniformLocation(program,"uGlass");atmosphereLoc=G.glGetUniformLocation(program,"uAtmosphere")
        fun stream():Stream{G.glGenBuffers(1,n,0);check(n[0]!=0);return Stream(n[0])}
        boxStream=stream();cylinderStream=stream();sphereStream=stream();sectorStream=stream();waveStream=stream();for(i in shapeStreams.indices)shapeStreams[i]=stream();hud.initialize();scenery.initialize()
    }

    private fun mesh(round:Boolean,spherical:Boolean=false,wedge:Boolean=false,torus:Boolean=false,shape:Int=-1,part:Int=0):Mesh{
        val vertices=ArrayList<Float>()
        fun tri(a:V,b:V,c:V,n:V){for(p in listOf(a,b,c)){vertices.add(p.x.toFloat());vertices.add(p.y.toFloat());vertices.add(p.z.toFloat());vertices.add(n.x.toFloat());vertices.add(n.y.toFloat());vertices.add(n.z.toFloat())}}
        fun quad(a:V,b:V,c:V,d:V,n:V){tri(a,b,c,n);tri(a,c,d,n)}
        if(shape>=0){
            val points=StackShape.vertices(shape,part)
            for(face in StackShape.faces){
                val n=StackShape.normal(points,face)
                quad(points[face[0]],points[face[1]],points[face[2]],points[face[3]],n)
            }
        }else if(torus){
            fun p(a:Double,b:Double)=V((1+.036*cos(b))*cos(a),.036*sin(b),(1+.036*cos(b))*sin(a))
            for(i in 0 until 48)for(j in 0 until 8){
                val a=i*2*PI/48;val b=(i+1)*2*PI/48;val c=j*2*PI/8;val d=(j+1)*2*PI/8
                val m=(a+b)/2;val n=(c+d)/2
                quad(p(a,c),p(b,c),p(b,d),p(a,d),V(cos(m)*cos(n),sin(n),sin(m)*cos(n)))
            }
        }else if(wedge){
            // Closed annular-sector solid; local origin at center of fragment.
            val half=PI/D.SEGMENTS-.008
            fun pt(r:Double,a:Double,y:Double)=V(r*cos(a)-1.12,y,r*sin(a))
            for(i in 0 until 6){
                val a=-half+2*half*i/6;val b=-half+2*half*(i+1)/6
                val hi=D.THICK/2;val lo=-hi
                val o=D.OUTER;val n=D.INNER
                quad(pt(n,a,hi),pt(o,a,hi),pt(o,b,hi),pt(n,b,hi),Y)
                quad(pt(n,a,lo),pt(n,b,lo),pt(o,b,lo),pt(o,a,lo),Y*(-1.0))
                val mid=(a+b)/2;val normal=V(cos(mid),0.0,sin(mid))
                quad(pt(o,a,lo),pt(o,b,lo),pt(o,b,hi),pt(o,a,hi),normal)
                quad(pt(n,b,lo),pt(n,a,lo),pt(n,a,hi),pt(n,b,hi),normal*(-1.0))
            }
            for(sign in listOf(-1.0,1.0)){
                val a=sign*half;val hi=D.THICK/2
                quad(pt(D.INNER,a,-hi),pt(D.OUTER,a,-hi),pt(D.OUTER,a,hi),pt(D.INNER,a,hi),V(-sin(a)*sign,0.0,cos(a)*sign))
            }
        }else if(spherical){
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
    private fun cylinder(p:V,r:Double,h:Double,c:Int)=cylinders.add(p,X*(2*r),Y*h,Z*(2*r),c)
    private fun sphere(p:V,r:Double,c:Int,squash:Double=1.0)=spheres.add(p,X*(2*r/sqrt(squash)),Y*(2*r*squash),Z*(2*r/sqrt(squash)),c)
    private fun wedge(p:V,a:Double,tilt:Double,c:Int){
        val x=V(cos(a),0.0,sin(a))
        val z=V(-sin(a),0.0,cos(a))
        sectors.add(p,x*cos(tilt)+Y*sin(tilt),Y*cos(tilt)-x*sin(tilt),z,c)
    }
    fun draw(f:StackFrame,width:Int,height:Int,look:StudioLook){
        scenery.draw(f,width,height,look.backdrop)
        boxes.clear();cylinders.clear();spheres.clear();sectors.clear();waves.clear();shapeBatches.forEach{it.clear()}
        val aspect=width.toDouble().coerceAtLeast(1.0)/height.coerceAtLeast(1)
        val worldH=max(8.6,4.95/aspect);val worldW=worldH*aspect
        val eye=V(0.0,5.1,10.8);val cy=-2.2
        val origin=f.camera
        // Camera looks down: vertical projection is .828*y - .560*z relative to target.
        // Include a generous 2.5-world-unit object margin; omit only invisible layers.
        val layerLimit=ceil((worldH*.5+4.5)/(.828*D.SPACE)).toInt().coerceAtLeast(20)
        val last=min(f.total,f.cleared+layerLimit)
        val shaftTop=origin-2.8;val shaftBottom=min(f.total*D.SPACE+1.0,origin+19)
        val hazard=rgb(28,34,45);val shaft=rgb(220,231,239)
        cylinder(V(0.0,origin-(shaftTop+shaftBottom)*.5,0.0),.48,max(.1,shaftBottom-shaftTop),shaft)
        val paletteA=look.first;val paletteB=look.second
        for(i in f.cleared until last){
            val y=origin-i*D.SPACE-D.THICK*.5
            val angle=D.rotation(f.variant,i,f.angle)
            val c=mix(paletteA,paletteB,(i.toDouble()/f.total).coerceIn(0.0,1.0))
            for(j in 0 until D.SEGMENTS){
                val a=angle+(j+.5)*2*PI/D.SEGMENTS
                val p=V(cos(a)*1.12,y,sin(a)*1.12)
                val color=if(D.hazard(f.variant,i,f.level,j))hazard else c
                if(f.geometry==2){
                    shapeBatches[StackShape.type(f.variant,j)].add(p,V(cos(a),0.0,sin(a)),Y,V(-sin(a),0.0,cos(a)),color)
                }else wedge(p,a,0.0,color)
            }
        }
        if(f.total<=last){
            val y=origin-f.total*D.SPACE
            cylinder(V(0.0,y-.19,0.0),1.91,.38,rgb(100,165,185))
            cylinder(V(0.0,y-.025,0.0),1.9,.05,rgb(186,222,232))
            for(i in 0 until 24){
                val a=2*PI*i/24
                val x=V(cos(a),0.0,sin(a));val z=V(-sin(a),0.0,cos(a))
                boxes.add(V(1.77*cos(a),y+.011,1.77*sin(a)),x*.22,Y*.022,z*.43,if(i%2==0)rgb(28,34,45)else rgb(247,249,250))
            }
        }
        for(k in f.debris.indices step 7){
            val a=f.debris[k+3].toDouble();val tilt=f.debris[k+4].toDouble()
            val c=if(f.debris[k+6]>.5f)hazard else mix(paletteA,paletteB,f.debris[k+5].toDouble())
            val p=V(f.debris[k].toDouble(),origin-f.debris[k+1],f.debris[k+2].toDouble())
            val vertical=.828*(p.y-cy)-.560*p.z
            if(abs(p.x)>worldW*.5+1.4||abs(vertical)>worldH*.5+1.4)continue
            if(f.geometry==2){
                val j=k/7*10;val sector=f.rigid[j].toInt().coerceIn(0,D.SEGMENTS-1)
                fun axis(n:Int)=V(f.rigid[j+n].toDouble(),f.rigid[j+n+1].toDouble(),f.rigid[j+n+2].toDouble())
                shapeBatches[StackShape.type(f.variant,sector)].add(p,axis(1),axis(4),axis(7),c)
            }else wedge(p,a,tilt,c)
        }
        val by=origin-f.depth
        val ballColor=if(f.geometry==1)rgb(22,160,242)else when(f.variant){0->rgb(22,160,242);1->rgb(255,173,40);2->rgb(118,232,145);3->rgb(232,84,164);else->rgb(148,120,255)}
        val squash=1.0-.28*exp(-f.bounceAge*22)
        // Contact patch is placed only on the surviving top face, not floating in space.
        if(f.status!=1&&f.cleared<=f.total){
            val y=origin-f.cleared*D.SPACE+.005
            cylinders.add(V(0.0,y,D.TRACK),X*.32,Y*.012,Z*.32,mix(ballColor,rgb(14,23,35),.52))
        }
        if(f.bounceAge<.23&&f.status==0&&!f.smashing){
            val t=f.bounceAge/.23
            for(i in 0 until 9){
                val a=i*2*PI/9+f.angle
                val r=.14+t*.38
                sphere(V(cos(a)*r,origin-f.cleared*D.SPACE+.025+sin(t*PI)*.15,D.TRACK+sin(a)*r),.043*(1-t*.7),ballColor)
            }
        }
        if(f.smashing&&f.status==0){
            for(i in 1..10){
                val t=i/10.0
                val col=if(f.power>0)mix(rgb(255,221,87),rgb(255,77,22),t)else mix(ballColor,shaft,t*.48)
                val x=if(f.power>0)sin(f.time*21+i*1.6)*.075*t else 0.0
                sphere(V(x,by+i*.105,D.TRACK-.035*t),D.RADIUS*(1-t*.84)*.85,col,1.5)
            }
        }
        if(f.status!=1)sphere(V(0.0,by,D.TRACK),D.RADIUS,ballColor,squash)
        else for(i in 0 until 12){
            val a=i*2*PI/12;val t=min(.55,f.time)
            sphere(V(cos(a)*.23,by+.06*sin(a),D.TRACK+sin(a)*.23),.055,ballColor)
        }
        val waveAge=D.POWER_TIME-f.power
        if(f.power>0&&waveAge in 0.0..0.48){
            val u=(waveAge/.48).coerceIn(0.0,1.0)
            val radius=.30+3.05*(1-(1-u)*(1-u))
            val center=V(0.0,origin-f.waveDepth,D.TRACK)
            val col=mix(rgb(255,237,167),rgb(255,92,17),u)
            waves.add(center,X*radius,Y*(radius*(1-u*.72)),Z*radius,col)
            val r=radius*.70
            waves.add(center,X*r,Z*(r*(1-u*.72)),Y*r,col)
            for(i in 0 until 16){
                val a=i*2*PI/16
                sphere(center+V(cos(a)*radius,.10*sin(a*3),sin(a)*radius),.06*(1-u*.85),col)
            }
        }
        checkNotNull(waveStream).upload(waves,G.GL_STREAM_DRAW)
        checkNotNull(boxStream).upload(boxes,G.GL_STREAM_DRAW);checkNotNull(cylinderStream).upload(cylinders,G.GL_STREAM_DRAW)
        checkNotNull(sphereStream).upload(spheres,G.GL_STREAM_DRAW);checkNotNull(sectorStream).upload(sectors,G.GL_STREAM_DRAW)
        if(f.geometry==2)for(i in 0 until StackShape.types(f.variant)){
            if(shapeMeshes[f.variant][i]==null)shapeMeshes[f.variant][i]=mesh(false,shape=f.variant,part=i)
            checkNotNull(shapeStreams[i]).upload(shapeBatches[i],G.GL_STREAM_DRAW)
        }
        Matrix.setLookAtM(view,0,eye.x.toFloat(),eye.y.toFloat(),eye.z.toFloat(),0f,cy.toFloat(),0f,0f,1f,0f)
        Matrix.orthoM(projection,0,(-worldW*.5).toFloat(),(worldW*.5).toFloat(),(-worldH*.5).toFloat(),(worldH*.5).toFloat(),.1f,60f)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glClearDepthf(1f);G.glClear(G.GL_DEPTH_BUFFER_BIT)
        G.glDisable(G.GL_CULL_FACE);G.glUseProgram(program)
        G.glUniformMatrix4fv(vpLoc,1,false,vp,0);G.glUniform3f(eyeLoc,eye.x.toFloat(),eye.y.toFloat(),eye.z.toFloat())
        G.glUniform3f(fogLoc,Color.red(look.background)/255f,Color.green(look.background)/255f,Color.blue(look.background)/255f)
        G.glUniform1i(styleLoc,look.style);G.glUniform1i(terrainLoc,0);G.glUniform1i(glassLoc,0);G.glUniform1i(atmosphereLoc,0)
        draw(checkNotNull(box),checkNotNull(boxStream));draw(checkNotNull(cylinder),checkNotNull(cylinderStream))
        if(f.geometry==2){for(i in 0 until StackShape.types(f.variant))draw(checkNotNull(shapeMeshes[f.variant][i]),checkNotNull(shapeStreams[i]))}else draw(checkNotNull(sector),checkNotNull(sectorStream));G.glUniform1i(styleLoc,2);draw(checkNotNull(sphere),checkNotNull(sphereStream))
        if(waves.count>0){
            G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_SRC_ALPHA,G.GL_ONE_MINUS_SRC_ALPHA)
            G.glDepthMask(false);G.glUniform1i(glassLoc,1)
            draw(checkNotNull(waveMesh),checkNotNull(waveStream))
            G.glUniform1i(glassLoc,0);G.glDepthMask(true);G.glDisable(G.GL_BLEND)
        }
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0);G.glDisable(G.GL_DEPTH_TEST)
        hud.draw(f,width,height)
    }
    override fun close(){
        hud.close();scenery.close()
        for(row in shapeMeshes)for(m in row.filterNotNull()){G.glDeleteVertexArrays(1,intArrayOf(m.vao),0);G.glDeleteBuffers(1,intArrayOf(m.vbo),0)}
        for(s in shapeStreams.filterNotNull())G.glDeleteBuffers(1,intArrayOf(s.id),0)
        for(m in listOfNotNull(box,cylinder,sphere,sector,waveMesh)){G.glDeleteVertexArrays(1,intArrayOf(m.vao),0);G.glDeleteBuffers(1,intArrayOf(m.vbo),0)}
        for(s in listOfNotNull(boxStream,cylinderStream,sphereStream,sectorStream,waveStream))G.glDeleteBuffers(1,intArrayOf(s.id),0)
        if(program!=0)G.glDeleteProgram(program)
        program=0;box=null;cylinder=null;sphere=null;sector=null;boxStream=null;cylinderStream=null;sphereStream=null;sectorStream=null;waveMesh=null;waveStream=null
    }
}
