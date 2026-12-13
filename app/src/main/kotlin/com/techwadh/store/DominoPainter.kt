package com.techwadh.store
import android.graphics.Color
import android.opengl.GLES30 as G
import android.opengl.Matrix
import com.techwadh.engine.DominoFrame
import com.techwadh.engine.DominoLayout
import com.techwadh.engine.DominoJourney
import com.techwadh.engine.DominoDesign
import com.techwadh.engine.RailVec as V
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.*

/** Independent original product studio, instanced bevel meshes, planar mirror
 * pass, soft contact shadows and analytic studio-light highlights. */
class DominoPainter:AutoCloseable{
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
    private var vpLoc=-1;private var eyeLoc=-1;private var styleLoc=-1;private var passLoc=-1;private var floorLoc=-1
    private val view=FloatArray(16);private val projection=FloatArray(16);private val vp=FloatArray(16)
    private val X=V(1.0,0.0,0.0);private val Y=V(0.0,1.0,0.0);private val Z=V(0.0,0.0,1.0)
    private val meshes=arrayOfNulls<Mesh>(8)
    private val streams=arrayOfNulls<Stream>(8)
    private val batches=Array(8){Batch()}
    private val reflectionBatches=Array(8){Batch()}
    private var layout:DominoLayout?=null
    private var journey:DominoJourney?=null
    private var revision=0
    private var revisionLoc=-1
    private val glow=Batch()
    private val plane=Batch()
    private var key=-1;private var count=-1
    private fun rgb(r:Int,g:Int,b:Int)=Color.rgb(r.coerceIn(0,255),g.coerceIn(0,255),b.coerceIn(0,255))
    private fun mix(a:Int,b:Int,t:Double)=rgb((Color.red(a)*(1-t)+Color.red(b)*t).toInt(),(Color.green(a)*(1-t)+Color.green(b)*t).toInt(),(Color.blue(a)*(1-t)+Color.blue(b)*t).toInt())
    private fun shader(type:Int,src:String):Int{
        val id=G.glCreateShader(type);G.glShaderSource(id,src);G.glCompileShader(id)
        val result=IntArray(1);G.glGetShaderiv(id,G.GL_COMPILE_STATUS,result,0)
        if(result[0]==0){val log=G.glGetShaderInfoLog(id);G.glDeleteShader(id);error(log)}
        return id
    }
    fun initialize(){
        val vs=shader(G.GL_VERTEX_SHADER,VERTEX)
        val fs=try{shader(G.GL_FRAGMENT_SHADER,FRAGMENT)}catch(e:Exception){G.glDeleteShader(vs);throw e}
        program=G.glCreateProgram();G.glAttachShader(program,vs);G.glAttachShader(program,fs);G.glLinkProgram(program);G.glDeleteShader(vs);G.glDeleteShader(fs)
        val n=IntArray(1);G.glGetProgramiv(program,G.GL_LINK_STATUS,n,0);check(n[0]!=0){G.glGetProgramInfoLog(program)}
        vpLoc=G.glGetUniformLocation(program,"uVP");eyeLoc=G.glGetUniformLocation(program,"uEye");styleLoc=G.glGetUniformLocation(program,"uStyle")
        passLoc=G.glGetUniformLocation(program,"uPass");floorLoc=G.glGetUniformLocation(program,"uFloor");revisionLoc=G.glGetUniformLocation(program,"uRevision")
        for(i in meshes.indices){meshes[i]=mesh(i);G.glGenBuffers(1,n,0);check(n[0]!=0);streams[i]=Stream(n[0])}
    }
    // 0 rounded phone, 1 tile, 2 ingot, 3 slab, 4 crystal, 5 metal,
    // 6 lens cylinder (local Z axis), 7 horizontal unit shadow/floor quad.
    private fun mesh(kind:Int):Mesh{
        val data=ArrayList<Float>()
        fun tri(a:V,b:V,c:V,n:V){for(p in listOf(a,b,c)){data.add(p.x.toFloat());data.add(p.y.toFloat());data.add(p.z.toFloat());data.add(n.x.toFloat());data.add(n.y.toFloat());data.add(n.z.toFloat())}}
        fun quad(a:V,b:V,c:V,d:V,n:V){tri(a,b,c,n);tri(a,c,d,n)}
        if(kind==7){quad(V(-.5,0.0,-.5),V(.5,0.0,-.5),V(.5,0.0,.5),V(-.5,0.0,.5),Y)}
        else if(kind==6){
            for(i in 0 until 24){
                val a=2*PI*i/24;val b=2*PI*(i+1)/24
                val p=V(cos(a)*.5,sin(a)*.5,0.0);val q=V(cos(b)*.5,sin(b)*.5,0.0)
                quad(p-Z*.5,q-Z*.5,q+Z*.5,p+Z*.5,V(cos((a+b)/2),sin((a+b)/2),0.0))
                tri(Z*.5,p+Z*.5,q+Z*.5,Z);tri(Z*(-.5),q-Z*.5,p-Z*.5,Z*(-1.0))
            }
        }else{
            val rad=when(kind){0->.13;1->.06;2->.13;3->.075;4->.24;else->.035}
            val bevel=when(kind){0->.045;2->.13;4->.18;else->.065}
            val corners=if(kind==4)1 else 5
            val rings=listOf(-.5 to bevel,-.5+bevel to 0.0,.5-bevel to 0.0,.5 to bevel)
            fun ring(z:Double,inset:Double):List<V>{
                val out=ArrayList<V>();val r=(rad-inset*.4).coerceAtLeast(.015)
                val h=.5-inset
                for(c in 0..3){
                    val a=c*PI*.5;val cx=if(c==0||c==3)h-r else -h+r
                    val cy=if(c<2)h-r else -h+r
                    for(k in 0..corners){val theta=a+k*PI*.5/corners;out.add(V(cx+r*cos(theta),cy+r*sin(theta),z))}
                }
                return out
            }
            val rr=rings.map{ring(it.first,it.second)}
            for(k in 0 until 3){
                val a=rr[k];val b=rr[k+1]
                for(i in a.indices){val j=(i+1)%a.size;val cross=(a[j]-a[i]).cross(b[i]-a[i]);if(cross.norm()>1e-8){val n=cross.unit();quad(a[i],a[j],b[j],b[i],n)}}
            }
            for(i in rr[0].indices){val j=(i+1)%rr[0].size;tri(V(0.0,0.0,-.5),rr[0][j],rr[0][i],Z*(-1.0));tri(V(0.0,0.0,.5),rr[3][i],rr[3][j],Z)}
        }
        val b=ByteBuffer.allocateDirect(data.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for(v in data)b.put(v);b.flip()
        val n=IntArray(1);G.glGenVertexArrays(1,n,0);val vao=n[0];G.glGenBuffers(1,n,0);val vbo=n[0]
        check(vao!=0&&vbo!=0)
        G.glBindVertexArray(vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,vbo);G.glBufferData(G.GL_ARRAY_BUFFER,data.size*4,b,G.GL_STATIC_DRAW)
        G.glVertexAttribPointer(0,3,G.GL_FLOAT,false,24,0);G.glEnableVertexAttribArray(0)
        G.glVertexAttribPointer(1,3,G.GL_FLOAT,false,24,12);G.glEnableVertexAttribArray(1)
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)
        return Mesh(vao,vbo,data.size/6)
    }
    private fun draw(mesh:Mesh,stream:Stream){
        if(stream.count==0)return
        G.glBindVertexArray(mesh.vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,stream.id)
        for(i in 0..3){val a=i+2;G.glVertexAttribPointer(a,4,G.GL_FLOAT,false,76,i*16);G.glEnableVertexAttribArray(a);G.glVertexAttribDivisor(a,1)}
        G.glVertexAttribPointer(6,3,G.GL_FLOAT,false,76,64);G.glEnableVertexAttribArray(6);G.glVertexAttribDivisor(6,1)
        G.glDrawArraysInstanced(G.GL_TRIANGLES,0,mesh.count,stream.count)
    }

