package com.techwadh.store

import android.graphics.*
import android.opengl.GLES30 as G
import android.opengl.GLUtils
import android.opengl.Matrix
import com.techwadh.engine.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** Fixed cinematic native mesh cutting stage. Meshes are uploaded once on
 * demand, with bounded cache (5 shapes x 6 slabs + box). */
class SlicePainter:AutoCloseable {
    private data class Mesh(val vao:Int,val vbo:Int,val count:Int)
    private val meshes=HashMap<Int,Mesh>()
    private val vp=FloatArray(16);private val view=FloatArray(16);private val projection=FloatArray(16)
    private var program=0;private var textProgram=0;private var textVao=0;private var texture=0
    private var bitmap:Bitmap?=null;private var key=""
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL);textAlign=Paint.Align.CENTER}
    private val uniforms=HashMap<String,Int>()
    private fun shader(kind:Int,src:String):Int{
        val s=G.glCreateShader(kind);G.glShaderSource(s,src);G.glCompileShader(s)
        val a=IntArray(1);G.glGetShaderiv(s,G.GL_COMPILE_STATUS,a,0);if(a[0]==0){val msg=G.glGetShaderInfoLog(s);G.glDeleteShader(s);error(msg)};return s
    }
    private fun link(v:String,f:String):Int{
        val vs=shader(G.GL_VERTEX_SHADER,v);val fs=try{shader(G.GL_FRAGMENT_SHADER,f)}catch(e:Exception){G.glDeleteShader(vs);throw e}
        val p=G.glCreateProgram();G.glAttachShader(p,vs);G.glAttachShader(p,fs);G.glLinkProgram(p);G.glDeleteShader(vs);G.glDeleteShader(fs)
        val a=IntArray(1);G.glGetProgramiv(p,G.GL_LINK_STATUS,a,0);if(a[0]==0){val msg=G.glGetProgramInfoLog(p);G.glDeleteProgram(p);error(msg)};return p
    }
    private fun upload(data:FloatArray):Mesh{
        val ids=IntArray(1);G.glGenVertexArrays(1,ids,0);val vao=ids[0];G.glGenBuffers(1,ids,0);val vbo=ids[0]
        G.glBindVertexArray(vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,vbo)
        val b=ByteBuffer.allocateDirect(data.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer();b.put(data);b.flip()
        G.glBufferData(G.GL_ARRAY_BUFFER,data.size*4,b,G.GL_STATIC_DRAW)
        for(i in 0..2){G.glEnableVertexAttribArray(i);G.glVertexAttribPointer(i,if(i==2)1 else 3,G.GL_FLOAT,false,28,if(i==2)24 else i*12)}
        G.glBindVertexArray(0);return Mesh(vao,vbo,data.size/7)
    }
    private fun cube():FloatArray{
        val out=ArrayList<Float>()
        for(axis in 0..2)for(sign in listOf(-1f,1f)){
            fun p(x:Float,y:Float)=FloatArray(3).also{it[axis]=sign;it[(axis+1)%3]=x;it[(axis+2)%3]=y}
            for(v in listOf(p(-1f,-1f),p(1f,-1f),p(1f,1f),p(-1f,-1f),p(1f,1f),p(-1f,1f))){
                for(q in v)out.add(q);for(i in 0..2)out.add(if(i==axis)sign else 0f);out.add(0f)
            }
        }
        return out.toFloatArray()
    }
    fun initialize(){
        program=link(VERTEX,FRAGMENT);textProgram=link(TEXT_VERTEX,TEXT_FRAGMENT)
        for(s in listOf("uVP","uPos","uScale","uPeel","uFlesh","uAccent","uMaterial","uEye"))uniforms[s]=G.glGetUniformLocation(program,s)
        meshes[-1]=upload(cube())
        // Warm all slabs at scene initialization, not during a cut.
        for(shape in 0..4)for(j in 0..5)meshes[shape*6+j]=upload(SliceGeometry.mesh(shape,j,28))
        val a=IntArray(1);G.glGenVertexArrays(1,a,0);textVao=a[0];G.glGenTextures(1,a,0);texture=a[0]
        G.glBindTexture(G.GL_TEXTURE_2D,texture);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
    }
    private fun vec(n:String,x:Float,y:Float,z:Float)=G.glUniform3f(uniforms.getValue(n),x,y,z)
    private fun rgb(n:String,c:Int)=vec(n,((c shr 16) and 255)/255f,((c shr 8) and 255)/255f,(c and 255)/255f)
    private fun drawMesh(id:Int,x:Float,y:Float,z:Float,sx:Float,sy:Float,sz:Float,mat:Int,peel:Int,flesh:Int=peel,accent:Int=peel){
        vec("uPos",x,y,z);vec("uScale",sx,sy,sz);rgb("uPeel",peel);rgb("uFlesh",flesh);rgb("uAccent",accent);G.glUniform1i(uniforms.getValue("uMaterial"),mat)
        val m=meshes.getValue(id);G.glBindVertexArray(m.vao);G.glDrawArrays(G.GL_TRIANGLES,0,m.count)
    }
    private fun materialMesh(id:Int,slab:Int):Int{
        val key=100+id*6+slab
        if(!meshes.containsKey(key)){
            if(meshes.size>=91){val old=meshes.keys.firstOrNull{it>=100};if(old!=null){val m=meshes.remove(old)!!;G.glDeleteVertexArrays(1,intArrayOf(m.vao),0);G.glDeleteBuffers(1,intArrayOf(m.vbo),0)}}
            meshes[key]=upload(SliceProfiles.mesh(SliceCatalog.item(id),slab))
        };return key
    }
    private fun box(x:Float,y:Float,z:Float,sx:Float,sy:Float,sz:Float,c:Int,mat:Int=-1)=drawMesh(-1,x,y,z,sx,sy,sz,mat,c)
    fun draw(f:SliceFrame,w:Int,h:Int,look:StudioLook){
        val theme=look.backdrop.coerceIn(0,3)
        val palette=when(theme){0->intArrayOf(0x202936,0x535d69,0xb78b55,0xedd6af);1->intArrayOf(0x18252d,0x405e66,0x9b7352,0x91e4ce);2->intArrayOf(0x3b263d,0x755c80,0xe2afbb,0xf7ddaf);else->intArrayOf(0x172038,0x354770,0x63568a,0x8ae4f0)}
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glDisable(G.GL_BLEND);G.glDisable(G.GL_CULL_FACE)
        val bg=look.background;G.glClearColor(Color.red(bg)/255f,Color.green(bg)/255f,Color.blue(bg)/255f,1f);G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT)
        val aspect=w.toFloat()/h.coerceAtLeast(1)
        Matrix.setLookAtM(view,0,5.5f,7.7f,-10.8f,0f,.5f,1.8f,0f,1f,0f)
        Matrix.perspectiveM(projection,0,if(aspect<1f)46f else 37f,aspect,.1f,60f);Matrix.multiplyMM(vp,0,projection,0,view,0)
        G.glUseProgram(program);G.glUniformMatrix4fv(uniforms.getValue("uVP"),1,false,vp,0);vec("uEye",5.5f,7.7f,-10.8f)
        box(0f,-.66f,2f,1.75f,.35f,10.5f,palette[0])
        box(0f,-.18f,2f,1.42f,.18f,10.5f,palette[1])
        for(side in listOf(-1f,1f)){box(side*1.55f,-.03f,2f,.08f,.17f,10.5f,palette[3]);box(side*1.66f,-.52f,2f,.06f,.06f,10.5f,palette[3])}
        val belt=(f.travel% .55).toFloat()
        for(i in 0..35)box(0f,.005f,-7.8f+i*.55f-belt,1.40f,.008f,.018f,palette[0])
        // Station, physical blade volume and steel edge at z=0.
        box(0f,.025f,0f,1.35f,.045f,.85f,palette[2])
        box(-1.88f,1.90f,0f,.14f,2.10f,.24f,palette[0]);box(1.88f,1.90f,0f,.14f,2.10f,.24f,palette[0]);box(0f,4.0f,0f,2.0f,.13f,.24f,palette[1],-2)
        val next=if(SliceCatalog.material(f.index,f.collection,f.expanded)==SliceCatalog.blocker)f.index*SliceCatalog.spacing+1.8 else SliceCatalog.cutDistance(f.index,f.cut)
        val previousWasCut=f.cut>1||f.index>0&&SliceCatalog.material(f.index-1,f.collection,f.expanded)!=SliceCatalog.blocker
        val prev=if(f.cut>1)SliceCatalog.cutDistance(f.index,f.cut-1)else if(f.index>0)SliceCatalog.cutDistance(f.index-1,5)else -2.0
        val blocking=SliceCatalog.material(f.index,f.collection,f.expanded)==SliceCatalog.blocker
        fun ease(v:Double):Double{val u=v.coerceIn(0.0,1.0);return u*u*(3-2*u)}
        val drop=if(blocking)0.0 else ease(1-(next-f.travel)/.15)
        val after=if(previousWasCut)ease(1-(f.travel-prev)/.15)else 0.0
        val edge=(2.34-2.29*max(drop,after)).toFloat()
        val tool=if(f.expanded)SliceCatalog.tool(SliceCatalog.material(if(previousWasCut&&f.travel-prev<.15&&f.cut==1)max(0L,f.index-1)else f.index,f.collection,true))else -1
        if(tool<0){box(0f,edge+.55f,0f,1.28f,.55f,.055f,0xc9d5dd,-2)
        box(0f,edge+.035f,0f,1.29f,.035f,.061f,0xf4fafc,-2)
        box(0f,edge+1.16f,0f,1.35f,.08f,.095f,0x4c5762,-2)
        box(0f,(edge+1.24f+4.0f)*.5f,0f,.10f,max(.04f,(4.0f-edge-1.24f)*.5f),.10f,palette[3],-2)
        }else drawTool(tool,edge,f.seconds)
        val centerIndex=floor((f.travel-1.8)/SliceCatalog.spacing).toLong()
        for(i in max(0L,centerIndex-2)..centerIndex+4){
            val matId=SliceCatalog.material(i,f.collection,f.expanded);val mat=SliceCatalog.item(matId)
            val center=(i*SliceCatalog.spacing+1.8-f.travel).toFloat()
            if(center< -8f||center>11f)continue
            for(j in 0..5){
                val cutAt=SliceCatalog.cutDistance(i,j+1)
                val age=if(matId==SliceCatalog.blocker||j==5)0.0 else (f.travel-cutAt).coerceAtLeast(0.0)
                val separation=ease(age/.7)
                val shift=(separation*(.12+.065*(5-j))).toFloat()
                val closest=0.0.coerceIn(SliceCatalog.boundary(j),SliceCatalog.boundary(j+1))
                val rest=max(SliceGeometry.radius(mat.shape,closest),max(SliceGeometry.radius(mat.shape,SliceCatalog.boundary(j)),SliceGeometry.radius(mat.shape,SliceCatalog.boundary(j+1))))+.06
                val settled=(1.05+(rest-1.05)*separation).toFloat()
                drawMesh(if(f.expanded)materialMesh(matId,j)else mat.shape*6+j,0f,if(f.expanded)1.05f else settled,center-shift,1f,1f,1f,matId,mat.peel,mat.flesh,mat.accent)
            }
        }
        // Bounded material particles emitted around the latest contact.
        if(f.events>0&&f.cue!=4){
            val eventAt=if(f.cut>1)SliceCatalog.cutDistance(f.index,f.cut-1)else SliceCatalog.cutDistance(max(0L,f.index-1),5)
            val age=(f.travel-eventAt)/f.speed
            if(age in 0.0.. .28){
                val col=SliceCatalog.item(SliceCatalog.material(if(f.cut>1)f.index else max(0L,f.index-1),f.collection,f.expanded)).flesh
                for(i in 0..11){val a=i*2.39996;val t=age.toFloat();val x=cos(a).toFloat()*t*(1.2f+i*.09f);val y=.85f+1.9f*t-4.9f*t*t
                    val z=sin(a).toFloat()*t*1.8f-t*f.speed.toFloat();val size=.036f*(1f-t/.35f);box(x,y,z,size,size,size,col)}
            }
        }
        G.glBindVertexArray(0);G.glDisable(G.GL_DEPTH_TEST)
        hud(f,w,h)
    }
    private fun drawTool(tool:Int,edge:Float,time:Double){
        val steel=0xd8e3ea;val grip=0x52372b
        when(tool){
            0,1,2->{val h=if(tool==1).48f else .25f;for(j in 0..11){val x=-1.22f+j*.21f;val taper=if(tool==1)1f else (.3f+.7f*(j/11f));box(x,edge+h*taper,0f,.108f,h*taper,.035f,steel,-2)};box(1.46f,edge+.42f,0f,.32f,.13f,.12f,grip);if(tool==2)for(j in 0..18)box(-1.2f+j*.13f,edge+.025f,0f,.028f,.035f,.045f,steel,-2)}
            3->{box(0f,edge+.025f,0f,1.35f,.018f,.018f,steel,-2);for(side in listOf(-1f,1f))box(side*1.36f,edge+.52f,0f,.055f,.52f,.055f,steel,-2);box(0f,edge+1.04f,0f,1.4f,.055f,.055f,grip)}
            4,5->{val rad=1.15f;for(j in 0 until 32){val angle=j*2*PI/32+time*8;val x=cos(angle).toFloat()*rad;val y=sin(angle).toFloat()*rad;box(x,edge+rad+y,0f,.115f,.115f,.04f,steel,-2);box(x*.50f,edge+rad+y*.50f,0f,.19f,.19f,.035f,steel,-2)};box(0f,edge+rad,0f,.30f,.30f,.10f,grip);box(0f,edge+rad+.75f,.15f,.13f,.75f,.13f,steel,-2)}
            else->{box(0f,edge+.035f,0f,1.34f,.035f,.045f,0x74fbe2);for(side in listOf(-1f,1f))box(side*1.42f,edge+.26f,0f,.13f,.26f,.14f,0x53677e)}
        }
    }
    private fun hud(f:SliceFrame,w:Int,h:Int){
        val bw=min(480,w.coerceAtLeast(1));val bh=(bw.toDouble()*h/w.coerceAtLeast(1)).roundToInt().coerceIn(1,1200)
        val fresh=bitmap?.width!=bw||bitmap?.height!=bh
        if(fresh){bitmap?.recycle();bitmap=Bitmap.createBitmap(bw,bh,Bitmap.Config.ARGB_8888);key=""}
        val mat=SliceCatalog.item(SliceCatalog.material(f.index,f.collection,f.expanded))
        val token="${f.score}:${f.cuts}:${f.dodges}:${f.collection}:${mat.name}:${(f.speed*10).toInt()}"
        val b=checkNotNull(bitmap);G.glActiveTexture(G.GL_TEXTURE0);G.glBindTexture(G.GL_TEXTURE_2D,texture)
        if(token!=key){
            key=token;b.eraseColor(Color.TRANSPARENT);val c=Canvas(b);val s=bw/480f;c.scale(s,s);val H=bh/s
            fun text(t:String,x:Float,y:Float,size:Float,color:Int=Color.WHITE){paint.color=color;paint.textSize=size;c.drawText(t,x,y,paint)}
            paint.color=0xd9212938.toInt();c.drawRoundRect(24f,18f,456f,125f,18f,18f,paint)
            text("SLICEFORGE  /  INFINITY",240f,42f,13f,0xff8de8d4.toInt())
            text(f.score.toString(),240f,78f,31f)
            text("LEVEL "+f.level+"     ×"+f.combo+"     "+f.cuts+" CUTS",240f,103f,14f,0xffffd699.toInt())
            paint.color=0xd9212938.toInt();c.drawRoundRect(56f,H-92f,424f,H-28f,15f,15f,paint)
            text(if(mat.audio==4)"AUTO DODGE" else mat.name,240f,H-64f,19f)
            text((if(f.expanded)SliceCatalog.tools[SliceCatalog.tool(SliceCatalog.material(f.index,f.collection,true))] else "AUTO")+"  ·  "+f.dodges+" dodges  ·  "+(f.speed*10).toInt()/10f+" m/s",240f,H-43f,12f,0xff8de8d4.toInt())
            if(fresh)GLUtils.texImage2D(G.GL_TEXTURE_2D,0,b,0)else GLUtils.texSubImage2D(G.GL_TEXTURE_2D,0,0,0,b)
        }
        G.glUseProgram(textProgram);G.glUniform1i(G.glGetUniformLocation(textProgram,"uImage"),0);G.glBindVertexArray(textVao)
        G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_ONE,G.GL_ONE_MINUS_SRC_ALPHA);G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4);G.glDisable(G.GL_BLEND);G.glBindVertexArray(0)
    }
    override fun close(){
        for(m in meshes.values){G.glDeleteVertexArrays(1,intArrayOf(m.vao),0);G.glDeleteBuffers(1,intArrayOf(m.vbo),0)};meshes.clear()
        if(textVao!=0)G.glDeleteVertexArrays(1,intArrayOf(textVao),0);if(texture!=0)G.glDeleteTextures(1,intArrayOf(texture),0)
        if(program!=0)G.glDeleteProgram(program);if(textProgram!=0)G.glDeleteProgram(textProgram);bitmap?.recycle();bitmap=null
    }
    companion object{
        private val VERTEX="""
            #version 300 es
            precision highp float;
            layout(location=0) in vec3 aPosition;
            layout(location=1) in vec3 aNormal;
            layout(location=2) in float aFace;
            uniform mat4 uVP;
            uniform vec3 uPos,uScale;
            out vec3 vLocal,vWorld,vNormal;
            out float vFace;
            void main(){vLocal=aPosition;vWorld=aPosition*uScale+uPos;vNormal=normalize(aNormal/max(uScale,vec3(.001)));vFace=aFace;gl_Position=uVP*vec4(vWorld,1.);}
        """.trimIndent()
        private val FRAGMENT="""
            #version 300 es
            precision highp float;
            uniform vec3 uPeel,uFlesh,uAccent,uEye;
            uniform int uMaterial;
            in vec3 vLocal,vWorld,vNormal;
            in float vFace;
            out vec4 fragColor;
            float hash(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}
            void main(){
                vec3 n=normalize(vNormal);vec3 l=normalize(vec3(-.5,.9,-.6));vec3 eye=normalize(uEye-vWorld);
                float r=length(vLocal.xy);float a=r>.00001?atan(vLocal.y,vLocal.x):0.;vec3 c=uPeel;
                float grain=hash(floor(vLocal.xy*90.));
                if(vFace>.5&&uMaterial>=0&&uMaterial!=18){
                    c=uFlesh;
                    if(uMaterial==0){float rr=sqrt(max(.006,1.-(vLocal.z/1.05)*(vLocal.z/1.05)));float q=r/rr;c=mix(c,uAccent,smoothstep(.79,.87,q));c=mix(c,uPeel,smoothstep(.90,.97,q));float seed=pow(abs(sin(a*9.+r*17.)),18.)*smoothstep(.18,.28,q)*(1.-smoothstep(.58,.72,q));c=mix(c,vec3(.12,.07,.08),seed*.9);}
                    else if(uMaterial==1){c=mix(c,uAccent,1.-smoothstep(.05,.21,r));c=mix(c,vec3(.09,.12,.06),pow(abs(sin(a*22.)),24.)*smoothstep(.19,.25,r)*(1.-smoothstep(.39,.52,r)));}
                    else if(uMaterial==2){c=mix(c,uAccent,pow(abs(sin(a*6.)),25.)*.8+(.8*(1.-smoothstep(.025,.1,r))));}
                    else if(uMaterial==3||uMaterial==5){float dotSeed=step(.94,grain);c=mix(c,uAccent,dotSeed*.88);}
                    else if(uMaterial==4){c=mix(c,uAccent,pow(abs(sin(r*35.)),12.)*.9);}
                    else if(uMaterial>=19){c=mix(c,uAccent,.22*pow(abs(sin(r*27.+vLocal.z*5.)),10.));c*=.85+.15*grain;}else if(uMaterial==6||uMaterial==10||uMaterial>=12){vec3 band=.5+.5*cos(vec3(0.,2.1,4.2)+vLocal.y*9.+r*5.);c=mix(c,band,.48);c=mix(c,uAccent,pow(abs(sin(r*22.)),10.)*.55);}
                    else if(uMaterial==9){c=mix(c,uAccent,smoothstep(.2,.4,sin(vLocal.y*38.))*.65);}
                    else if(uMaterial==11){c=mix(c,uAccent,smoothstep(.1,.35,sin(a*5.+r*3.))*.8);}
                    c*=.94+.09*grain;
                }else if(uMaterial==0)c*=.60+.40*smoothstep(-.3,.35,sin(a*8.+vLocal.z*2.));
                else if(uMaterial>=0)c*=.92+.08*grain;
                float diffuse=.42+.58*max(dot(n,l),0.);
                float spec=pow(max(dot(n,normalize(l+eye)),0.),uMaterial==-2?52.:22.);
                vec3 lit=c*diffuse+vec3(spec*(uMaterial==-2?.78:.18));
                fragColor=vec4(clamp(lit,0.,1.),1.);
            }
        """.trimIndent()
        private val TEXT_VERTEX="""
            #version 300 es
            out vec2 vUv;
            void main(){vec2 p=vec2(float(gl_VertexID&1),float((gl_VertexID>>1)&1));vUv=vec2(p.x,1.-p.y);gl_Position=vec4(p*2.-1.,0.,1.);}
        """.trimIndent()
        private val TEXT_FRAGMENT="""
            #version 300 es
            precision mediump float;
            uniform sampler2D uImage;in vec2 vUv;out vec4 fragColor;
            void main(){fragColor=texture(uImage,vUv);}
        """.trimIndent()
    }
}
