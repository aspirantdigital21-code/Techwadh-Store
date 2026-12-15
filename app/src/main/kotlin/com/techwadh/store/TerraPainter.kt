package com.techwadh.store

import android.graphics.*
import android.opengl.GLES30 as G
import android.opengl.GLUtils
import android.opengl.Matrix
import com.techwadh.engine.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.*
import kotlin.random.Random

/** Instanced native 3D studio. Collision boxes and their kinematic transforms
 * come from TerraTrack, the same source used by Jolt. Scenery is non-colliding. */
class TerraPainter(private val preview:Boolean=false):AutoCloseable{
    private data class Mesh(val vao:Int,val vbo:Int,val stream:Int,val count:Int)
    private class Batch{
        val data=FloatArray(14*1800);var n=0
        fun clear(){n=0}
        fun add(p:TerraPose,x:Float,y:Float,z:Float,c:Int,kind:Int){
            if(n+14>data.size)return
            data[n++]=p.x;data[n++]=p.y;data[n++]=p.z;data[n++]=x;data[n++]=y;data[n++]=z;data[n++]=p.qx;data[n++]=p.qy;data[n++]=p.qz;data[n++]=p.qw;data[n++]=Color.red(c)/255f;data[n++]=Color.green(c)/255f;data[n++]=Color.blue(c)/255f;data[n++]=kind.toFloat()
        }
    }
    private data class World(val sky:Int,val land:Int,val water:Int,val rock:Int,val leaves:Int,val accent:Int,val kind:Int)
    private val worlds=listOf(
        World(0xffa8d1ec.toInt(),0xff567d38.toInt(),0xff55a7c5.toInt(),0xff8f9382.toInt(),0xff3e7537.toInt(),0xffff536f.toInt(),0),
        World(0xffb9c6df.toInt(),0xff56735b.toInt(),0xff2caeb0.toInt(),0xff7f7786.toInt(),0xffdb8ab9.toInt(),0xfff6bedc.toInt(),1),
        World(0xff8bd9ed.toInt(),0xff7aa451.toInt(),0xff2dbcc8.toInt(),0xffcbb28b.toInt(),0xff358b51.toInt(),0xffffce75.toInt(),2),
        World(0xff9fc4e5.toInt(),0xffdce6ea.toInt(),0xff75b5ca.toInt(),0xff8c9eac.toInt(),0xff386b63.toInt(),0xffe9f1ff.toInt(),3),
        World(0xffe6b589.toInt(),0xffc69a60.toInt(),0xff5198a8.toInt(),0xffa65e3d.toInt(),0xff6f8a4f.toInt(),0xffffc57b.toInt(),4),
        World(0xff161b38.toInt(),0xff292d48.toInt(),0xff302758.toInt(),0xff384660.toInt(),0xff426da9.toInt(),0xffe354ed.toInt(),5),
        World(0xffb9d5e9.toInt(),0xff779e6b.toInt(),0xff50b5ca.toInt(),0xff8c8d9b.toInt(),0xff609b76.toInt(),0xffe4a6d0.toInt(),6),
        World(0xff090f25.toInt(),0xff31364c.toInt(),0xff263b62.toInt(),0xff56596b.toInt(),0xff697caf.toInt(),0xff77caff.toInt(),7))
    private val batches=Array(6){Batch()};private val meshes=arrayOfNulls<Mesh>(6)
    private val cachedScenery=Array(6){Batch()};private var sceneryKey=""
    private var lastDraw=0L;private var frameMean=16.0;private var slowFrames=0;private var fastFrames=0;private var adaptiveLimit=2
    private var lastHudBucket=Long.MIN_VALUE;private var hudStatus=""
    private val scratch=ByteBuffer.allocateDirect(14*1800*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val view=FloatArray(16);private val projection=FloatArray(16);private val vp=FloatArray(16)
    private var program=0;private var textProgram=0;private var textVao=0;private var texture=0
    private var bitmap:Bitmap?=null;private var token=""
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL);textAlign=Paint.Align.CENTER}
    private var track:TerraTrack?=null;private var trackKey=""
    private var ribbonVao=0;private var ribbonVbo=0;private var ribbonCount=0
    private fun shader(type:Int,src:String):Int{
        val s=G.glCreateShader(type);G.glShaderSource(s,src);G.glCompileShader(s)
        val a=IntArray(1);G.glGetShaderiv(s,G.GL_COMPILE_STATUS,a,0);if(a[0]==0){val msg=G.glGetShaderInfoLog(s);G.glDeleteShader(s);error(msg)};return s
    }
    private fun link(v:String,f:String):Int{
        val vs=shader(G.GL_VERTEX_SHADER,v);val fs=try{shader(G.GL_FRAGMENT_SHADER,f)}catch(e:Exception){G.glDeleteShader(vs);throw e}
        val p=G.glCreateProgram();G.glAttachShader(p,vs);G.glAttachShader(p,fs);G.glLinkProgram(p);G.glDeleteShader(vs);G.glDeleteShader(fs)
        val a=IntArray(1);G.glGetProgramiv(p,G.GL_LINK_STATUS,a,0);if(a[0]==0){val msg=G.glGetProgramInfoLog(p);G.glDeleteProgram(p);error(msg)};return p
    }
    private fun mesh(kind:Int):Mesh{
        val data=ArrayList<Float>()
        fun vertex(x:Float,y:Float,z:Float,nx:Float,ny:Float,nz:Float){for(v in floatArrayOf(x,y,z,nx,ny,nz))data.add(v)}
        fun tri(a:FloatArray,b:FloatArray,c:FloatArray,n:FloatArray?=null){for(p in listOf(a,b,c)){val q=n?:p;vertex(p[0],p[1],p[2],q[0],q[1],q[2])}}
        if(kind==0){
            for(axis in 0..2)for(sign in listOf(-1f,1f)){
                val n=FloatArray(3);n[axis]=sign
                fun p(a:Float,b:Float)=FloatArray(3).also{it[axis]=sign;it[(axis+1)%3]=a;it[(axis+2)%3]=b}
                val a=p(-1f,-1f);val b=p(1f,-1f);val c=p(1f,1f);val d=p(-1f,1f)
                tri(a,b,c,n);tri(a,c,d,n)
            }
        }else if(kind==1||kind==3){
            fun p(a:Double,b:Double)=floatArrayOf((sin(a)*cos(b)).toFloat(),cos(a).toFloat(),(sin(a)*sin(b)).toFloat())
            val lat=if(kind==3)24 else 10;val lon=if(kind==3)40 else 16
            for(i in 0 until lat)for(j in 0 until lon){
                val a=p(PI*i/lat,2*PI*j/lon);val b=p(PI*(i+1)/lat,2*PI*j/lon);val c=p(PI*(i+1)/lat,2*PI*(j+1)/lon);val d=p(PI*i/lat,2*PI*(j+1)/lon)
                tri(a,b,c);tri(a,c,d)
            }
        }else if(kind>=4){
            val side=if(kind==4)1f else -1f
            val root=floatArrayOf(0f,0f,0f);val edges=listOf(floatArrayOf(.52f*side,.10f,-.8f),floatArrayOf(1f*side,.03f,-.30f),floatArrayOf(.83f*side,-.05f,.18f),floatArrayOf(.62f*side,-.04f,.12f),floatArrayOf(.50f*side,-.08f,.58f),floatArrayOf(.30f*side,-.03f,.42f),floatArrayOf(.14f*side,0f,.85f))
            for(i in 0 until edges.lastIndex){tri(root,edges[i],edges[i+1],floatArrayOf(0f,1f,0f));tri(root,edges[i+1],edges[i],floatArrayOf(0f,-1f,0f))}
        }else{
            for(j in 0 until 16){val a=2*PI*j/16;val b=2*PI*(j+1)/16
                val p=floatArrayOf(cos(a).toFloat(),-1f,sin(a).toFloat());val q=floatArrayOf(cos(b).toFloat(),-1f,sin(b).toFloat());val top=floatArrayOf(0f,1f,0f)
                val n=floatArrayOf(cos((a+b)/2).toFloat(),.5f,sin((a+b)/2).toFloat())
                tri(p,q,top,n);tri(q,p,floatArrayOf(0f,-1f,0f),floatArrayOf(0f,-1f,0f))
            }
        }
        val n=IntArray(1);G.glGenVertexArrays(1,n,0);val vao=n[0];G.glGenBuffers(1,n,0);val vbo=n[0]
        G.glBindVertexArray(vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,vbo)
        val b=ByteBuffer.allocateDirect(data.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer();for(v in data)b.put(v);b.flip()
        G.glBufferData(G.GL_ARRAY_BUFFER,data.size*4,b,G.GL_STATIC_DRAW)
        for(i in 0..1){G.glEnableVertexAttribArray(i);G.glVertexAttribPointer(i,3,G.GL_FLOAT,false,24,i*12)}
        G.glGenBuffers(1,n,0);val stream=n[0];G.glBindBuffer(G.GL_ARRAY_BUFFER,stream)
        G.glBufferData(G.GL_ARRAY_BUFFER,14*1800*4,null,G.GL_DYNAMIC_DRAW)
        val sizes=intArrayOf(3,3,4,3,1);val offsets=intArrayOf(0,12,24,40,52)
        for(i in sizes.indices){G.glEnableVertexAttribArray(i+2);G.glVertexAttribPointer(i+2,sizes[i],G.GL_FLOAT,false,56,offsets[i]);G.glVertexAttribDivisor(i+2,1)}
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)
        return Mesh(vao,vbo,stream,data.size/6)
    }
    private fun rebuildRibbon(t:TerraTrack){
        if(ribbonVao!=0){G.glDeleteVertexArrays(1,intArrayOf(ribbonVao),0);G.glDeleteBuffers(1,intArrayOf(ribbonVbo),0);ribbonVao=0;ribbonVbo=0;ribbonCount=0}
        val tris=t.triangles();if(tris.isEmpty())return
        val data=ByteBuffer.allocateDirect(tris.size*2*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for(i in tris.indices step 9){val a=TerraV(tris[i],tris[i+1],tris[i+2]);val b=TerraV(tris[i+3],tris[i+4],tris[i+5]);val c=TerraV(tris[i+6],tris[i+7],tris[i+8]);val n=(b-a).cross(c-a).unit();for(j in 0..2){data.put(tris[i+j*3]);data.put(tris[i+j*3+1]);data.put(tris[i+j*3+2]);data.put(n.x);data.put(n.y);data.put(n.z)}};data.flip()
        val ids=IntArray(1);G.glGenVertexArrays(1,ids,0);ribbonVao=ids[0];G.glGenBuffers(1,ids,0);ribbonVbo=ids[0];G.glBindVertexArray(ribbonVao);G.glBindBuffer(G.GL_ARRAY_BUFFER,ribbonVbo);G.glBufferData(G.GL_ARRAY_BUFFER,data.remaining()*4,data,G.GL_STATIC_DRAW)
        for(i in 0..1){G.glEnableVertexAttribArray(i);G.glVertexAttribPointer(i,3,G.GL_FLOAT,false,24,i*12)}
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0);ribbonCount=tris.size/3
    }
    fun initialize(){
        program=link(VERTEX,FRAGMENT);textProgram=link(TEXT_VERTEX,TEXT_FRAGMENT)
        for(i in meshes.indices)meshes[i]=mesh(i)
        val a=IntArray(1);G.glGenVertexArrays(1,a,0);textVao=a[0];G.glGenTextures(1,a,0);texture=a[0]
        G.glBindTexture(G.GL_TEXTURE_2D,texture)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
    }
    private fun color(a:Int,b:Int,t:Float)=Color.rgb((Color.red(a)+(Color.red(b)-Color.red(a))*t).toInt(),(Color.green(a)+(Color.green(b)-Color.green(a))*t).toInt(),(Color.blue(a)+(Color.blue(b)-Color.blue(a))*t).toInt())
    private fun box(x:Float,y:Float,z:Float,hx:Float,hy:Float,hz:Float,c:Int,k:Int=0)=batches[0].add(TerraPose(x,y,z),hx,hy,hz,c,k)
    private fun sphere(x:Float,y:Float,z:Float,hx:Float,hy:Float,hz:Float,c:Int,k:Int=0)=batches[1].add(TerraPose(x,y,z),hx,hy,hz,c,k)
    private fun cone(x:Float,y:Float,z:Float,hx:Float,hy:Float,hz:Float,c:Int)=batches[2].add(TerraPose(x,y,z),hx,hy,hz,c,0)
    private fun scenery(world:World,z:Float,quality:Int,origin:Long,compact:Boolean=false){
        val chunk=Math.floorDiv(origin+floor(z).toLong(),20L)
        for(i in (if(compact)chunk-1 else chunk-2)..(if(compact)chunk+3 else chunk+5)){
            val center=(i*20L+10L-origin).toFloat();val rng=Random((i*317L+world.kind*149L).toInt())
            if(world.kind in listOf(2,6,7)){
                box(0f,-10.5f,center,55f,.25f,10f,world.water,3)
                for(side in listOf(-1,1)){val x=side*(14f+rng.nextFloat()*17);sphere(x,-8.5f,center,8f,3.5f,9f,world.rock);sphere(x,-6.4f,center,7.3f,1.4f,8f,world.land)}
            }else{
                box(0f,-8f,center,64f,.30f,10f,world.land,3)
                for(side in listOf(-1,1)){val x=side*(25f+rng.nextFloat()*15);cone(x,-1.5f,center,9f,7.5f,11f,world.rock)}
            }
            val count=if(quality==0)3 else if(quality==1)6 else 10
            for(j in 0 until count){
                val x=(if(j%2==0)-1 else 1)*(6f+rng.nextFloat()*25);val pz=center-9+rng.nextFloat()*18;val h=1.9f+rng.nextFloat()*2.8f
                if(world.kind==5){box(x,-7+h*.9f,pz,.9f,h*1.7f,.9f,world.rock);box(x,-6+h*2.4f,pz,.93f,.055f,.93f,world.accent,2)}
                else if(world.kind==7){sphere(x,-6.8f,pz,1.3f,h*.6f,1.6f,world.rock)}
                else if(world.kind==4){box(x,-7+h*.55f,pz,.23f,h*.55f,.23f,world.leaves);box(x+.45f,-7+h*.65f,pz,.45f,.15f,.15f,world.leaves)}
                else{
                    box(x,-7+h*.45f,pz,.17f,h*.45f,.17f,0xff795742.toInt())
                    if(world.kind==3){for(k in 0..2)cone(x,-6+h*.5f+k*.65f,pz,h*(.55f-k*.12f),h*.57f,h*(.55f-k*.12f),world.leaves)}
                    else {sphere(x,-6+h*.85f,pz,h*.62f,h*.58f,h*.62f,world.leaves);if(world.kind==1)sphere(x+.45f,-5.7f+h*.85f,pz+.3f,h*.42f,h*.4f,h*.42f,world.accent)}
                }
            }
            if(world.kind==0||world.kind==1){
                val petals=intArrayOf(0xffff6071.toInt(),0xffffc94f.toInt(),0xffe8a9ee.toInt(),0xfff5e8e3.toInt())
                for(side in listOf(-1,1))for(row in 0..3){
                    val x=side*(5f+row*2.4f);box(x,-7.57f,center,.8f,.11f,9.5f,petals[(row+i.mod(4L).toInt())%4])
                    if(quality>0)for(j in 0 until if(quality==2)12 else 5){val pz=center-9+j*18f/(if(quality==2)12 else 5);sphere(x,-7.28f,pz,.25f,.25f,.25f,petals[(row+i.mod(4L).toInt())%4])}
                }
            }
        }
    }
    private fun realmWorld(index:Int):World=when(index){
        0->worlds[1];1->World(0xffb9a5ba.toInt(),0xff54433c.toInt(),0xffa85a38.toInt(),0xff68515a.toInt(),0xff805846.toInt(),0xffffb566.toInt(),4)
        2->World(0xff4b253b.toInt(),0xff43262e.toInt(),0xfff37124.toInt(),0xff542f39.toInt(),0xff81464b.toInt(),0xffffa13b.toInt(),2)
        3->worlds[3];4->World(0xffd8b698.toInt(),0xff998768.toInt(),0xff6da9ad.toInt(),0xff796f63.toInt(),0xff7b8a53.toInt(),0xffffd58b.toInt(),4)
        5->worlds[5];else->worlds[7]
    }
    /** Joint-to-joint ellipsoid: local Y follows the animated bone axis. */
    private fun bone(a:TerraV,b:TerraV,width:Float,c:Int,kind:Int=9){
        val delta=b-a;val len=delta.length();if(len<.001f)return
        val n=delta*(1f/len);val axis=TerraV(n.z,0f,-n.x)
        val w=sqrt(((1f+n.y)*.5f).coerceAtLeast(0f))
        val q=if(w<.001f)TerraPose((a.x+b.x)*.5f,(a.y+b.y)*.5f,(a.z+b.z)*.5f,1f,0f,0f,0f)else TerraPose((a.x+b.x)*.5f,(a.y+b.y)*.5f,(a.z+b.z)*.5f,axis.x/(2*w),0f,axis.z/(2*w),w)
        batches[3].add(q,width,len*.56f,width,c,kind)
    }
    private fun fantasyHazard(o:TerraBox,p:TerraPose,t:Double){
        val x=p.x;val y=p.y;val z=p.z;val phase=t*3+o.phase
        val red=0xffa74334.toInt();val gold=0xffffa849.toInt();val dark=0xff563448.toInt()
        when(o.material){
            10,18->{
                // The orange sweep / tail is a real kinematic collider.
                val bodyX=x;val bodyY=3.8f+.20f*sin(phase).toFloat();val bodyZ=z+2.2f
                batches[3].add(TerraPose(bodyX,bodyY,bodyZ),.65f,.57f,1.5f,red,9)
                for(j in 0..5){val u=j/5f;cone(bodyX,bodyY+.53f,bodyZ-1f+u*2.4f,.10f,.21f+.12f*sin(u*PI.toFloat()),.14f,gold)}
                val neck=TerraV(bodyX,bodyY+.08f,bodyZ-1.02f)
                val head=TerraV(bodyX+.18f*sin(phase*.7).toFloat(),bodyY-.22f+.12f*sin(phase).toFloat(),bodyZ-1.83f)
                bone(neck,head,.38f,red)
                sphere(head.x,head.y,head.z,.43f,.40f,.55f,red,9)
                val jaw=TerraV(head.x,head.y-.20f-.15f*(.5f+.5f*sin(phase).toFloat()),head.z-.55f)
                bone(head,jaw,.21f,gold)
                sphere(jaw.x,jaw.y,jaw.z,.28f,.12f,.33f,dark,9)
                for(side in listOf(-1,1)){
                    val a=side*(.28+.30*sin(phase));val qz=sin(a/2).toFloat();val qw=cos(a/2).toFloat()
                    batches[if(side==1)4 else 5].add(TerraPose(bodyX+side*.43f,bodyY+.18f,bodyZ,qz=qz,qw=qw),2.8f,.7f,1.9f,dark,9)
                    cone(bodyX+side*.26f,bodyY+.52f,bodyZ-1.2f,.13f,.38f,.13f,gold)
                    sphere(bodyX+side*.33f,bodyY-.08f,bodyZ-1.6f,.07f,.08f,.10f,0xffffee8b.toInt(),2)
                }
                var joint=TerraV(bodyX,bodyY,bodyZ+1.2f)
                for(j in 1..8){val k=j/8f;val a=phase-k*3.0;val next=joint+TerraV(.17f*sin(a).toFloat(),-.075f+.08f*cos(a).toFloat(),.32f)
                    bone(joint,next,.34f*(1f-k*.80f),red);joint=next
                }
                cone(joint.x,joint.y,joint.z,.16f,.17f,.17f,gold)
                if(o.material==10)for(j in 0..10){val k=j/10f;sphere(x+(k*2-1)*o.hx,y+.18f*sin(phase+j).toFloat(),z,.29f,.28f,.42f,if(j%2==0)gold else 0xffff592f.toInt(),2)}
                else for(j in 0..8){val k=j/8f;sphere(x+(k*2-1)*o.hx,y,z,.34f,.34f,.44f,red)}
            }
            11->{
                val rock=0xff847a82.toInt()
                box(x,3.2f,z+1.8f,1.1f,1.2f,.72f,rock)
                sphere(x,4.75f,z+1.8f,.73f,.75f,.65f,rock)
                for(side in listOf(-1,1)){box(x+side*1.55f,2.6f,z+1.6f,.47f,1.35f,.50f,rock);sphere(x+side*.27f,4.8f,z+1.19f,.12f,.10f,.10f,gold,2)}
                box(x,y,z,o.hx,o.hy,o.hz,rock)
            }
            12->{for(j in 0..12){val k=j/12f;sphere(x+(k*2-1)*o.hx,y+.12f*sin(phase+j*.6).toFloat(),z,.32f,.40f,.40f,0xff548f66.toInt())};sphere(x+o.hx,y+.2f,z,.45f,.45f,.53f,0xff83bd55.toInt());}
            13->{sphere(x,y+1.1f,z,.95f,.62f,1f,dark);sphere(x,y+.65f,z-.75f,.54f,.43f,.5f,dark);for(side in listOf(-1,1))for(j in 0..3){val zz=z-.8f+j*.5f;box(x+side*1.1f,y+.55f+.12f*sin(phase+j).toFloat(),zz,.75f,.07f,.08f,dark);box(x+side*1.7f,y,zz,.09f,.55f,.09f,dark)}}
            14->{sphere(x,y,z,.36f,.36f,.36f,0xffbccbd9.toInt());val a=t*o.rate+o.phase;for(j in 0..5){val k=(j-2.5f)/2.5f;cone(x+cos(a).toFloat()*k*o.hx,y+.22f,z-sin(a).toFloat()*k*o.hx,.18f,.30f,.20f,0xffe4e9ec.toInt())}}
            15->{for(j in 0..2)box(x,y+(j+1)*.35f,z,o.hx*.82f,.12f,o.hz*.85f,0xffb8a78e.toInt())}
            16->{for(j in 0..4)box(x-o.hx+j*o.hx*.5f,y+.13f,z,.10f,.11f,o.hz,0xffa4f0de.toInt(),2)}
            17->{for(j in 0..10)sphere(x-o.hx+j*o.hx*.2f,y,z,.22f,.18f,.24f,0xffff4b8a.toInt(),2)}
        }
    }
    /** Creature is rendered wholly inside its physical side hull. The attack
     * volume remains visible on the track, with the exact native pose/extent. */
    private fun stableDragon(o:TerraBox,t:Double){
        val x=o.base.x;val y=o.base.y;val z=o.base.z;val a=t*3
        val red=0xffa74031.toInt();val dark=0xff572e46.toInt();val gold=0xffffb65f.toInt()
        sphere(x,y,z,.70f,.56f,1.10f,red,9)
        val head=TerraV(x,y+.12f+.10f*sin(a).toFloat(),z-1.62f)
        bone(TerraV(x,y,z-.65f),head,.32f,red)
        sphere(head.x,head.y,head.z,.39f,.32f,.48f,red,9)
        sphere(head.x,head.y-.17f,head.z-.36f,.28f,.12f,.25f,gold,9)
        for(side in listOf(-1,1)){
            val angle=side*(.18+.23*sin(a));val qz=sin(angle/2).toFloat();val qw=cos(angle/2).toFloat()
            batches[if(side==1)4 else 5].add(TerraPose(x+side*.42f,y+.10f,z,qz=qz,qw=qw),2.40f,.50f,1.65f,dark,9)
            cone(x+side*.23f,head.y+.38f,head.z,.11f,.28f,.12f,gold)
            sphere(x+side*.30f,head.y,head.z-.17f,.09f,.09f,.10f,gold,2)
        }
        for(j in 0..5){val u=j/5f;sphere(x+.22f*sin(a+u*4).toFloat(),y-.18f*u,z+.95f+u*1.65f,.30f*(1-.76f*u),.25f*(1-.76f*u),.28f,red,9)}
    }
    private fun stableMonster(o:TerraBox,t:Double){
        val x=o.base.x;val y=o.base.y;val z=o.base.z
        val a=t*2.6+o.phase
        val c=when(o.material){22->0xff84766d.toInt();23->0xff4a9567.toInt();else->0xff6c415c.toInt()}
        when(o.material){
            22->{box(x,y-.35f,z,.86f,1.1f,.62f,c);sphere(x,y+1.15f,z,.58f,.58f,.55f,c)
                for(side in listOf(-1,1)){val hand=TerraV(x+side*1.70f,y-.50f+.25f*sin(a+side).toFloat(),z-.45f);bone(TerraV(x+side*.8f,y+.45f,z),hand,.36f,c,0);sphere(hand.x,hand.y,hand.z,.48f,.42f,.43f,c)}}
            23->{for(j in 0..12){val u=j/12f; sphere(x+(u*2-1)*2.35f,y+.36f*sin(a+u*6).toFloat(),z+.4f*cos(a+u*6).toFloat(),.35f,.32f,.39f,c,9)};sphere(x+2.45f,y+.3f,z,.47f,.39f,.49f,c,9)}
            24->{sphere(x,y,z,.9f,.6f,.95f,c);sphere(x,y-.14f,z-.95f,.53f,.43f,.51f,c)
                for(side in listOf(-1,1))for(j in 0..3){val zz=z-.8f+j*.5f;val knee=TerraV(x+side*1.55f,y+.50f+.15f*sin(a+j).toFloat(),zz);val toe=TerraV(x+side*2.45f,y-1.25f,zz+.15f);bone(TerraV(x+side*.65f,y,zz),knee,.12f,c);bone(knee,toe,.10f,c)}}
        }
    }
    fun draw(f:TerraFrame,w:Int,h:Int,look:StudioLook){
        val d=f.design;val sector=f.streamStart.toLong()+max(0,(f.ball[2]/TerraTrack.sectorLength(d)).toInt());val realm=TerraChaos.realm(sector);val world=if(d.fantasy)realmWorld(realm) else worlds[d.world]
        val k="${d.route}:${d.size}:${f.parameter}:${f.round}:${d.course}:${d.difficulty}:${f.streamStart}:${d.chaos}:${d.expanded}:${d.finalCourse}:${f.stable}:${f.continuous}"
        if(trackKey!=k||track==null){track=TerraTrack.create(d,f.parameter,f.round,f.streamStart,f.stable,f.continuous);trackKey=k;rebuildRibbon(checkNotNull(track))}
        val t=checkNotNull(track);val b=f.ball;val z=b[2];val r=d.radius
        for(batch in batches)batch.clear()
        val origin=f.streamStart.toLong()*t.length.toLong()
        if(preview){
            val now=System.nanoTime()
            if(lastDraw!=0L){val ms=(now-lastDraw)/1e6;if(ms<250){frameMean=.94*frameMean+.06*ms
                if(frameMean>27){slowFrames++;fastFrames=0}else if(frameMean<19){fastFrames++;slowFrames=0}else{slowFrames=0;fastFrames=0}
                if(slowFrames>24){adaptiveLimit=(adaptiveLimit-1).coerceAtLeast(0);slowFrames=0}
                if(fastFrames>180){adaptiveLimit=(adaptiveLimit+1).coerceAtMost(2);fastFrames=0}
            }};lastDraw=now
        }
        val quality=if(preview)min(d.quality,if(f.continuous)min(1,adaptiveLimit)else adaptiveLimit)else d.quality
        val key="$world:$quality:$origin:"+Math.floorDiv(origin+floor(z).toLong(),20L)
        if(sceneryKey!=key){
            scenery(world,z,quality,origin,preview&&f.continuous)
            for(i in batches.indices){val b=batches[i];val c=cachedScenery[i];b.data.copyInto(c.data,0,0,b.n);c.n=b.n}
            sceneryKey=key
        }else for(i in batches.indices){val b=batches[i];val c=cachedScenery[i];c.data.copyInto(b.data,0,0,c.n);b.n=c.n}
        var plank=0
        for(o in t.boxes){
            val index=if(o.material==20)plank++*7 else -1
            if(abs(o.base.z-z)>(if(f.continuous&&preview)82 else 115))continue
            if(f.stable&&o.material in 21..24){if(abs(o.base.z-z)<(if(f.continuous&&preview)52 else 80)){if(o.material==21)stableDragon(o,f.seconds)else stableMonster(o,f.seconds)};continue}
            val p=if(index>=0&&index+6<f.bridge.size)TerraPose(f.bridge[index],f.bridge[index+1],f.bridge[index+2],f.bridge[index+3],f.bridge[index+4],f.bridge[index+5],f.bridge[index+6])else o.pose(f.seconds)
            val c=when(o.material){0->0xffa7b1b7.toInt();1->0xff77828a.toInt();2->world.accent;3->0xffcfad67.toInt();4->0xffe5bb55.toInt();5->0xff668da0.toInt();7->0xfff18739.toInt();8->0xff79c8e9.toInt();9->0xff5ddc95.toInt();10->0xffd85a28.toInt();11->0xff716a74.toInt();12->0xff548f66.toInt();13->0xff563448.toInt();14->0xffd2dbe1.toInt();15->0xffa39584.toInt();16->0xff537d91.toInt();17->0xffc23e72.toInt();18->0xffa74334.toInt();20->0xffa87949.toInt();else->0xffdae3de.toInt()}
            batches[0].add(p,o.hx,o.hy,o.hz,c,if(o.material==6)5 else if(o.material==4||o.material==7||f.stable&&o.material in 10..18)6 else if(o.material==9)7 else if(o.material==8)8 else if(o.material==0||o.material==5)4 else 0)
            if(o.material in 10..18&&!f.stable)fantasyHazard(o,p,f.seconds)
            if(o.motion==3){box(o.base.x,o.base.y+.10f,o.base.z,2.7f,.09f,.12f,0xff56636c.toInt());for(side in listOf(-1,1))box(side*2.65f,1.45f,o.base.z,.10f,1.55f,.12f,0xff56636c.toInt())}
            if(o.material==0&&o.hz>2f&&o.base.y>-.5f&&o.base.qx==0f&&o.base.qy==0f&&o.base.qz==0f){
                for(side in listOf(-1,1))box(o.base.x+side*(o.hx-.07f),o.base.y+o.hy+.008f,o.base.z,.022f,.009f,o.hz*.98f,0xfff2f4ee.toInt())
                if(o.base.z%48<24)box(0f,-4f,o.base.z,.23f,3.7f,.23f,world.rock)
            }
        }
        if(d.course!=0)for(p in t.pickups){
            if(f.collected and (1L shl p.id)!=0L||abs(p.z-z)>75)continue
            val angle=f.seconds*2.8+p.id
            batches[if(quality<2)1 else 3].add(TerraPose(p.x,p.y+.10f*sin(angle).toFloat(),p.z,0f,sin(angle*.5).toFloat(),0f,cos(angle*.5).toFloat()),.25f,.25f,.075f,0xffffc94c.toInt(),2)
        }
        val color=when(d.skin){0->0xff25343a.toInt();1->0xffb4c2d0.toInt();2->0xffca8135.toInt();3->0xff247dba.toInt();4->0xffe7e5db.toInt();else->look.first}
        batches[3].add(TerraPose(b[0],b[1],b[2],b[3],b[4],b[5],b[6]),r,r,r,color,1)
        if((f.boosting||d.fantasy&&hypot(b[7],b[9])>10f)&&(!f.continuous||quality>0)){for(j in 1..(if(f.continuous&&preview)4 else 8)){val k=j*.085f;val pz=b[2]-b[9]*k;val px=b[0]-b[7]*k;val py=b[1]-b[8]*k;val scale=r*(.30f-j*.025f);sphere(px,py,pz,scale,scale,scale*2.2f,0xff6cebc9.toInt(),2)}}
        // Soft approximate contact patch is rendered only when supported.
        if(b[10]>.5f)sphere(b[0],b[1]-r+.012f,b[2],r*.80f,.012f,r*.80f,0xff42494a.toInt(),0)
        if(f.ghost.size==3)sphere(f.ghost[0],f.ghost[1],f.ghost[2],r*.85f,r*.85f,r*.85f,0xff81d9ed.toInt(),2)
        if(d.expanded&&quality>0){val speed=hypot(b[7],b[9]);if(speed>8f){for(j in 1..(if(quality==1)6 else 16)){val u=j*.045f;val a=j*2.39996f+f.seconds.toFloat()*3f;val k=r*(.55f+.1f*sin(a));val sz=.045f+(speed/27f)*.05f;sphere(b[0]-b[7]*u+cos(a)*k,b[1]-b[8]*u+sin(a)*k,b[2]-b[9]*u,sz,sz,sz*(2f+speed*.18f),0xff8be4ff.toInt(),2)}}}
        val sky=if(d.fantasy){val progress=(sector%6).toFloat()+((z/t.length)%1f).coerceIn(0f,1f);color(world.sky,realmWorld((realm+1)%7).sky,((progress-5.2f)/.8f).coerceIn(0f,1f))}else world.sky
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glDisable(G.GL_CULL_FACE);G.glDisable(G.GL_BLEND)
        G.glClearColor(Color.red(sky)/255f,Color.green(sky)/255f,Color.blue(sky)/255f,1f);G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT)
        val x=f.camera[0];val y=f.camera[1];val pz=f.camera[2]
        val speed=hypot(b[7],b[9]);val airborne=b[10]<.5f&&b[1]>1.1f
        val cam=if(d.camera==4)0 else d.camera
        val distance=if(f.continuous)11f+speed*.21f else if(d.fantasy)11f+speed*.27f+(if(airborne)4f else 0f) else if(airborne)11f else 8.5f+speed*.16f
        val eye=when(cam){1->floatArrayOf(x+3.5f,y+16f,pz-7f);2->floatArrayOf(x+10f,y+5.3f,pz-3.5f);3->floatArrayOf(x+1f,y+4.1f,pz+distance);else->floatArrayOf(x*.75f,y+4.6f,pz-distance)}
        if(d.camera==4&&!f.continuous){val k=if(d.finalCourse&&t.module(z).type in listOf(64,65)){if(f.stable).72f else 1f}else f.directorBlend;eye[0]+=(x+10f-eye[0])*k;eye[1]+=(y+5.3f-eye[1])*k;eye[2]+=(pz-3.5f-eye[2])*k}
        val stunt=f.stable&&!f.continuous&&t.module(z).type in listOf(64,65,67)
        if(stunt&&d.camera==4){val k=max(.35f,f.directorBlend);eye[0]+=(x+14f-eye[0])*k;eye[1]+=(max(y+6f,8f)-eye[1])*k;eye[2]+=(pz-9f-eye[2])*k}
        val targetZ=if(stunt&&d.camera==4)b[2]+1.7f else pz+(if(cam==3)-1.8f else if(cam==2)2f else if(d.camera==4)4f-2f*f.directorBlend else 4f)
        // Conservative camera obstruction test against local hazard bounds.
        // Raise the camera rather than clip through a moving obstacle.
        if(!f.continuous)for(o in t.boxes){
            if((o.material !in 1..3&&o.material!=7&&o.material !in 10..18&&o.material !in 21..24)||abs(o.base.z-pz)>24)continue
            val p=o.pose(f.seconds)
            for(j in 1..8){val u=j/9f;val cx=eye[0]+(x*.6f-eye[0])*u;val cy=eye[1]+(y*.70f-eye[1])*u;val cz=eye[2]+(targetZ-eye[2])*u
                if(abs(cx-p.x)<o.hx+.35f&&abs(cz-p.z)<o.hz+.35f&&abs(cy-p.y)<o.hy+.35f){eye[1]=max(eye[1],p.y+o.hy+2.4f);break}
            }
        }
        Matrix.setLookAtM(view,0,eye[0],eye[1],eye[2],if(stunt)b[0] else x*.6f,if(stunt)b[1] else y*.70f,targetZ,0f,1f,0f)
        Matrix.perspectiveM(projection,0,(if(w<h)61f else 48f)+(if(d.fantasy)(speed*.65f).coerceAtMost(12f) else 0f),w.toFloat()/h.coerceAtLeast(1),.15f,160f);Matrix.multiplyMM(vp,0,projection,0,view,0)
        G.glUseProgram(program);G.glUniformMatrix4fv(G.glGetUniformLocation(program,"uVP"),1,false,vp,0)
        G.glUniform3f(G.glGetUniformLocation(program,"uEye"),eye[0],eye[1],eye[2])
        G.glUniform3f(G.glGetUniformLocation(program,"uFog"),Color.red(sky)/255f,Color.green(sky)/255f,Color.blue(sky)/255f)
        G.glUniform1i(G.glGetUniformLocation(program,"uPremium"),if(f.continuous&&preview&&quality==0)0 else if(d.finalCourse&&(!preview||quality>0))2 else if(d.expanded)1 else 0);G.glUniform1i(G.glGetUniformLocation(program,"uWorld"),world.kind);G.glUniform1i(G.glGetUniformLocation(program,"uStyle"),look.style)
        if(ribbonCount>0){G.glBindVertexArray(ribbonVao);G.glVertexAttrib3f(2,0f,0f,0f);G.glVertexAttrib3f(3,1f,1f,1f);G.glVertexAttrib4f(4,0f,0f,0f,1f);G.glVertexAttrib3f(5,.42f,.64f,.72f);G.glVertexAttrib1f(6,4f);G.glDrawArrays(G.GL_TRIANGLES,0,ribbonCount)}
        for(i in batches.indices){
            val batch=batches[i];if(batch.n==0)continue;val m=checkNotNull(meshes[i]);scratch.clear();scratch.put(batch.data,0,batch.n);scratch.flip()
            G.glBindVertexArray(m.vao);G.glBindBuffer(G.GL_ARRAY_BUFFER,m.stream);G.glBufferSubData(G.GL_ARRAY_BUFFER,0,batch.n*4,scratch)
            G.glDrawArraysInstanced(G.GL_TRIANGLES,0,m.count,batch.n/14)
        }
        G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0);G.glDisable(G.GL_DEPTH_TEST)
        if(f.hud!=3)hud(f,w,h)
    }
    private fun hud(f:TerraFrame,w:Int,h:Int){
        val bw=min(if(preview&&f.continuous)320 else if(preview&&f.stable)480 else 640,w.coerceAtLeast(1));val bh=(bw.toDouble()*h/w.coerceAtLeast(1)).roundToInt().coerceIn(1,1440)
        val fresh=bitmap?.width!=bw||bitmap?.height!=bh
        if(fresh){bitmap?.recycle();bitmap=Bitmap.createBitmap(bw,bh,Bitmap.Config.ARGB_8888);token=""}
        val k="${f.variant}:${f.checkpoint}:${f.status}:${f.attempts}:${f.automatic}:${(hypot(f.ball[7],f.ball[9])*3.6).toInt()}:${f.round}:${f.score}:${f.coins}:${f.combo}:${f.energy.toInt()}:${f.bestScore}:${f.streamStart}:${f.lives}:${f.rankedManual}:${f.hud}"
        val b=checkNotNull(bitmap);G.glActiveTexture(G.GL_TEXTURE0);G.glBindTexture(G.GL_TEXTURE_2D,texture)
        val bucket=(f.seconds*(if(preview&&f.continuous)4 else 8)).toLong();val urgent="${f.variant}:${f.status}:${f.checkpoint}:${f.streamStart}:${f.hud}"
        if(token!=k&&(!f.stable||fresh||bucket!=lastHudBucket||urgent!=hudStatus)){
            lastHudBucket=bucket;hudStatus=urgent
            token=k;b.eraseColor(Color.TRANSPARENT);val c=Canvas(b);val scale=min(bw/480f,bh/400f);c.scale(scale,scale);val W=bw/scale;val H=bh/scale
            fun text(s:String,x:Float,y:Float,size:Float,col:Int=Color.WHITE){paint.color=col;paint.textSize=size;c.drawText(s,x,y,paint)}
            if(f.hud==2){paint.color=0xb7182939.toInt();c.drawRoundRect(W*.13f,12f,W*.87f,53f,13f,13f,paint);text("SCORE "+f.score+"  ·  "+(hypot(f.ball[7],f.ball[9])*3.6f).toInt()+" km/h",W*.5f,38f,16f)}else{
            paint.color=0xcd162532.toInt();c.drawRoundRect(W*.05f,12f,W*.95f,if(f.design.fantasy)144f else if(f.design.course==0)80f else 115f,15f,15f,paint)
            val d=f.design;val sec=f.streamStart.toLong()+max(0,(f.ball[2]/TerraTrack.sectorLength(d)).toInt())
            text(if(f.continuous)"NONSTOP AUTO · "+TerraChaos.worlds[TerraChaos.realm(sec)] else if(d.fantasy)TerraChaos.worlds[TerraChaos.realm(sec)]+" · "+TerraDesign.choices[13][d.chaos] else TerraDesign.choices[0][d.world]+" · "+if(f.automatic)"AUTO" else "MANUAL",W*.5f,32f,14f)
            text(if(f.design.course==0)f.label else "SCORE  "+f.score+"   ·   BEST  "+f.bestScore,W*.5f,55f,16f)
            if(!f.continuous){paint.color=0xff51616d.toInt();c.drawRoundRect(W*.16f,66f,W*.84f,72f,3f,3f,paint)
            paint.color=0xffb0e872.toInt();c.drawRoundRect(W*.16f,66f,W*(.16f+.68f*(f.checkpoint+1)/TerraDesign.lengths[f.parameter]),72f,3f,3f,paint)}
            if(f.design.course!=0){
                text("Coins "+f.coins+"   ·   ×"+f.combo+"   ·   "+f.distance+" m"+if(f.design.course==2&&f.design.mode in listOf(0,2))"  ·  ♥"+f.lives else "",W*.5f,88f,13f,0xffffd784.toInt())
                paint.color=0xff40556b.toInt();c.drawRoundRect(W*.16f,98f,W*.84f,105f,3f,3f,paint)
                paint.color=0xff69e7d2.toInt();c.drawRoundRect(W*.16f,98f,W*(.16f+.68f*f.energy/100f),105f,3f,3f,paint)
            }
            if(d.fantasy){val hazard=if(f.continuous)TerraContinuous.name(TerraContinuous.type(sec.toInt(),d.route))else TerraTrack.names[TerraChaos.type(sec.toInt(),d.chaos,d.route,d.expanded,d.finalCourse)];text(hazard+" · "+(hypot(f.ball[7],f.ball[9])*3.6f).toInt()+" km/h",W*.5f,128f,14f,0xffd6f5ff.toInt())}
            if(f.status!=0){paint.color=0xe5162532.toInt();c.drawRoundRect(W*.10f,H*.43f,W*.9f,H*.58f,18f,18f,paint);text(if(f.status==2)"COURSE COMPLETE" else if(f.status==3)"GAME OVER" else "CHECKPOINT RETRY",W*.5f,H*.49f,22f,0xffd8f6bb.toInt());text("Attempt "+f.attempts,W*.5f,H*.54f,14f)}
            }
            if(fresh)GLUtils.texImage2D(G.GL_TEXTURE_2D,0,b,0)else GLUtils.texSubImage2D(G.GL_TEXTURE_2D,0,0,0,b)
        }
        G.glUseProgram(textProgram);G.glUniform1i(G.glGetUniformLocation(textProgram,"uImage"),0);G.glBindVertexArray(textVao)
        G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_ONE,G.GL_ONE_MINUS_SRC_ALPHA);G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4);G.glDisable(G.GL_BLEND);G.glBindVertexArray(0)
    }
    override fun close(){
        for(m in meshes.filterNotNull()){G.glDeleteVertexArrays(1,intArrayOf(m.vao),0);G.glDeleteBuffers(2,intArrayOf(m.vbo,m.stream),0)}
        if(ribbonVao!=0){G.glDeleteVertexArrays(1,intArrayOf(ribbonVao),0);G.glDeleteBuffers(1,intArrayOf(ribbonVbo),0);ribbonVao=0;ribbonVbo=0;ribbonCount=0}
        meshes.fill(null);if(textVao!=0)G.glDeleteVertexArrays(1,intArrayOf(textVao),0);if(texture!=0)G.glDeleteTextures(1,intArrayOf(texture),0)
        if(program!=0)G.glDeleteProgram(program);if(textProgram!=0)G.glDeleteProgram(textProgram);textVao=0;texture=0;program=0;textProgram=0;bitmap?.recycle();bitmap=null
    }
    companion object{
        private val VERTEX="""
            #version 300 es
            precision highp float;
            precision highp int;
            layout(location=0) in vec3 aPos;
            layout(location=1) in vec3 aNormal;
            layout(location=2) in vec3 iPos;
            layout(location=3) in vec3 iScale;
            layout(location=4) in vec4 iQuat;
            layout(location=5) in vec3 iColor;
            layout(location=6) in float iKind;
            uniform mat4 uVP;
            out vec3 vWorld,vNormal,vLocal,vColor;
            flat out int vKind;
            vec3 rot(vec3 p,vec4 q){return p+2.*cross(q.xyz,cross(q.xyz,p)+q.w*p);}
            void main(){vWorld=iPos+rot(aPos*iScale,iQuat);vNormal=normalize(rot(aNormal/max(iScale,vec3(.001)),iQuat));vLocal=aPos;vColor=iColor;vKind=int(iKind+.5);gl_Position=uVP*vec4(vWorld,1.);}
        """.trimIndent()
        private val FRAGMENT="""
            #version 300 es
            precision highp float;
            precision highp int;
            in vec3 vWorld,vNormal,vLocal,vColor;flat in int vKind;
            uniform vec3 uEye,uFog;uniform int uWorld,uStyle,uPremium;
            out vec4 frag;
            void main(){
                vec3 n=normalize(vNormal);vec3 eye=normalize(uEye-vWorld);vec3 l=normalize(vec3(-.5,.9,-.32));
                vec3 c=vColor;float diff=max(0.,dot(n,l));float spec=pow(max(0.,dot(n,normalize(l+eye))),uStyle==1?12.:45.);
                if(vKind==1){
                    vec3 p=normalize(vLocal);float a=atan(p.z,p.x);float stripe=pow(abs(sin(a*5.+p.y*9.)),19.);
                    float cells=step(.25,fract(p.y*13.+.5))*step(.15,fract(a*6.));
                    c=mix(c,vec3(.63,.92,.24),stripe*cells*.95);spec*=1.7;
                }else if(vKind==3){c*=.91+.09*sin(vWorld.x*1.7)*sin(vWorld.z*.9);}
                else if(vKind==4){float fine=fract(sin(dot(floor(vWorld*48.),vec3(17.,73.,41.)))*43758.5);c*=.94+.08*fine;}
                else if(vKind==5){c=mix(vec3(.15),vec3(.94),mod(floor(vWorld.x*2.)+floor(vWorld.z*2.),2.));}
                else if(vKind==6){c=mix(c,vec3(.18),step(.5,fract(vWorld.z*1.5)));}
                else if(vKind==7){c=mix(c,vec3(.72,1.,.86),pow(abs(sin(vWorld.z*2.2-abs(vWorld.x)*3.)),12.));}
                else if(vKind==8){c=mix(c,vec3(.86,.98,1.),pow(abs(sin(vWorld.x*6.+vWorld.z*3.)),18.)*.5);spec*=2.;}
                if(vKind==9){float scales=pow(abs(sin(vLocal.z*38.+sin(vLocal.x*27.)*1.8)),5.);c*=.72+.28*scales;spec*=.7;}
                vec3 color=c*(.42+.58*diff)+vec3(.29)*spec;
                if(uPremium==2){
                    vec3 h=normalize(l+eye);float nv=max(.001,dot(n,eye));float nl=max(.001,dot(n,l));float nh=max(.001,dot(n,h));float vh=max(.001,dot(eye,h));
                    float metal=vKind==1?.72:vKind==4?.28:.08;float rough=vKind==1?.24:vKind==8?.20:.62;
                    float a=rough*rough;float a2=a*a;float den=nh*nh*(a2-1.)+1.;float D=a2/(3.14159265*den*den);float k=(rough+1.)*(rough+1.)/8.;
                    float vis=(nv/(nv*(1.-k)+k))*(nl/(nl*(1.-k)+k));vec3 F0=mix(vec3(.04),c,metal);vec3 F=F0+(1.-F0)*pow(1.-vh,5.);
                    vec3 brdf=(1.-F)*(1.-metal)*c/3.14159265+D*vis*F/max(.004,4.*nl*nv);color=brdf*nl*3.2+c*.24+F*.16; color=pow(color/(color+vec3(.8)),vec3(.4545));
                }else if(uPremium==1){float rim=pow(1.-max(0.,dot(n,eye)),3.);vec3 fill=vec3(.25,.37,.52)*max(0.,dot(n,normalize(vec3(.6,.3,.7))));color+=c*fill+rim*vec3(.16,.23,.31);color=color/(color+vec3(.65))*1.4;}
                if(vKind==2||uWorld==5&&vKind==6)color+=c*.45;
                float fog=smoothstep(35.,140.,length(uEye-vWorld));color=mix(color,uFog,fog);
                frag=vec4(clamp(color,0.,1.),1.);
            }
        """.trimIndent()
        private val TEXT_VERTEX="""
            #version 300 es
            out vec2 uv;
            void main(){vec2 p=vec2(float(gl_VertexID&1),float((gl_VertexID>>1)&1));uv=vec2(p.x,1.-p.y);gl_Position=vec4(p*2.-1.,0.,1.);}
        """.trimIndent()
        private val TEXT_FRAGMENT="""
            #version 300 es
            precision mediump float;
            in vec2 uv;uniform sampler2D uImage;out vec4 frag;
            void main(){frag=texture(uImage,uv);}
        """.trimIndent()
    }
}
