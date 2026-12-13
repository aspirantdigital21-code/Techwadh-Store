package com.techwadh.store

import android.graphics.Color
import android.opengl.GLES30 as G
import android.opengl.Matrix
import com.techwadh.engine.CubeContinuum
import com.techwadh.engine.CubeFrame
import com.techwadh.engine.NestedCube
import com.techwadh.engine.NestedCinema
import com.techwadh.engine.ViewerCinema
import com.techwadh.engine.ShapeNesting
import com.techwadh.engine.ShapeMesh
import com.techwadh.engine.ShapeDesign
import com.techwadh.engine.AdaptiveShellMesh
import com.techwadh.engine.ContinuumModes
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** Context-owned real indexed-by-vertex 3D mesh pass, perspective + depth + direct lighting.
 * Same painter is used by preview and encoder. Contact shadow is an approximation. */
class CubePainter:AutoCloseable{
    private var program=0;private var vao=0;private var vbo=0
    private var modelLoc=-1;private var vpLoc=-1;private var colorLoc=-1;private var eyeLoc=-1;private var styleLoc=-1;private var detailLoc=-1;private var ballLoc=-1;private var contactLoc=-1
    private data class MeshBuffer(val vao:Int,val vbo:Int,val vertices:Int)
    private data class ShapeBuffers(val body:MeshBuffer,val panels:MeshBuffer)
    private data class ShellKey(val outer:ShapeNesting.Shape,val inner:ShapeNesting.Shape,val pattern:Int,val sector:Int,val adaptive:Boolean)
    private val shapeBuffers=LinkedHashMap<ShellKey,ShapeBuffers>(24,0.75f,true)
    private var finishLoc=-1
    private var premiumLoc=-1
    private val shellRoot=FloatArray(16)
    private val model=FloatArray(16);private val view=FloatArray(16);private val projection=FloatArray(16);private val vp=FloatArray(16)
    fun initialize(){
        val vs=shader(G.GL_VERTEX_SHADER, """#version 300 es
            precision highp float;precision highp int;
            layout(location=0) in vec3 aPos;layout(location=1) in vec3 aNormal;
            uniform mat4 uModel,uVP;out vec3 normal;out vec3 world;out vec3 local;
            void main(){vec4 p=uModel*vec4(aPos,1.0);world=p.xyz;local=aPos;normal=normalize(transpose(inverse(mat3(uModel)))*aNormal);gl_Position=uVP*p;}
        """.trimIndent())
        val fs=try{shader(G.GL_FRAGMENT_SHADER, """#version 300 es
            precision highp float;precision highp int;
            in vec3 normal;in vec3 world;in vec3 local;uniform vec3 uColor,uEye,uBall;uniform int uStyle,uDetail,uPremium,uFinish;uniform vec4 uContact;out vec4 frag;
            void main(){
                vec3 n=normalize(normal);vec3 l=normalize(vec3(-0.6,1.0,0.45));vec3 v=normalize(uEye-world);
                float diffuse=max(dot(n,l),0.0);float spec=pow(max(dot(n,normalize(l+v)),0.0),32.0);
                vec3 c=uColor*(0.34+0.66*diffuse)+vec3(spec*(uStyle==2?0.38:0.12));
                if(uStyle==1)c=uColor*(0.55+0.45*diffuse);
                if(uStyle==3)c=mix(c,uColor,0.4);
                if(uStyle==4)c=uColor*(0.42+0.58*diffuse);
                if(uDetail>0){
                    vec3 q=abs(local);vec2 uv=q.x>q.y&&q.x>q.z?local.yz:(q.y>q.z?local.xz:local.xy);
                    float cells=float(uDetail);vec2 grid=abs(fract((uv+0.5)*cells)-0.5);
                    float edge=max(grid.x,grid.y);float aa=max(fwidth(edge),0.012);
                    float line=smoothstep(0.43-aa,0.43+aa,edge);
                    c*=1.0-0.23*line;c+=vec3(0.07)*(1.0-line)*spec;
                }
                if(uFinish>0){
                    float ndv=max(dot(n,v),0.0);
                    float fres=pow(1.0-ndv,4.0);
                    vec3 refl=reflect(-v,n);
                    float studio=0.5+0.5*sin(refl.x*6.0+refl.y*2.0);
                    float gloss=pow(max(dot(n,normalize(l+v)),0.0),64.0);
                    if(uFinish==1)c=uColor*(0.36+0.64*diffuse)+vec3(0.42*gloss+0.07*fres);
                    if(uFinish==2)c=uColor*(0.53+0.47*diffuse)+vec3(0.035*spec);
                    if(uFinish==3)c=uColor*(0.28+0.45*diffuse+0.30*studio)+vec3(0.48*gloss+0.18*fres);
                    if(uFinish==4)c=uColor*(0.75+0.25*diffuse)+uColor*fres*0.4;
                    if(uFinish==5){vec3 film=0.5+0.5*cos(vec3(0.0,2.1,4.2)+ndv*9.0);c=mix(uColor,film,0.33+fres*0.4)*(0.46+0.54*diffuse)+vec3(gloss*0.22);}
                    if(uFinish==6)c=mix(uColor,vec3(0.86),0.24)*(0.60+0.40*diffuse)+vec3(fres*0.20+0.07*spec);
                }
                if(uPremium==1){
                    float rim=pow(1.0-max(dot(n,v),0.0),3.0);
                    float fill=max(dot(n,normalize(vec3(0.65,0.5,-0.7))),0.0);
                    c+=uColor*fill*0.10+vec3(rim*0.035);
                    c*=0.91+0.09*max(n.y,0.0);
                }
                if(uDetail==0&&n.y>0.2){
                    float dist=length((world.xz-uBall.xz)*vec2(1.0,0.9));
                    float shadow=exp(-dist*dist*3.6)*0.50*exp(-max(uBall.y-0.5,0.0)*2.0);c*=1.0-shadow;
                }
                if(uContact.w>0.0&&n.y>0.5){
                    vec2 d=(world.xz-uContact.xy)/uContact.z;
                    float soft=exp(-dot(d,d)*2.8)*uContact.w;
                    c*=1.0-soft;
                }
                frag=vec4(clamp(c,0.0,1.0),1.0);
            }
        """.trimIndent())}catch(e:Exception){G.glDeleteShader(vs);throw e}
        program=G.glCreateProgram();G.glAttachShader(program,vs);G.glAttachShader(program,fs);G.glLinkProgram(program)
        G.glDeleteShader(vs);G.glDeleteShader(fs);val n=IntArray(1);G.glGetProgramiv(program,G.GL_LINK_STATUS,n,0);check(n[0]!=0){G.glGetProgramInfoLog(program)}
        modelLoc=G.glGetUniformLocation(program,"uModel");vpLoc=G.glGetUniformLocation(program,"uVP");colorLoc=G.glGetUniformLocation(program,"uColor");eyeLoc=G.glGetUniformLocation(program,"uEye");styleLoc=G.glGetUniformLocation(program,"uStyle");detailLoc=G.glGetUniformLocation(program,"uDetail");ballLoc=G.glGetUniformLocation(program,"uBall");contactLoc=G.glGetUniformLocation(program,"uContact");premiumLoc=G.glGetUniformLocation(program,"uPremium");finishLoc=G.glGetUniformLocation(program,"uFinish")
        // Six faces projected to a rounded box, with geometric bevel normals.
        val mesh=ArrayList<Float>()
        val coords=floatArrayOf(-0.5f,-0.445f,0.445f,0.5f)
        fun face(nx:Float,ny:Float,nz:Float,ax:Float,ay:Float,az:Float,bx:Float,by:Float,bz:Float){
            for(j in 0..2)for(k in 0..2)for(i in intArrayOf(0,1,2,2,1,3)){
                val a=coords[j+(i and 1)];val b=coords[k+((i shr 1) and 1)]
                val px=nx*0.5f+a*ax+b*bx;val py=ny*0.5f+a*ay+b*by;val pz=nz*0.5f+a*az+b*bz
                val x=px.coerceIn(-0.445f,0.445f);val y=py.coerceIn(-0.445f,0.445f);val z=pz.coerceIn(-0.445f,0.445f)
                val dx=px-x;val dy=py-y;val dz=pz-z;val d=sqrt(dx*dx+dy*dy+dz*dz).coerceAtLeast(0.00001f)
                mesh.add(x+dx/d*0.055f);mesh.add(y+dy/d*0.055f);mesh.add(z+dz/d*0.055f);mesh.add(dx/d);mesh.add(dy/d);mesh.add(dz/d)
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
        if(f.trackW==0&&(f.trackD==ShapeNesting.MARKER||f.trackD==ShapeNesting.MOTION_V2)){
            if(f.trackD==ShapeNesting.MOTION_V2&&ShapeDesign.decode(f.variant).mode==4&&h>=2){
                val lower=h/2;val upper=h-lower
                G.glEnable(G.GL_SCISSOR_TEST)
                try{
                    G.glViewport(0,lower,w,upper);G.glScissor(0,lower,w,upper)
                    drawShape(f,w,upper,look)
                    G.glViewport(0,0,w,lower);G.glScissor(0,0,w,lower)
                    drawShape(ContinuumModes.second(f),w,lower,look)
                }finally{G.glDisable(G.GL_SCISSOR_TEST);G.glViewport(0,0,w,h)}
            }else drawShape(f,w,h,look)
            return
        }
        G.glUseProgram(program);G.glUniform1i(premiumLoc,0);G.glUniform1i(finishLoc,0)
        if(f.trackW==0&&f.trackD in -2..-1){drawCinema(f,w,h,look);return}
        if(f.trackW==0&&f.trackD==0){drawNested(f,w,h,look);return}
        val t=com.techwadh.engine.CubeTrack("",f.trackW,f.trackD);val cx=t.w/2f;val cz=t.d/2f
        val aspect=w.toFloat()/h.coerceAtLeast(1)
        fun smooth(x:Float):Float{val a=x.coerceIn(0f,1f);return a*a*(3f-2f*a)}
        val travel=smooth(f.local/0.16f)*smooth((1f-f.local)/0.14f)
        val tx=if(f.classic)cx else f.x*0.72f+cx*0.28f*travel
        val tz=if(f.classic)cz else f.z*0.72f+cz*0.28f*travel
        val radius=hypot((t.w+2.4).toDouble(),(t.d+2.4).toDouble()).toFloat()/2f
        val distance=if(f.classic)radius*1.32f/(tan(Math.toRadians(23.0)).toFloat()*minOf(1f,aspect)) else (4.8f+2.8f*travel)/minOf(1f,aspect).coerceAtLeast(0.45f)
        val az=if(f.classic)0.88f else 0.88f+0.19f*sin(f.local*2f*PI.toFloat())+f.variant*0.065f
        val ex=tx+cos(az)*distance*0.53f;val ey=distance*0.85f;val ez=tz+sin(az)*distance*0.53f
        Matrix.setLookAtM(view,0,ex,ey,ez,tx,0f,tz,0f,1f,0f)
        Matrix.perspectiveM(projection,0,46f,aspect,0.1f,distance*4+30)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glClearDepthf(1f);G.glClear(G.GL_DEPTH_BUFFER_BIT)
        G.glDisable(G.GL_CULL_FACE);G.glUseProgram(program);G.glUniform4f(contactLoc,0f,0f,1f,0f);G.glBindVertexArray(vao)
        G.glUniformMatrix4fv(vpLoc,1,false,vp,0);G.glUniform3f(eyeLoc,ex,ey,ez);G.glUniform1i(styleLoc,look.style);G.glUniform3f(ballLoc,f.x,f.y,f.z)
        val hue=floatArrayOf(0f,0f,0f);Color.colorToHSV(look.first,hue)
        val phase=(f.stage%997L).toFloat()*137.50776f
        val stageColor=if(f.classic)look.first else Color.HSVToColor(floatArrayOf((hue[0]+phase)%360f,maxOf(hue[1],0.52f),maxOf(hue[2],0.85f)))
        val secondary=tint(look.second,stageColor,0.45f)
        G.glUniform1i(detailLoc,0)
        if(f.classic)box(cx,-1.14f,cz,t.w+2.3f,0.24f,t.d+2.3f,tint(look.background,look.second,0.25f))
        else box(cx,-1.14f,cz,25f,0.24f,25f,tint(look.background,secondary,0.55f))
        val route=t.cells.toHashSet();val margin=if(f.classic)1 else 5
        for(x in -margin..t.w+margin)for(z in -margin..t.d+margin){
            if(x==0&&z==0)continue
            val onRoute=(x to z) in route
            val wave=(0.5f+0.5f*sin(x*0.65f+z*0.48f+(if(f.classic)0f else (f.stage%31L).toFloat()*0.7f)))
            val base=if(f.classic)tint(look.background,look.second,0.25f) else tint(secondary,tint(look.background,stageColor,0.58f),wave)
            val c=if(x==f.targetX&&z==f.targetZ)tint(stageColor,Color.WHITE,0.22f) else if(onRoute)tint(secondary,stageColor,0.48f) else base
            box(x.toFloat(),-0.5f,z.toFloat(),0.975f,1f,0.975f,c)
        }
        if(!f.classic)for(x in 0..4)for(z in 0..4)box((x-2)*0.195f,-1.015f,(z-2)*0.195f,0.18f,0.03f,0.18f,tint(stageColor,secondary,(x+z)/8f))
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,f.x,f.y,f.z)
        if(f.degrees!=0f)Matrix.rotateM(model,0,f.degrees,f.axisX,0f,f.axisZ)
        G.glUniform1i(detailLoc,if(f.classic)0 else 3+(f.stage%4).toInt())
        drawModel(stageColor)
        G.glBindVertexArray(0);G.glDisable(G.GL_DEPTH_TEST)
    }
    /** Four concentric generations of actual recessed tile geometry, plus the incoming
     * hollow cube. All visible surfaces share y=0 once seated. Camera and geometry
     * scale by the same ratio at the handoff; the earlier cube never rises again. */
    private fun drawNested(f:CubeFrame,w:Int,h:Int,look:StudioLook){
        val aspect=w.toFloat()/h.coerceAtLeast(1)
        val scale=NestedCube.zoomScale(f.local)
        val distance=(4.1f/minOf(1f,aspect).coerceAtLeast(0.40f))*scale
        val angle=when(f.variant){0->0.12f;1->-0.12f;2->0f;3->0.22f;else->-0.22f}
        val ex=sin(angle)*distance*0.38f;val ey=distance*0.925f;val ez=cos(angle)*distance*0.38f
        Matrix.setLookAtM(view,0,ex,ey,ez,0f,0f,0f,0f,1f,0f)
        Matrix.perspectiveM(projection,0,43f,aspect,0.06f*scale,200f*scale+80f)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glClearDepthf(1f);G.glClear(G.GL_DEPTH_BUFFER_BIT)
        G.glDisable(G.GL_CULL_FACE);G.glUseProgram(program);G.glUniform4f(contactLoc,0f,0f,1f,0f);G.glBindVertexArray(vao)
        G.glUniformMatrix4fv(vpLoc,1,false,vp,0);G.glUniform3f(eyeLoc,ex,ey,ez);G.glUniform1i(styleLoc,look.style)
        // No floating platform edges: the outermost ring covers the full camera frustum.
        // Color is attached to a generation rather than the current stage.
        for(k in 4 downTo 1){
            val size=3f.pow(k.toFloat())
            val level=f.stage-k
            G.glUniform3f(ballLoc,10000f,0f,10000f)
            shell(0f,-size/2f,0f,size,1f,0f,nestedColor(level,f.variant,look),gridCount(f.variant))
        }
        val color=nestedColor(f.stage,f.variant,look)
        G.glUniform3f(ballLoc,10000f,0f,10000f)
        shell(f.x,f.y,0f,1f,f.axisZ,f.degrees,color,gridCount(f.variant))
        if(f.phase=="Zoom"){
            val next=NestedCube.pose(7,NestedCube.LEAD_ROLLS,f.local.toDouble(),NestedCube.direction(f.variant,f.stage+1))
            val r=NestedCube.RATIO
            shell(next.x*r,next.y*r,0f,r,next.axisZ,next.degrees,nestedColor(f.stage+1,f.variant,look),gridCount(f.variant))
        }
        G.glBindVertexArray(0);G.glDisable(G.GL_DEPTH_TEST)
    }
    private fun drawCinema(f:CubeFrame,w:Int,h:Int,look:StudioLook){
        val aspect=w.toDouble()/h.coerceAtLeast(1)
        val camera=NestedCinema.camera(f,aspect);val eye=camera.eye;val target=camera.target
        Matrix.setLookAtM(view,0,eye.x.toFloat(),eye.y.toFloat(),eye.z.toFloat(),target.x.toFloat(),target.y.toFloat(),target.z.toFloat(),0f,1f,0f)
        val scale=if(f.phase=="Zoom")NestedCube.zoomScale(f.local) else 1f
        Matrix.perspectiveM(projection,0,43f,aspect.toFloat(),0.06f*scale,200f)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glClearDepthf(1f);G.glClear(G.GL_DEPTH_BUFFER_BIT)
        G.glDisable(G.GL_CULL_FACE);G.glUseProgram(program);G.glBindVertexArray(vao)
        G.glUniformMatrix4fv(vpLoc,1,false,vp,0);G.glUniform3f(eyeLoc,eye.x.toFloat(),eye.y.toFloat(),eye.z.toFloat());G.glUniform1i(styleLoc,look.style)
        G.glUniform3f(ballLoc,10000f,0f,10000f)
        val viewer=f.trackD==-2
        val successor=if(viewer)ViewerCinema.successor(f) else NestedCinema.next(f,f.local.toDouble())
        val active=if(f.phase=="Zoom")successor else NestedCinema.active(f)
        fun contact(){
            val a=active.center
            G.glUniform4f(contactLoc,a.x.toFloat(),a.z.toFloat(),active.size.toFloat(),if(f.phase=="Fitted")0f else 0.42f)
        }
        contact()
        for(k in 4 downTo 1){
            val size=3f.pow(k.toFloat())
            shell(0f,-size/2f,0f,size,1f,0f,nestedColor(f.stage-k,f.variant,look),gridCount(f.variant),detailedBase=true)
        }
        if(f.phase!="Zoom")G.glUniform4f(contactLoc,0f,0f,1f,0f)
        shell(f.x,f.y,f.z,1f,f.axisZ,f.degrees,nestedColor(f.stage,f.variant,look),gridCount(f.variant),f.axisX,true)
        if(viewer||f.phase=="Zoom"){
            G.glUniform4f(contactLoc,0f,0f,1f,0f)
            val a=successor.center
            shell(a.x.toFloat(),a.y.toFloat(),a.z.toFloat(),successor.size.toFloat(),successor.axisZ,successor.angle,nestedColor(f.stage+1,f.variant,look),gridCount(f.variant),successor.axisX,true)
        }
        G.glUniform4f(contactLoc,0f,0f,1f,0f)
        G.glBindVertexArray(0);G.glDisable(G.GL_DEPTH_TEST)
    }
    private fun uploadShape(data:FloatArray):MeshBuffer{
        val names=IntArray(1)
        G.glGenVertexArrays(1,names,0);val a=names[0]
        G.glGenBuffers(1,names,0);val b=names[0]
        try{
            check(a!=0&&b!=0){"Shape mesh allocation failed"}
            val bytes=ByteBuffer.allocateDirect(data.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            bytes.put(data);bytes.flip()
            G.glBindVertexArray(a);G.glBindBuffer(G.GL_ARRAY_BUFFER,b)
            G.glBufferData(G.GL_ARRAY_BUFFER,data.size*4,bytes,G.GL_STATIC_DRAW)
            G.glVertexAttribPointer(0,3,G.GL_FLOAT,false,24,0);G.glEnableVertexAttribArray(0)
            G.glVertexAttribPointer(1,3,G.GL_FLOAT,false,24,12);G.glEnableVertexAttribArray(1)
            check(G.glGetError()==G.GL_NO_ERROR){"Shape mesh upload failed"}
            return MeshBuffer(a,b,data.size/6)
        }catch(e:Exception){if(a!=0)G.glDeleteVertexArrays(1,intArrayOf(a),0);if(b!=0)G.glDeleteBuffers(1,intArrayOf(b),0);throw e}
        finally{G.glBindVertexArray(0);G.glBindBuffer(G.GL_ARRAY_BUFFER,0)}
    }
    private fun dispose(b:MeshBuffer){if(b.vao==0)return;G.glDeleteVertexArrays(1,intArrayOf(b.vao),0);G.glDeleteBuffers(1,intArrayOf(b.vbo),0)}
    private fun buffers(shape:ShapeNesting.Shape,inner:ShapeNesting.Shape,pattern:Int,sector:Int=-1,adaptive:Boolean=false):ShapeBuffers{
        val key=ShellKey(shape,inner,pattern,sector,adaptive)
        shapeBuffers[key]?.let{return it}
        if(shapeBuffers.size>=24){
            val iterator=shapeBuffers.entries.iterator();val old=iterator.next().value
            dispose(old.body);dispose(old.panels);iterator.remove()
        }
        val mesh=if(adaptive||sector>=0||shape!=inner)AdaptiveShellMesh.build(shape,inner,pattern,sector) else ShapeMesh.build(shape,pattern);val body=uploadShape(mesh.body)
        val result=try{ShapeBuffers(body,if(mesh.panels.isEmpty())MeshBuffer(0,0,0)else uploadShape(mesh.panels))}catch(e:Exception){dispose(body);throw e}
        shapeBuffers[key]=result;return result
    }
    private fun shapeModel(b:MeshBuffer,c:Int){
        G.glBindVertexArray(b.vao);G.glUniformMatrix4fv(modelLoc,1,false,model,0)
        G.glUniform3f(colorLoc,Color.red(c)/255f,Color.green(c)/255f,Color.blue(c)/255f)
        G.glDrawArrays(G.GL_TRIANGLES,0,b.vertices)
    }
    private fun drawShape(f:CubeFrame,w:Int,h:Int,look:StudioLook){
        val design=ShapeDesign.decode(f.variant);val v2=f.trackD==ShapeNesting.MOTION_V2
        val fusion=v2&&design.mode==2
        val aspect=w.toDouble()/h.coerceAtLeast(1)
        val cam=if(fusion)ContinuumModes.fusionCamera(f,aspect) else ShapeNesting.camera(f,aspect)
        fun shapeAt(level:Long)=if(v2)ShapeNesting.shapeAt(f.variant,level) else ShapeNesting.shape(f.variant)
        val eye=cam.eye;val target=cam.target
        Matrix.setLookAtM(view,0,eye.x.toFloat(),eye.y.toFloat(),eye.z.toFloat(),target.x.toFloat(),target.y.toFloat(),target.z.toFloat(),0f,1f,0f)
        val scale=if(f.phase=="Zoom")NestedCube.zoomScale(f.local) else 1f
        Matrix.perspectiveM(projection,0,43f,aspect.toFloat(),0.045f*scale,200f)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        G.glEnable(G.GL_DEPTH_TEST);G.glDepthMask(true);G.glClearDepthf(1f);G.glClear(G.GL_DEPTH_BUFFER_BIT);G.glDisable(G.GL_CULL_FACE)
        G.glUseProgram(program);G.glUniform1i(premiumLoc,1)
        G.glUniformMatrix4fv(vpLoc,1,false,vp,0);G.glUniform3f(eyeLoc,eye.x.toFloat(),eye.y.toFloat(),eye.z.toFloat());G.glUniform1i(styleLoc,look.style)
        G.glUniform3f(ballLoc,10000f,0f,10000f)
        val main=NestedCinema.active(f);val next=ShapeNesting.successor(f)
        val active=if(f.phase=="Zoom")next else main
        fun shadow(){
            if(fusion)G.glUniform4f(contactLoc,0f,0f,1f,if(f.phase=="Fitted")0f else 0.28f)
            else G.glUniform4f(contactLoc,active.center.x.toFloat(),active.center.z.toFloat(),active.size.toFloat()*1.10f,if(f.phase=="Fitted")0f else 0.46f)
        }
        fun drawShell(a:NestedCinema.Incoming,level:Long,sector:Int=-1){
            val shape=shapeAt(level);val inner=shapeAt(level+1)
            val c=nestedColor(level,design.preset,look)
            val pattern=design.finishPattern(level)
            val mesh=buffers(shape,inner,pattern,sector,fusion||shape!=inner)
            G.glUniform1i(finishLoc,design.finishMaterial(level))
            Matrix.setIdentityM(model,0);Matrix.translateM(model,0,a.center.x.toFloat(),a.center.y.toFloat(),a.center.z.toFloat())
            if(a.angle!=0f)Matrix.rotateM(model,0,a.angle,a.axisX,0f,a.axisZ)
            Matrix.scaleM(model,0,a.size.toFloat(),a.size.toFloat(),a.size.toFloat())
            G.glUniform1i(detailLoc,if(pattern==2)0 else if(shape==ShapeNesting.Shape.DISC)4 else 6)
            shapeModel(mesh.body,tint(c,Color.BLACK,0.15f))
            G.glUniform1i(detailLoc,0);if(mesh.panels.vertices>0)shapeModel(mesh.panels,c)
        }
        fun stationary(level:Long,size:Double,lift:Double=0.0)=NestedCinema.Incoming(
            NestedCinema.V(0.0,(-shapeAt(level).height/2+lift)*size,0.0),0f,1f,0f,size)
        shadow()
        for(k in 4 downTo 1){
            val size=3.0.pow(k);val level=f.stage-k
            drawShell(stationary(level,size),level)
        }
        if(f.phase!="Zoom")G.glUniform4f(contactLoc,0f,0f,1f,0f)
        if(fusion){
            for(part in 0..3)drawShell(stationary(f.stage,1.0,ContinuumModes.fusionLift(f,part)),f.stage,part)
            if(f.phase=="Zoom"){
                G.glUniform4f(contactLoc,0f,0f,1f,0f)
                val hNext=shapeAt(f.stage+1).height
                val q=NestedCube.smooth(f.local.toDouble())
                val lift=hNext*(2.4+4.0*(1-q))
                for(part in 0..3)drawShell(stationary(f.stage+1,NestedCube.RATIO.toDouble(),lift),f.stage+1,part)
            }
        }else{
            drawShell(main,f.stage)
            G.glUniform4f(contactLoc,0f,0f,1f,0f);drawShell(next,f.stage+1)
        }
        G.glUniform1i(premiumLoc,0);G.glUniform1i(finishLoc,0);G.glBindVertexArray(0);G.glDisable(G.GL_DEPTH_TEST)
    }
    private fun gridCount(variant:Int)=when(variant){0->3;1->4;2->2;3->3;else->5}
    private fun nestedColor(level:Long,variant:Int,look:StudioLook):Int{
        val a=FloatArray(3);val b=FloatArray(3);Color.colorToHSV(look.first,a);Color.colorToHSV(look.second,b)
        val i=Math.floorMod(level,12L).toInt()
        val h=(a[0]+i*137.50776f+variant*17f)%360f
        val s=if(variant==3)0.43f else (0.48f+0.24f*(a[1]+b[1])/2f)
        val v=if(variant==3)0.96f else 0.86f+0.10f*b[2]
        return tint(Color.HSVToColor(floatArrayOf(h,s,v)),look.background,0.08f)
    }
    /** A physical shell: solid lower base and eight top blocks, absent center.
     * Hole width and depth = size/3. The next shell fits without intersecting it. */
    private fun shell(x:Float,y:Float,z:Float,size:Float,axisZ:Float,angle:Float,c:Int,detail:Int,axisX:Float=0f,detailedBase:Boolean=false){
        Matrix.setIdentityM(shellRoot,0);Matrix.translateM(shellRoot,0,x,y,z)
        if(angle!=0f)Matrix.rotateM(shellRoot,0,angle,axisX,0f,axisZ)
        Matrix.scaleM(shellRoot,0,size,size,size)
        G.glUniform1i(detailLoc,if(detailedBase)detail else 0)
        shellBox(0f,-1f/6f,0f,0.998f,2f/3f,0.998f,tint(c,Color.BLACK,0.18f))
        G.glUniform1i(detailLoc,detail)
        val q=1f/3f
        for(a in -1..1)for(b in -1..1){
            if(a==0&&b==0)continue
            // Tiny bevel seams are intentional; the center remains a true deep cavity.
            shellBox(a*q,q,b*q,q*0.995f,q,q*0.995f,c)
        }
    }
    private fun shellBox(x:Float,y:Float,z:Float,sx:Float,sy:Float,sz:Float,c:Int){
        System.arraycopy(shellRoot,0,model,0,16);Matrix.translateM(model,0,x,y,z);Matrix.scaleM(model,0,sx,sy,sz);drawModel(c)
    }
    private fun box(x:Float,y:Float,z:Float,sx:Float,sy:Float,sz:Float,c:Int){
        Matrix.setIdentityM(model,0);Matrix.translateM(model,0,x,y,z);Matrix.scaleM(model,0,sx,sy,sz);drawModel(c)
    }
    private fun drawModel(c:Int){G.glUniformMatrix4fv(modelLoc,1,false,model,0);G.glUniform3f(colorLoc,Color.red(c)/255f,Color.green(c)/255f,Color.blue(c)/255f);G.glDrawArrays(G.GL_TRIANGLES,0,324)}
    private fun tint(a:Int,b:Int,t:Float):Int=Color.rgb((Color.red(a)*(1-t)+Color.red(b)*t).toInt(),(Color.green(a)*(1-t)+Color.green(b)*t).toInt(),(Color.blue(a)*(1-t)+Color.blue(b)*t).toInt())
    private fun shader(type:Int,source:String):Int{val s=G.glCreateShader(type);G.glShaderSource(s,source);G.glCompileShader(s);val n=IntArray(1);G.glGetShaderiv(s,G.GL_COMPILE_STATUS,n,0);if(n[0]==0){val log=G.glGetShaderInfoLog(s);G.glDeleteShader(s);error(log)};return s}
    override fun close(){for(b in shapeBuffers.values){dispose(b.body);dispose(b.panels)};shapeBuffers.clear();if(vbo!=0)G.glDeleteBuffers(1,intArrayOf(vbo),0);if(vao!=0)G.glDeleteVertexArrays(1,intArrayOf(vao),0);if(program!=0)G.glDeleteProgram(program);vbo=0;vao=0;program=0}
}
