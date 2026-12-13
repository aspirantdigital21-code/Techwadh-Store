package com.techwadh.store

import android.graphics.Color
import android.opengl.GLES30 as G
import android.opengl.Matrix
import com.techwadh.engine.HelixRailway as H
import com.techwadh.engine.RailFrame
import com.techwadh.engine.RailScenery
import com.techwadh.engine.RailRoutes
import com.techwadh.engine.RailPose
import com.techwadh.engine.RailProfile
import com.techwadh.engine.RailVec as V
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.*

/** Original 3D railway. Static infrastructure and dynamic rolling stock use
 * independent instanced batches, one shared lighting program and depth buffer. */
class RailwayPainter:AutoCloseable {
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
    private var coach:Mesh?=null;private var nose:Mesh?=null
    private var coachStream:Stream?=null;private var noseStream:Stream?=null;private var glassStream:Stream?=null
    private val coaches=Batch();private val noses=Batch();private val glass=Batch()
    private var glassLoc=-1;private var atmosphereLoc=-1
    private var box:Mesh?=null;private var cylinder:Mesh?=null
    private var trackBoxes:Stream?=null;private var trackCylinders:Stream?=null
    private var trainBoxes:Stream?=null;private var trainCylinders:Stream?=null
    private val boxes=Batch();private val wheels=Batch()
    private var builtVariant=-1
    private var landscape:Mesh?=null;private var cliff:Mesh?=null
    private var cliffTurn=Long.MIN_VALUE
    private var terrainLoc=-1;private var shiftLoc=-1
    private var vpLoc=-1;private var eyeLoc=-1;private var fogLoc=-1;private var styleLoc=-1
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
        box=mesh(false);cylinder=mesh(true);coach=coachMesh(false);nose=coachMesh(true)
        glassLoc=G.glGetUniformLocation(program,"uGlass");atmosphereLoc=G.glGetUniformLocation(program,"uAtmosphere")
        fun stream():Stream{G.glGenBuffers(1,n,0);check(n[0]!=0);return Stream(n[0])}
        trackBoxes=stream();trackCylinders=stream();trainBoxes=stream();trainCylinders=stream();coachStream=stream();noseStream=stream();glassStream=stream()
    }
    private fun mesh(round:Boolean):Mesh{
        val vertices=ArrayList<Float>()
        fun tri(a:V,b:V,c:V,n:V){for(p in listOf(a,b,c)){vertices.add(p.x.toFloat());vertices.add(p.y.toFloat());vertices.add(p.z.toFloat());vertices.add(n.x.toFloat());vertices.add(n.y.toFloat());vertices.add(n.z.toFloat())}}
        fun quad(a:V,b:V,c:V,d:V,n:V){tri(a,b,c,n);tri(a,c,d,n)}
        if(!round){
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
    /** Original smoothly faceted rounded coach with tapered driving-car ends. */
    private fun coachMesh(taper:Boolean):Mesh{
        val vertices=ArrayList<Float>()
        val sections=doubleArrayOf(-.5,-.44,-.32,0.0,.32,.44,.5)
        val scales=if(taper)doubleArrayOf(.84,.96,1.0,1.0,.96,.70,.32)else doubleArrayOf(.91,1.0,1.0,1.0,1.0,1.0,.91)
        val n=20
        fun point(i:Int,j:Int):V{
            val a=j*2*PI/n;val c=cos(a);val q=sin(a);val k=scales[i]
            fun rounded(x:Double)=sign(x)*abs(x).pow(.43)
            return V(.5*rounded(c)*k,.5*rounded(q)*(if(taper&&i>=5).65+.35*k else 1.0),sections[i])
        }
        fun tri(a:V,b:V,c:V){val d=(b-a).cross(c-a);if(d.norm()<1e-8)return;val normal=d.unit()
            for(p in listOf(a,b,c)){vertices.add(p.x.toFloat());vertices.add(p.y.toFloat());vertices.add(p.z.toFloat());vertices.add(normal.x.toFloat());vertices.add(normal.y.toFloat());vertices.add(normal.z.toFloat())}}
        for(i in 0 until sections.lastIndex)for(j in 0 until n){val a=point(i,j);val b=point(i,j+1);val c=point(i+1,j+1);val d=point(i+1,j);tri(a,b,c);tri(a,c,d)}
        for(j in 0 until n){tri(V(0.0,0.0,-.5),point(0,j+1),point(0,j));tri(V(0.0,0.0,.5),point(sections.lastIndex,j),point(sections.lastIndex,j+1))}
        val data=ByteBuffer.allocateDirect(vertices.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        vertices.forEach{data.put(it)};data.flip()
        val ids=IntArray(1);G.glGenVertexArrays(1,ids,0);val vao=ids[0];G.glGenBuffers(1,ids,0);val vbo=ids[0]
        try{
            check(vao!=0&&vbo!=0);G.glBindVertexArray(vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,vbo)
            G.glBufferData(G.GL_ARRAY_BUFFER,vertices.size*4,data,G.GL_STATIC_DRAW)
            G.glVertexAttribPointer(0,3,G.GL_FLOAT,false,24,0);G.glEnableVertexAttribArray(0)
            G.glVertexAttribPointer(1,3,G.GL_FLOAT,false,24,12);G.glEnableVertexAttribArray(1)
            return Mesh(vao,vbo,vertices.size/6)
        }catch(e:Exception){releaseMesh(Mesh(vao,vbo,0));throw e}
        finally{G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)}
    }
    private fun releaseMesh(m:Mesh?){if(m!=null){G.glDeleteVertexArrays(1,intArrayOf(m.vao),0);G.glDeleteBuffers(1,intArrayOf(m.vbo),0)}}
    private fun terrainMesh(vertices:FloatArray):Mesh?{
        if(vertices.isEmpty())return null
        val data=ByteBuffer.allocateDirect(vertices.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        data.put(vertices).flip()
        val n=IntArray(1);G.glGenVertexArrays(1,n,0);val vao=n[0];G.glGenBuffers(1,n,0);val vbo=n[0]
        try{
            check(vao!=0&&vbo!=0)
            G.glBindVertexArray(vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,vbo);G.glBufferData(G.GL_ARRAY_BUFFER,vertices.size*4,data,G.GL_STATIC_DRAW)
            for((attribute,offset) in listOf(0 to 0,1 to 12,7 to 24)){G.glVertexAttribPointer(attribute,3,G.GL_FLOAT,false,36,offset);G.glEnableVertexAttribArray(attribute)}
            return Mesh(vao,vbo,vertices.size/9)
        }catch(e:Exception){releaseMesh(Mesh(vao,vbo,0));throw e}
        finally{G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)}
    }
    private fun drawTerrain(m:Mesh?,shift:Double){
        if(m==null)return
        G.glUniform1i(terrainLoc,1);G.glUniform1f(shiftLoc,shift.toFloat())
        G.glBindVertexArray(m.vao);G.glDrawArrays(G.GL_TRIANGLES,0,m.count)
        G.glUniform1i(terrainLoc,0)
    }
    private fun block(batch:Batch,p:V,sx:Double,sy:Double,sz:Double,c:Int)=batch.add(p,X*sx,Y*sy,Z*sz,c)
    private fun beam(batch:Batch,a:V,b:V,width:Double,height:Double,c:Int,overlap:Double=0.0){
        val d=b-a;val pose=H.basis((a+b)*.5,d)
        batch.add(pose.center,pose.right*width,pose.up*height,pose.forward*(d.norm()+overlap),c)
    }
    private fun part(batch:Batch,p:RailPose,x:Double,y:Double,z:Double,sx:Double,sy:Double,sz:Double,c:Int){
        batch.add(p.center+p.right*x+p.up*y+p.forward*z,p.right*sx,p.up*sy,p.forward*sz,c)
    }
    private fun terrainColor(v:Int)=when(v){0->rgb(91,119,103);1->rgb(164,99,65);2->rgb(111,153,176);3->rgb(46,54,84);4->rgb(106,112,124);5->rgb(87,145,82);6->rgb(151,177,157);7->rgb(197,130,68);8->rgb(44,118,67);else->rgb(163,112,62)}
    private fun infrastructure(encoded:Int){
        glass.clear();checkNotNull(glassStream).upload(glass,G.GL_STATIC_DRAW)
        val upgraded=encoded>=100;val v=com.techwadh.engine.RailDesign.decode(encoded).environment
        val p=H.profiles[v];val base=terrainColor(v);val dark=mix(base,Color.BLACK,.45)
        val metal=rgb(180,192,199);val bed=rgb(61,71,81);val sleeper=if(v==3)rgb(79,104,143)else rgb(123,99,75)
        boxes.clear();wheels.clear()
        // A vertically periodic canyon/viaduct keeps rebasing invisible, even on hour-long exports.
        for(turn in -7..7){
            val y=-turn*p.pitch
            val coreRadius=p.radius-2.20
            if(!upgraded){
            block(wheels,V(0.0,y-p.pitch*.5,0.0),coreRadius*1.82,p.pitch+.03,coreRadius*1.82,dark)
            for(k in 0 until 4){
                val band=y-p.pitch*(k+.5)/4
                val w=coreRadius*(1.88+0.10*sin(k*2.1))
                block(wheels,V(0.0,band,0.0),w,p.pitch/4+.015,w,mix(base,dark,.15+.13*k))
            }
            for(j in 0 until 18){
                val a=j*2*PI/18
                val radius=coreRadius*(.91+.045*sin(j*2.7))
                val height=p.pitch*(.66+.23*cos(j*1.61))
                val x=cos(a)*radius;val z=sin(a)*radius
                block(wheels,V(x,y-p.pitch*.5,z),.70+.21*sin(j*2.3),height,.76+.18*cos(j*1.9),mix(base,dark,.20+.15*sin(j*3.2)))
            }
            }else{
                // Open steel or stone supporting framework, with no shared solid tower.
                // Natural rock is rendered by a separate non-cylindrical mesh.
                if(v in listOf(3,4,6,9)){
                    val support=if(v==9)rgb(164,151,130)else if(v==6)rgb(205,211,211)else rgb(76,92,113)
                    for(j in 0 until 12){
                        val a=j*2*PI/12;val radial=V(cos(a),0.0,sin(a))
                        val r=p.radius-1.25
                        val top=radial*r+V(0.0,y-.45,0.0)
                        val bottom=top-Y*p.pitch
                        block(boxes,(top+bottom)*.5,if(v==9).72 else .25,p.pitch,if(v==9).72 else .25,support)
                        val nextA=(j+1)*2*PI/12
                        val next=V(cos(nextA)*r,y-.45,sin(nextA)*r)
                        beam(boxes,top,next,.28,.26,support)
                        if(v==3||v==4)beam(boxes,bottom,next,.14,.14,if(v==3)rgb(57,162,189)else support)
                    }
                }
                if(v==8){
                    // Water ribbons descend down the exposed rock face, inside the rails.
                    for(j in 0..2){
                        val a=j*2*PI/3+.5;val radial=V(cos(a),0.0,sin(a))
                        val r=coreRadius*.67
                        val q=radial*r+V(0.0,y-p.pitch*.5,0.0)
                        boxes.add(q,V(-sin(a),0.0,cos(a))*.55,Y*(p.pitch+.02),radial*.10,rgb(116,211,231))
                    }
                }
            }
            val n=96
            for(i in 0 until n){
                val s=(turn+i.toDouble()/n)*p.turnLength
                val next=s+p.turnLength/n
                val a=H.point(p,s);val b=H.point(p,next)
                beam(boxes,a-Y*.24,b-Y*.24,1.68,.27,bed,.012)
                for(side in listOf(-1.0,1.0)){
                    val ra=H.point(p,s,side*H.GAUGE/2)-Y*.045
                    val rb=H.point(p,next,side*H.GAUGE/2)-Y*.045
                    beam(boxes,ra,rb,.075,.09,metal,.009)
                    // Raised edge of the viaduct, distinct from the running rails.
                    val ea=H.point(p,s,side*.79)-Y*.13
                    val eb=H.point(p,next,side*.79)-Y*.13
                    beam(boxes,ea,eb,.075,.10,if(v==3)rgb(60,180,214)else mix(bed,metal,.35),.009)
                }
                if(i%2==0){
                    val q=H.bogie(p,s+p.turnLength/n*.5)
                    part(boxes,q,0.0,-.13,0.0,1.40,.10,.14,sleeper)
                }
                if(i%12==0){
                    val radial=V(a.x,0.0,a.z).unit()
                    val inside=radial*(if(upgraded){if(v in listOf(3,4,6,9))p.radius-1.25 else coreRadius*.24}else coreRadius*.89)+V(0.0,a.y-.64,0.0)
                    val outside=a-Y*.64
                    beam(boxes,inside,outside,.38,.30,mix(bed,metal,.24))
                    // Vertical piers between stacked viaduct decks.
                    val col=radial*(p.radius-.78)+V(0.0,a.y-p.pitch*.5-.25,0.0)
                    block(boxes,col,.23,p.pitch-.35,.23,mix(bed,metal,.18))
                }
            }
        }
        checkNotNull(trackBoxes).upload(boxes,G.GL_STATIC_DRAW)
        checkNotNull(trackCylinders).upload(wheels,G.GL_STATIC_DRAW)
        releaseMesh(landscape);landscape=null;releaseMesh(cliff);cliff=null;cliffTurn=Long.MIN_VALUE
        if(upgraded)landscape=terrainMesh(RailScenery.landscape(v,p))
        builtVariant=encoded
    }
    private fun longitudinalInfrastructure(f:RailFrame,key:Int){
        val route=f.design.route;val v=f.design.environment
        boxes.clear();wheels.clear();glass.clear()
        val period=RailRoutes.length(route)
        val n=ceil(period/1.1).toInt()
        val metal=rgb(194,205,214);val bed=rgb(76,83,87);val sleeper=rgb(129,99,71)
        val support=if(route==2)rgb(205,205,194) else rgb(150,146,133)
        for(tile in -2..2)for(i in 0 until n){
            val s=(tile+i.toDouble()/n)*period;val next=s+period/n
            for(lane in 0..1){
                val a=RailRoutes.point(route,s,lane*RailRoutes.LANE_GAP);val b=RailRoutes.point(route,next,lane*RailRoutes.LANE_GAP)
                beam(boxes,a-Y*.24,b-Y*.24,1.66,.27,bed,.025)
                for(side in listOf(-1.0,1.0)){
                    val offset=lane*RailRoutes.LANE_GAP+side*H.GAUGE/2
                    beam(boxes,RailRoutes.point(route,s,offset)-Y*.045,RailRoutes.point(route,next,offset)-Y*.045,.075,.09,metal,.015)
                }
                val q=RailRoutes.bogie(route,(s+next)*.5,lane)
                part(boxes,q,0.0,-.13,0.0,1.43,.10,.19,sleeper)
                if(i%7==0){
                    val h=when(route){2->a.y+1.0;3->a.y+8;5->a.y+1.6;6->a.y+14.8;else->1.2}
                    block(boxes,a-Y*(h*.5+.30),.58,h,.65,support)
                }
                if(route==2||route==3||route==5){
                    val edge=if(lane==0)-.85 else .85
                    val offset=lane*RailRoutes.LANE_GAP+edge
                    beam(boxes,RailRoutes.point(route,s,offset)-Y*.12,RailRoutes.point(route,next,offset)-Y*.12,.12,.18,support,.02)
                    if(i%3==0&&route==3)part(boxes,q,edge,.15,0.0,.10,.62,.11,support)
                }
                if(route==5&&i in n/3..n/3+n/9){
                    val side=if(lane==0)-1.0 else 1.0
                    part(boxes,q,side*1.55,.05,0.0,1.30,.32,period/n+.025,rgb(201,205,200))
                    part(boxes,q,side*1.05,.23,0.0,.12,.028,period/n+.02,rgb(243,192,52))
                    part(boxes,q,side*1.65,2.60,0.0,1.65,.10,period/n+.025,rgb(117,154,175))
                    if(i%4==0)part(boxes,q,side*2.13,1.35,0.0,.12,2.5,.12,rgb(102,115,125))
                }
                if(route==6&&q.center.y<.5){
                    val step=period/n
                    for(k in 0 until 12){
                        val a0=k*PI/12;val a1=(k+1)*PI/12
                        val p0=q.center+q.right*(1.53*cos(a0))+Y*(.17+2.68*sin(a0))
                        val p1=q.center+q.right*(1.53*cos(a1))+Y*(.17+2.68*sin(a1))
                        val d=p1-p0;val radial=(q.right*cos((a0+a1)/2)+Y*sin((a0+a1)/2)).unit()
                        val center=(p0+p1)*.5
                        glass.add(center,q.forward*(step+.035),radial*.035,d*1.025,rgb(117,210,226))
                        if(i%3==0)boxes.add(center,q.forward*.11,radial*.11,d*1.03,rgb(184,217,220))
                    }
                    for(side in listOf(-1.0,1.0))part(boxes,q,side*1.55,.12,0.0,.18,.42,step+.025,rgb(120,169,185))
                }
                if(route==4&&i in n/3..n/2){
                    // Separate stone-lined hollow bore per track, open at each portal.
                    val c=if(i==n/3||i==n/2)rgb(178,168,143)else rgb(104,100,94)
                    for(k in 0 until 10){
                        val angle=k*PI/10;val angle2=(k+1)*PI/10
                        val p0=q.center+q.right*(1.46*cos(angle))+Y*(.25+2.65*sin(angle))
                        val p1=q.center+q.right*(1.46*cos(angle2))+Y*(.25+2.65*sin(angle2))
                        beam(boxes,p0,p1,.26,period/n+.12,c,.08)
                    }
                    part(boxes,q,-1.47,.21,0.0,.26,.60,period/n+.1,c)
                    part(boxes,q,1.47,.21,0.0,.26,.60,period/n+.1,c)
                }
            }
        }
        checkNotNull(trackBoxes).upload(boxes,G.GL_STATIC_DRAW);checkNotNull(trackCylinders).upload(wheels,G.GL_STATIC_DRAW)
        releaseMesh(landscape);landscape=null;releaseMesh(cliff);cliff=null;cliffTurn=Long.MIN_VALUE
        landscape=terrainMesh(RailScenery.routeLandscape(route,v))
        if(route==6){
            for(tile in -2..2){
                // A translucent sea surface over the descending route and marine terrain.
                block(glass,V(0.0,0.0,(tile+.5)*RailRoutes.PERIOD_Z),184.0,.035,RailRoutes.PERIOD_Z,rgb(72,156,190))
            }
        }
        checkNotNull(glassStream).upload(glass,G.GL_STATIC_DRAW);builtVariant=key
    }
    private fun rollingStock(f:RailFrame,look:StudioLook){
        boxes.clear();wheels.clear();coaches.clear();noses.clear()
        appendStock(f,look,0,1,if(f.design.route==0)f.localDistance else RailRoutes.local(f),f.wagons)
        if(f.design.route!=0){
            val period=RailRoutes.length(f.design.route)
            val raw=period*.32-f.distance*.86
            val phase=raw-floor(raw/period)*period
            val center=RailRoutes.local(f)-min(50.0,f.wagons*f.spacing*.45)
            val near=phase+round((center-phase)/period)*period
            // Traffic in the opposite lane repeats at one route period.
            for(copy in -1..1){
                val head=near+copy*period
                if(abs(head-center)<period*.82)appendStock(f,look.copy(first=look.second,second=look.first),1,-1,head,min(16,f.wagons))
            }
        }
        if(f.design.route==6){
            val head=RailRoutes.point(6,RailRoutes.local(f))
            for(i in 0 until 28){
                val phase=f.distance*.12+i*2.37;val z=head.z+(i%7-3)*9.0+3*sin(phase*.43)
                val q=RailRoutes.centerAtZ(6,z);val side=if(i%2==0)1.0 else -1.0
                val x=q.x+side*(7.5+3.5*sin(phase));val y=-5.5-2.5*cos(phase*.51)
                val color=if(i%3==0)rgb(231,178,83)else rgb(111,184,187)
                val pos=V(x,y,z)
                noses.add(pos,X*.28,Y*.38,Z*.83,color)
                boxes.add(pos-Z*.46,X*.06,Y*.32,Z*.18,color)
            }
        }
        checkNotNull(trainBoxes).upload(boxes,G.GL_STREAM_DRAW)
        checkNotNull(trainCylinders).upload(wheels,G.GL_STREAM_DRAW)
        checkNotNull(coachStream).upload(coaches,G.GL_STREAM_DRAW);checkNotNull(noseStream).upload(noses,G.GL_STREAM_DRAW)
    }
    private fun appendStock(f:RailFrame,look:StudioLook,lane:Int,direction:Int,head:Double,count:Int){
        val route=f.design.route
        val p=f.profile;val chassis=rgb(43,49,58);val rim=rgb(137,149,160);val tire=rgb(28,34,43)
        fun car(d:Double)=if(route==0)H.car(p,d,f.bogieOffset)else RailRoutes.car(route,d,f.bogieOffset,lane,direction)
        fun bogie(d:Double)=if(route==0)H.bogie(p,d)else RailRoutes.bogie(route,d,lane,direction)
        for(i in 0..count){
            val s=head-i*f.spacing*direction;val pose=car(s);val lead=i==0
            val curated=f.design.world!=0
            val paint=if(curated||lead)look.first else mix(look.first,look.second,(i%7)/6.0)
            val length=f.bodyLength
            part(boxes,pose,0.0,.43,0.0,1.17,.16,length,chassis)
            if(f.upgraded){
                val z=length*.5
                if(curated&&f.design.engine!=2&&f.design.stock==1){
                    val modern=f.design.world in 2..4
                    val cab=lead||i==count
                    val body=if(cab&&modern)noses else coaches
                    val oriented=if(i==count&&modern)RailPose(pose.center,pose.right*(-1.0),pose.up,pose.forward*(-1.0))else pose
                    part(body,oriented,0.0,1.04,0.0,1.12,1.02,length*.97,paint)
                    val glassColor=if(f.design.world==6)rgb(238,197,110)else rgb(28,53,72)
                    for(side in listOf(-1.0,1.0)){
                        part(boxes,pose,side*.561,.78,0.0,.026,.10,length*.84,look.second)
                        val windows=if(f.design.world==2)4 else 5
                        for(k in 0 until windows){
                            val zz=length*(-.29+k*.58/(windows-1))
                            if(!cab||!modern||abs(zz)<length*.26)part(boxes,pose,side*.561,1.20,zz,.026,if(f.design.world==1).38 else .32,length*(if(windows==4).125 else .101),glassColor)
                        }
                        if(f.design.world==2)for(d in listOf(-1.0,1.0)){
                            part(boxes,pose,side*.562,1.06,d*length*.31,.028,.78,length*.14,mix(paint,chassis,.10))
                            part(boxes,pose,side*.582,1.26,d*length*.31,.025,.25,length*.10,glassColor)
                        }
                    }
                    if(cab){
                        val d=if(i==count&&modern)-1.0 else 1.0
                        part(boxes,pose,0.0,1.22,d*length*(if(modern).445 else .487),if(modern).66 else .84,.29,.05,rgb(30,57,76))
                        for(side in listOf(-1.0,1.0))part(boxes,pose,side*.22,.88,d*length*.484,.15,.13,.06,if(d>0)rgb(255,238,170)else rgb(232,55,42))
                    }
                    if(lead&&f.design.world!=3){
                        part(boxes,pose,0.0,1.60,-length*.15,.58,.065,.70,chassis)
                        part(boxes,pose,0.0,1.70,-length*.15,.10,.18,.42,rim)
                    }
                }else if(!lead&&curated&&f.design.stock==1){
                    part(coaches,pose,0.0,1.04,0.0,1.12,1.02,length*.97,paint)
                    for(side in listOf(-1.0,1.0)){
                        part(boxes,pose,side*.561,.79,0.0,.025,.11,length*.86,look.second)
                        for(k in 0..4)part(boxes,pose,side*.561,1.20,length*(-.32+k*.16),.026,.34,length*.12,rgb(53,75,85))
                    }
                }else if(lead&&f.design.engine==2){
                    val boiler=pose.center+pose.up*1.0+pose.forward*(length*.09)
                    wheels.add(boiler,pose.right*.87,pose.forward*(length*.68),pose.up*.87,mix(paint,chassis,.48))
                    part(boxes,pose,0.0,1.06,-length*.33,1.10,1.03,length*.30,paint)
                    part(boxes,pose,0.0,1.64,-length*.33,1.18,.12,length*.34,chassis)
                    part(boxes,pose,0.0,1.34,-length*.35,1.12,.28,length*.15,rgb(42,76,94))
                    part(wheels,pose,0.0,1.60,length*.31,.25,.47,.25,chassis)
                    part(wheels,pose,0.0,1.86,length*.31,.37,.10,.37,chassis)
                    part(wheels,pose,0.0,1.52,0.0,.35,.23,.35,rim)
                    part(boxes,pose,0.0,.58,length*.47,1.13,.22,.10,rgb(170,44,35))
                    part(wheels,pose,0.0,1.10,length*.44,.22,.22,.11,rgb(255,226,151))
                    for(side in listOf(-1.0,1.0))part(boxes,pose,side*.58,.36,0.0,.06,.08,length*.66,rim)
                }else if(lead&&f.design.engine==1){
                    part(boxes,pose,0.0,1.05,-length*.25,1.10,1.05,length*.47,paint)
                    part(boxes,pose,0.0,1.20,length*.22,1.05,1.35,length*.46,paint)
                    part(boxes,pose,0.0,1.92,length*.21,1.14,.09,length*.48,chassis)
                    part(boxes,pose,0.0,1.57,length*.455,.87,.36,.035,rgb(33,65,85))
                    for(side in listOf(-1.0,1.0)){
                        part(boxes,pose,side*.535,1.54,length*.22,.025,.35,length*.33,rgb(33,65,85))
                        for(k in 0..6)part(boxes,pose,side*.56,1.04,-length*.44+k*length*.055,.04,.37,.055,chassis)
                        part(boxes,pose,side*.56,.76,0.0,.04,.11,length*.91,rgb(238,210,122))
                        part(boxes,pose,side*.32,.84,length*.47,.14,.15,.05,rgb(255,232,174))
                    }
                    part(boxes,pose,0.0,1.63,-length*.25,.64,.15,length*.28,chassis)
                }else if(lead){
                    part(boxes,pose,0.0,.91,-length*.12,1.04,.82,length*.67,paint)
                    part(boxes,pose,0.0,1.12,length*.29,1.12,1.13,length*.33,paint)
                    part(boxes,pose,0.0,1.72,length*.26,1.16,.13,length*.43,mix(paint,rim,.35))
                    part(boxes,pose,0.0,1.43,z-.13,.90,.30,.045,rgb(34,72,91))
                    part(boxes,pose,0.0,1.43,z-.103,.046,.31,.03,rim)
                    part(boxes,pose,0.0,.56,z-.04,1.12,.20,.12,rgb(234,185,57))
                    for(side in listOf(-1.0,1.0)){
                        part(boxes,pose,side*.568,1.40,length*.29,.025,.31,length*.23,rgb(35,71,89))
                        part(boxes,pose,side*.34,.88,z-.10,.17,.16,.055,rgb(255,236,169))
                        for(k in 0..7)part(boxes,pose,side*.53,.96,-length*.36+k*length*.058,.035,.27,.055,chassis)
                        part(boxes,pose,side*.57,.61,0.0,.045,.09,length*.85,rim)
                    }
                    part(boxes,pose,0.0,1.39,-length*.18,.69,.14,length*.35,chassis)
                }else when(f.design.stock){
                    1->{
                        part(boxes,pose,0.0,1.02,0.0,1.10,1.00,length*.94,paint)
                        part(boxes,pose,0.0,1.52,0.0,1.12,.09,length*.96,mix(paint,Color.WHITE,.34))
                        for(side in listOf(-1.0,1.0)){
                            for(k in 0..5)part(boxes,pose,side*.557,1.18,-length*.34+k*length*.12,.026,.30,length*.086,rgb(30,67,90))
                            for(end in listOf(-1.0,1.0))part(boxes,pose,side*.56,.97,end*length*.41,.028,.76,length*.09,mix(paint,rim,.44))
                            part(boxes,pose,side*.56,.80,0.0,.035,.065,length*.92,rgb(229,231,216))
                        }
                    }
                    2->{
                        wheels.add(pose.center+pose.up*1.01,pose.right*1.06,pose.forward*(length*.90),pose.up*1.06,mix(paint,rim,.24))
                        for(end in listOf(-1.0,1.0))part(boxes,pose,0.0,.60,end*length*.27,1.06,.25,.18,chassis)
                        for(k in 0..6)part(boxes,pose,.55,.65+k*.11,length*.26,.055,.033,.21,rim)
                        part(boxes,pose,0.0,1.59,0.0,.26,.14,.32,chassis)
                    }
                    else->{
                        val h=.89
                        part(boxes,pose,0.0,.53+h/2,0.0,1.08,h,length*.94,paint)
                        part(boxes,pose,0.0,.53+h,0.0,1.12,.055,length*.96,mix(paint,Color.WHITE,.24))
                        for(side in listOf(-1.0,1.0)){
                            for(k in 0..15)part(boxes,pose,side*.555,.53+h/2,-length*.43+k*length*.057,.038,h*.86,.038,mix(paint,Color.WHITE,.20))
                            for(end in listOf(-1.0,1.0))part(boxes,pose,side*.56,.96,end*length*.45,.055,.86,.07,rim)
                            part(boxes,pose,side*.56,.79,length*.29,.025,.12,.31,mix(paint,Color.WHITE,.58))
                        }
                    }
                }
            }else if(lead){
                // Original electric freight locomotive, cab and stepped long hood.
                part(boxes,pose,0.0,.82,-.22,1.02,.64,1.07,paint)
                part(boxes,pose,0.0,1.05,.46,1.12,.91,.62,paint)
                part(boxes,pose,0.0,1.55,.46,1.17,.08,.69,mix(paint,Color.WHITE,.28))
                part(boxes,pose,0.0,1.27,.779,.83,.25,.022,rgb(35,66,83))
                part(boxes,pose,0.0,1.27,.795,.038,.26,.025,rgb(177,191,197))
                for(side in listOf(-1.0,1.0)){
                    part(boxes,pose,side*.569,1.27,.46,.024,.25,.36,rgb(36,65,81))
                    part(boxes,pose,side*.34,.69,.79,.16,.13,.045,rgb(255,226,151))
                    part(boxes,pose,side*.525,.77,-.28,.022,.18,.74,mix(chassis,rim,.35))
                }
                part(boxes,pose,0.0,.42,.88,1.06,.18,.14,rgb(196,160,63))
                part(boxes,pose,0.0,1.19,-.39,.64,.10,.28,chassis)
            }else{
                // Alternating container wagons and mineral hoppers; roof ribs and corner beams.
                val h=if(i%5==0).67 else .87
                part(boxes,pose,0.0,.52+h/2,0.0,1.08,h,1.52,paint)
                part(boxes,pose,0.0,.53+h,0.0,1.12,.055,1.56,mix(paint,Color.WHITE,.22))
                for(side in listOf(-1.0,1.0)){
                    part(boxes,pose,side*.55,.62,0.0,.04,.10,1.53,mix(paint,chassis,.36))
                    for(k in -3..3)part(boxes,pose,side*.555,.53+h/2,k*.20,.045,h*.87,.045,mix(paint,Color.WHITE,.17))
                    part(boxes,pose,side*.555,.76,0.0,.025,.085,.31,mix(paint,Color.WHITE,.58))
                }
            }
            for(b in listOf(-f.bogieOffset,f.bogieOffset)){
                for(axle in if(f.upgraded)listOf(-.16,.16) else listOf(0.0)){
                val bog=bogie(s+(b+axle)*direction)
                part(boxes,bog,0.0,.27,0.0,1.02,.12,.33,chassis)
                part(boxes,bog,0.0,H.WHEEL_RADIUS,0.0,.96,.07,.07,rim)
                val theta=(f.distance*(if(direction==1)1.0 else .86)-i*f.spacing+b+axle)/H.WHEEL_RADIUS
                // Cylinder axis is the rail lateral direction; wheel spokes rotate with travelled distance.
                val wx=bog.forward*cos(theta)+bog.up*sin(theta)
                val wz=wx.cross(bog.right).unit()
                for(side in listOf(-1.0,1.0)){
                    val center=bog.center+bog.right*(side*H.GAUGE/2)+bog.up*H.WHEEL_RADIUS
                    wheels.add(center,wx*(2*H.WHEEL_RADIUS),bog.right*.105,wz*(2*H.WHEEL_RADIUS),tire)
                    wheels.add(center+bog.right*(side*.058),wx*.27,bog.right*.034,wz*.27,rim)
                    boxes.add(center+bog.right*(side*.079),wx*.28,bog.right*.025,wz*.045,chassis)
                }
            }
            }
            if(i<count){
                val behind=car(s-f.spacing*direction)
                val a=pose.center+pose.up*.35-pose.forward*(length/2)
                val b=behind.center+behind.up*.35+behind.forward*(length/2)
                beam(boxes,a,b,.115,.095,rim,.04)
            }
        }
    }
    private fun draw(mesh:Mesh,stream:Stream){
        if(stream.count==0)return
        G.glBindVertexArray(mesh.vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,stream.id)
        for(i in 0..3){val a=i+2;G.glVertexAttribPointer(a,4,G.GL_FLOAT,false,76,i*16);G.glEnableVertexAttribArray(a);G.glVertexAttribDivisor(a,1)}
        G.glVertexAttribPointer(6,3,G.GL_FLOAT,false,76,64);G.glEnableVertexAttribArray(6);G.glVertexAttribDivisor(6,1)
        G.glDrawArraysInstanced(G.GL_TRIANGLES,0,mesh.count,stream.count)
    }
    fun draw(frame:RailFrame,width:Int,height:Int,look:StudioLook){
        check(program!=0)
        val route=frame.design.route
        val terrainKey=if(route!=0)1000+route*10+frame.design.environment else if(frame.upgraded)100+frame.design.environment else frame.variant
        if(builtVariant!=terrainKey){if(route==0)infrastructure(terrainKey)else longitudinalInfrastructure(frame,terrainKey)}
        if(route==0&&frame.upgraded&&cliffTurn!=frame.turns){releaseMesh(cliff);cliff=null;cliff=terrainMesh(RailScenery.core(frame.design.environment,frame.profile,frame.turns));cliffTurn=frame.turns}
        rollingStock(frame,look)
        val aspect=width.toDouble()/height.coerceAtLeast(1)
        val camera=H.camera(frame,aspect);val e=camera.eye;val t=camera.target
        Matrix.setLookAtM(view,0,e.x.toFloat(),e.y.toFloat(),e.z.toFloat(),t.x.toFloat(),t.y.toFloat(),t.z.toFloat(),0f,1f,0f)
        Matrix.perspectiveM(projection,0,44f,aspect.toFloat(),.18f,180f)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glClearDepthf(1f);G.glClear(G.GL_DEPTH_BUFFER_BIT)
        G.glDisable(G.GL_CULL_FACE);G.glUseProgram(program)
        G.glUniformMatrix4fv(vpLoc,1,false,vp,0);G.glUniform3f(eyeLoc,e.x.toFloat(),e.y.toFloat(),e.z.toFloat())
        val submerged=route==6&&e.y<.5
        val atmosphere=if(submerged)1 else if(frame.design.world==6)2 else 0
        val sky=if(submerged)rgb(30,103,142) else if(frame.design.world==6)rgb(39,53,83) else if(route==2||route==6)rgb(132,198,229) else if(frame.upgraded)when(frame.design.environment){0,5,9->rgb(158,195,219);1,7->rgb(233,188,139);2->rgb(190,221,235);3->rgb(21,32,67);4->rgb(162,177,199);6->rgb(116,196,220);else->rgb(151,207,183)}else look.background
        if(frame.upgraded){G.glClearColor(Color.red(sky)/255f,Color.green(sky)/255f,Color.blue(sky)/255f,1f);G.glClear(G.GL_COLOR_BUFFER_BIT)}
        G.glUniform3f(fogLoc,Color.red(sky)/255f,Color.green(sky)/255f,Color.blue(sky)/255f)
        G.glUniform1i(styleLoc,look.style);G.glUniform1i(terrainLoc,0);G.glUniform1i(glassLoc,0);G.glUniform1i(atmosphereLoc,atmosphere)
        if(frame.upgraded){drawTerrain(landscape,if(route==0)t.y else 0.0);drawTerrain(cliff,0.0)}
        draw(checkNotNull(cylinder),checkNotNull(trackCylinders));draw(checkNotNull(box),checkNotNull(trackBoxes))
        draw(checkNotNull(box),checkNotNull(trainBoxes));draw(checkNotNull(cylinder),checkNotNull(trainCylinders))
        draw(checkNotNull(coach),checkNotNull(coachStream));draw(checkNotNull(nose),checkNotNull(noseStream))
        if(route==6){G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_SRC_ALPHA,G.GL_ONE_MINUS_SRC_ALPHA);G.glDepthMask(false);G.glUniform1i(glassLoc,1)
            draw(checkNotNull(box),checkNotNull(glassStream));G.glUniform1i(glassLoc,0);G.glDepthMask(true);G.glDisable(G.GL_BLEND)}
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0);G.glDisable(G.GL_DEPTH_TEST)
    }
    override fun close(){
        for(m in listOfNotNull(box,cylinder,landscape,cliff,coach,nose)){G.glDeleteVertexArrays(1,intArrayOf(m.vao),0);G.glDeleteBuffers(1,intArrayOf(m.vbo),0)}
        for(s in listOfNotNull(trackBoxes,trackCylinders,trainBoxes,trainCylinders,coachStream,noseStream,glassStream))G.glDeleteBuffers(1,intArrayOf(s.id),0)
        if(program!=0)G.glDeleteProgram(program)
        program=0;box=null;cylinder=null;coach=null;nose=null;coachStream=null;noseStream=null;glassStream=null;landscape=null;cliff=null;cliffTurn=Long.MIN_VALUE;trackBoxes=null;trackCylinders=null;trainBoxes=null;trainCylinders=null;builtVariant=-1
    }
}