    private fun item(i:Int,p:V,x:V,y:V,z:V,color:Int,mirror:Boolean=true){
        batches[i].add(p,x,y,z,color)
        if(mirror){
            fun flip(v:V)=V(v.x,-v.y,v.z)
            reflectionBatches[i].add(flip(p),flip(x),flip(y),flip(z),color)
        }
    }
    private val hsv=FloatArray(3)
    private fun color(i:Int,n:Int,look:StudioLook,d:DominoDesign):Int{
        if(d.palette==1)return mix(look.first,look.second,i.toDouble()/max(1,n-1))
        Color.colorToHSV(look.first,hsv);hsv[0]=(i*29f+hsv[0])%360f;hsv[1]=.78f;hsv[2]=.96f;return Color.HSVToColor(hsv)
    }
    private fun studioColor(look:StudioLook):Int=when(look.backdrop){
        0->look.background
        1->rgb(187,202,222)
        2->rgb(36,43,58)
        else->rgb(224,218,207)
    }
    private fun drawBatch(i:Int,b:Batch){val s=checkNotNull(streams[i]);s.upload(b,G.GL_STREAM_DRAW);draw(checkNotNull(meshes[i]),s)}
    fun draw(f:DominoFrame,width:Int,height:Int,look:StudioLook){
        val d=f.design
        if(key!=f.variant||count!=f.parameter||revision!=f.version){
            val n=DominoDesign.counts[f.parameter]
            if(f.version==2&&d.mode==0){journey=DominoJourney(d,n);layout=null}else{layout=DominoLayout(d,n,f.version);journey=null}
            key=f.variant;count=f.parameter;revision=f.version
        }
        val cam=journey?.view(f.seconds)?:checkNotNull(layout).view(f.seconds)
        val poses=journey?.poses(f.seconds)?:checkNotNull(layout).poses(f.seconds)
        glow.clear();plane.clear()
        for(b in batches)b.clear();for(b in reflectionBatches)b.clear()
        val bg=studioColor(look)
        val aspect=width.toDouble()/height.coerceAtLeast(1)
        val span=cam.span.coerceAtLeast(.10);val vertical=span/min(1.0,aspect)
        // Camera-relative positions improve precision in macro shots.
        val focus=cam.focus;val eye=cam.eye-focus
        Matrix.setLookAtM(view,0,eye.x.toFloat(),eye.y.toFloat(),eye.z.toFloat(),0f,0f,0f,0f,1f,0f)
        Matrix.orthoM(projection,0,(-vertical*aspect*.5).toFloat(),(vertical*aspect*.5).toFloat(),(-vertical*.5).toFloat(),(vertical*.5).toFloat(),.001f,(eye.norm()+vertical*10+80).toFloat())
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        val floor=-focus.y
        // All model geometry uses an oriented lower-edge pivot, with contact
        // height compensation for finite thickness. Detailed parts follow pose.
        for((i,pose) in poses.withIndex()){
            val p=pose.piece;val size=p.size
            val base=V(p.x-focus.x,floor,p.z-focus.z)
            if(hypot(base.x,base.z)>vertical*1.25+size*3)continue
            val x=V(cos(p.yaw),0.0,-sin(p.yaw))
            val forward=V(sin(p.yaw),0.0,cos(p.yaw))
            val angle=pose.angle
            val up=Y*cos(angle)+forward*sin(angle)
            val normal=forward*cos(angle)-Y*sin(angle)
            val widthRatio=when(d.model){0->.49;1->.48;2->.62;3->.55;4->.57;else->.53}
            val thickness=when(d.model){0->.085;1->.14;2->.23;3->.12;4->.21;else->.065}
            val w=widthRatio*size;val depth=thickness*size
            val pivot=base+Y*(depth*.5*abs(sin(angle))+.001*size)
            fun local(a:Double,b:Double,c:Double)=pivot+x*(a*size)+up*(b*size)+normal*(c*size)
            val c=if(pose.colorIndex<0)color(i,poses.size,look,d)else if(d.palette==1)mix(look.first,look.second,(1-cos(2*PI*pose.colorIndex/DominoJourney.COLORS))*.5)else {
                Color.colorToHSV(look.first,hsv);hsv[0]=(hsv[0]+pose.colorIndex*20f)%360f;hsv[1]=.84f;hsv[2]=.98f;Color.HSVToColor(hsv)
            }
            val body=when(d.model){2->mix(c,rgb(230,176,65),.8);3->mix(c,rgb(194,227,239),.45);5->mix(c,rgb(181,196,213),.52);else->c}
            item(d.model,local(0.0,.5,0.0),x*w,up*size,normal*depth,body)
            // Add separately instanced camera rim, glass, camera island and front
            // panel. Only use fine detail when projected object can resolve it.
            val px=size/span*width
            if(d.model==0&&px>(if(f.version==2)6 else 12)){
                if(f.version==2)item(0,local(0.0,.5,0.0),x*(w*1.014),up*(size*1.002),normal*(size*.086),mix(body,rgb(225,232,240),.22))
                item(0,local(0.0,.5,-.043),x*(w*.94),up*(size*.965),normal*(size*.015),rgb(19,29,45))
                item(0,local(0.0,.5,.045),x*(w*.93),up*(size*.962),normal*(size*.015),mix(body,rgb(255,255,255),if(f.version==2).055 else .12))
                item(0,local(-.105,.825,.065),x*(size*.235),up*(size*.245),normal*(size*.034),mix(body,rgb(215,222,232),.25))
                for((lx,ly) in listOf(-.16 to .89,-.052 to .83,-.16 to .77)){
                    item(6,local(lx,ly,.09),x*(size*.103),up*(size*.103),normal*(size*.029),rgb(179,190,205))
                    item(6,local(lx,ly,.108),x*(size*.078),up*(size*.078),normal*(size*.012),rgb(13,25,44))
                    if(px>45)item(6,local(lx-.009,ly+.009,.115),x*(size*.026),up*(size*.026),normal*(size*.004),rgb(94,128,169))
                }
                item(6,local(-.05,.92,.087),x*(size*.035),up*(size*.035),normal*(size*.018),rgb(250,237,192))
                item(0,local(.248,.64,0.0),x*(size*.015),up*(size*.16),normal*(size*.043),mix(body,rgb(185,198,212),.35))
            }else if(d.model==1&&px>12){
                item(5,local(0.0,.5,.076),x*(size*.41),up*(size*.012),normal*(size*.008),rgb(43,41,45))
                for(k in 0..5){val sx=if(k%2==0)-.115 else .115;val sy=if(k<3).23+k*.08 else .60+(k-3)*.09
                    item(6,local(sx,sy,.077),x*(size*.068),up*(size*.068),normal*(size*.007),rgb(36,35,40))}
            }else if(d.model==2&&px>12){
                for(k in 0..2)item(5,local(0.0,.63+k*.065,.119),x*(size*.32),up*(size*.012),normal*(size*.01),mix(body,rgb(90,60,14),.22))
            }
            // Shadow footprint tracks fallen pose; shader attenuates a radial quad.
            batches[7].add(base+forward*(sin(angle)*size*.40)+Y*.002,x*(w*2.0),Y,forward*(depth*2.0+size*abs(sin(angle))+.10*size),rgb(21,30,48))
            if(f.version==2)glow.add(base+forward*(sin(angle)*size*.45)+Y*.0015,x*(w*3.0),Y,forward*(size*.95+depth),body)
        }
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glDisable(G.GL_CULL_FACE);G.glClearDepthf(1f)
        G.glClearColor(Color.red(bg)/255f,Color.green(bg)/255f,Color.blue(bg)/255f,1f);G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT)
        G.glUseProgram(program);G.glUniformMatrix4fv(vpLoc,1,false,vp,0);G.glUniform3f(eyeLoc,eye.x.toFloat(),eye.y.toFloat(),eye.z.toFloat())
        G.glUniform1f(floorLoc,floor.toFloat());G.glUniform1i(styleLoc,look.style);G.glUniform1i(revisionLoc,f.version)
        // Reflection below the plane is rendered first. The floor is composited
        // over it, then opaque models are depth-tested above the plane.
        G.glUniform1i(passLoc,1)
        for(i in 0..6)drawBatch(i,reflectionBatches[i])
        plane.add(V(0.0,floor,0.0),X*(vertical*22),Y,Z*(vertical*22),bg)
        G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_SRC_ALPHA,G.GL_ONE_MINUS_SRC_ALPHA)
        G.glUniform1i(passLoc,2);drawBatch(7,plane)
        G.glDepthMask(false)
        if(f.version==2){G.glUniform1i(passLoc,4);drawBatch(7,glow)}
        G.glUniform1i(passLoc,3);drawBatch(7,batches[7]);G.glDepthMask(true)
        G.glDisable(G.GL_BLEND);G.glUniform1i(passLoc,0)
        for(i in 0..6)drawBatch(i,batches[i])
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0);G.glDisable(G.GL_DEPTH_TEST)
    }
    override fun close(){
        for(m in meshes.filterNotNull()){G.glDeleteVertexArrays(1,intArrayOf(m.vao),0);G.glDeleteBuffers(1,intArrayOf(m.vbo),0)}
        for(s in streams.filterNotNull())G.glDeleteBuffers(1,intArrayOf(s.id),0)
        if(program!=0)G.glDeleteProgram(program);program=0
        meshes.fill(null);streams.fill(null)
    }
    companion object{
        private val VERTEX="""
            #version 300 es
            precision highp float;
            precision highp int;
            layout(location=0) in vec3 aPos;
            layout(location=1) in vec3 aNormal;
            layout(location=2) in vec4 m0;
            layout(location=3) in vec4 m1;
            layout(location=4) in vec4 m2;
            layout(location=5) in vec4 m3;
            layout(location=6) in vec3 aColor;
            uniform mat4 uVP;
            uniform int uPass,uRevision;
            uniform float uFloor;
            out vec3 vNormal,vWorld,vColor,vLocal;
            void main(){
                mat4 m=mat4(m0,m1,m2,m3);
                vec4 p=m*vec4(aPos,1.0);
                vec3 s=vec3(dot(m0.xyz,m0.xyz),dot(m1.xyz,m1.xyz),dot(m2.xyz,m2.xyz));
                vNormal=normalize(mat3(m)*(aNormal/max(s,vec3(1e-12))));
                if(uPass==1){p.y+=2.0*uFloor;if(uRevision<2)vNormal.y=-vNormal.y;}
                vWorld=p.xyz;vColor=aColor;vLocal=aPos;
                gl_Position=uVP*p;
            }
        """.trimIndent()
        private val FRAGMENT="""
            #version 300 es
            precision highp float;
            precision highp int;
            in vec3 vNormal,vWorld,vColor,vLocal;
            uniform vec3 uEye;
            uniform int uPass,uStyle,uRevision;
            uniform float uFloor;
            out vec4 frag;
            void main(){
                if(uPass==3||uPass==4){float r=length(vLocal.xz*2.0);float a=(uPass==4?.22:(uRevision>=2?.22:.30))*exp(-r*r*4.0)*(1.0-smoothstep(.77,1.0,r));frag=vec4(vColor,a);return;}
                if(uPass==2){vec3 c=vColor*(.92+.10*exp(-length(vLocal.xz)*5.0));frag=vec4(c,uRevision>=2?.92:.79);return;}
                vec3 n=normalize(vNormal),v=normalize(uEye-vWorld);
                vec3 l=normalize(vec3(-.6,.85,.48)),fill=normalize(vec3(.7,.55,-.55));
                float ndl=max(dot(n,l),0.0);
                float ndv=max(dot(n,v),0.0);
                vec3 r=reflect(-v,n);
                float broad=pow(max(dot(r,l),0.0),10.0);
                float strip=exp(-pow((r.x+.30)*5.0,2.0))*smoothstep(.05,.75,r.y);
                float glint=pow(max(dot(n,normalize(v+l)),0.0),65.0);
                float fresnel=.04+.45*pow(1.0-ndv,5.0);
                float gloss=uStyle==1?.25:uStyle==2?1.0:.75;
                vec3 c=vColor*(.44+.50*ndl+.20*max(dot(n,fill),0.0));
                c+=vec3(.82,.91,1.0)*(broad*.14+strip*.22+glint*.36)*gloss+fresnel*.20;
                if(uRevision>=2){
                    float rough=uStyle==1?.64:.29;
                    vec3 h=normalize(v+l);float nh=max(dot(n,h),0.0),vh=max(dot(v,h),0.0);
                    float aa=rough*rough;aa*=aa;
                    float den=nh*nh*(aa-1.0)+1.0;
                    float spec=aa/(3.14159*den*den+.0001);
                    float k=(rough+1.0)*(rough+1.0)/8.0;
                    float geom=ndv/(ndv*(1.0-k)+k+.001)*ndl/(ndl*(1.0-k)+k+.001);
                    vec3 F=vec3(.045)+vec3(.955)*pow(1.0-vh,5.0);
                    c=vColor*(.49+.44*ndl+.14*max(dot(n,fill),0.0))+F*spec*geom*ndl*.32+vec3(.88,.93,1.0)*(strip*.19+broad*.10)*gloss;
                }
                if(uPass==1)c=mix(c,vec3(.55,.62,.72),.25+min(.45,abs(vWorld.y-uFloor)*.13));
                frag=vec4(clamp(c,0.0,1.0),1.0);
            }
        """.trimIndent()
    }
}
