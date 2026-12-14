package com.techwadh.store

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES30 as G
import android.opengl.GLUtils
import com.techwadh.engine.OdysseyFrame
import com.techwadh.engine.OdysseyScale
import com.techwadh.engine.OdysseyDesign
import kotlin.math.*

/** Analytic native 3D studio. Real implicit cut-plane intersections, bounded
 * ray steps and a separate numeric/educational overlay shared with export. */
class OdysseyPainter:AutoCloseable{
    private var program=0;private var textProgram=0;private var vao=0;private var texture=0
    private val locations=HashMap<String,Int>()
    private var bitmap:Bitmap?=null;private var key=""
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val font=Typeface.create("sans-serif-medium",Typeface.NORMAL)
    private fun shader(type:Int,src:String):Int{
        val id=G.glCreateShader(type);G.glShaderSource(id,src);G.glCompileShader(id)
        val ok=IntArray(1);G.glGetShaderiv(id,G.GL_COMPILE_STATUS,ok,0)
        if(ok[0]==0){val log=G.glGetShaderInfoLog(id);G.glDeleteShader(id);error(log)}
        return id
    }
    private fun link(v:String,f:String):Int{
        val vs=shader(G.GL_VERTEX_SHADER,v);val fs=try{shader(G.GL_FRAGMENT_SHADER,f)}catch(e:Exception){G.glDeleteShader(vs);throw e}
        val p=G.glCreateProgram();G.glAttachShader(p,vs);G.glAttachShader(p,fs);G.glLinkProgram(p);G.glDeleteShader(vs);G.glDeleteShader(fs)
        val ok=IntArray(1);G.glGetProgramiv(p,G.GL_LINK_STATUS,ok,0)
        if(ok[0]==0){val log=G.glGetProgramInfoLog(p);G.glDeleteProgram(p);error(log)}
        return p
    }
    fun initialize(){
        program=link(VERTEX,FRAGMENT);textProgram=link(VERTEX,TEXT_FRAGMENT)
        for(n in listOf("uAspect","uTime","uPhase","uCut","uStage","uShape","uAnatomy","uRadii","uPeel","uFlesh","uAccent","uBounds","uCenter","uNorm","uAxis","uKeep","uSplit","uCamera","uTool","uCompare","uRatio","uTheme","uEffects","uBackground","uStyle"))locations[n]=G.glGetUniformLocation(program,n)
        val a=IntArray(1);G.glGenVertexArrays(1,a,0);vao=a[0];G.glGenTextures(1,a,0);texture=a[0];check(vao!=0&&texture!=0)
        G.glBindTexture(G.GL_TEXTURE_2D,texture)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE);G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
    }
    private fun i(n:String,v:Int)=G.glUniform1i(locations.getValue(n),v)
    private fun f(n:String,v:Double)=G.glUniform1f(locations.getValue(n),v.toFloat())
    private fun v(n:String,a:Double,b:Double,c:Double)=G.glUniform3f(locations.getValue(n),a.toFloat(),b.toFloat(),c.toFloat())
    private fun rgb(n:String,c:Int)=v(n,Color.red(c)/255.0,Color.green(c)/255.0,Color.blue(c)/255.0)
    fun draw(frame:OdysseyFrame,w:Int,h:Int,look:StudioLook){
        val d=frame.design;val fruit=d.spec
        val base=if(frame.direction<0)max(0,frame.cuts-1) else frame.cuts
        val phase=if(frame.direction<0)1-frame.phase else if(frame.direction==0)0.0 else frame.phase
        val stage=OdysseyScale.stage(d.logSize(base))
        val factor=OdysseyDesign.factors[d.division]
        // Initial fruit retains the region adjacent to its central cross-section.
        // Later stages use a representative volume, with the same axis cycle.
        val rad=doubleArrayOf(fruit.x,fruit.y,fruit.z)
        val lo=DoubleArray(3){if(stage==0)-rad[it] else -.8};val hi=DoubleArray(3){if(stage==0)rad[it] else .8}
        val n=if(stage==0)base else base%3
        for(j in 0 until n){
            val a=j%3;val span=(hi[a]-lo[a])/(if(stage==0&&j<3)2.0 else factor)
            if(j<3)hi[a]=lo[a]+span else lo[a]=hi[a]-span
        }
        val c=DoubleArray(3){(hi[it]+lo[it])*.5};val half=DoubleArray(3){(hi[it]-lo[it])*.5}
        val norm=half.maxOrNull()!!.coerceAtLeast(1e-6)
        val axis=base%3;val keep=if(base<3||stage!=0) -1 else 1
        val visualFactor=if(stage==0&&base<3)2.0 else factor
        val split=keep*(1.0-2.0/visualFactor)*half[axis]/norm
        val cmp=if(d.compare==1)OdysseyScale.benchmark(frame.logSize)else null
        val ratio=if(cmp==null)0.0 else 10.0.pow(log10(cmp.meters)-frame.logSize)
        G.glDisable(G.GL_DEPTH_TEST);G.glDisable(G.GL_CULL_FACE);G.glDisable(G.GL_BLEND)
        G.glUseProgram(program);G.glBindVertexArray(vao)
        f("uAspect",w.toDouble()/h.coerceAtLeast(1));f("uTime",frame.seconds);f("uPhase",phase);i("uCut",base);i("uStage",stage)
        i("uShape",fruit.shape);i("uAnatomy",fruit.anatomy);v("uRadii",fruit.x,fruit.y,fruit.z)
        rgb("uPeel",fruit.peel);rgb("uFlesh",fruit.flesh);rgb("uAccent",fruit.accent)
        v("uBounds",half[0]/norm,half[1]/norm,half[2]/norm);v("uCenter",c[0],c[1],c[2]);f("uNorm",norm)
        i("uAxis",axis);i("uKeep",keep);f("uSplit",split);i("uCamera",d.camera);i("uTool",d.tool)
        i("uCompare",cmp?.kind?:-1);f("uRatio",ratio.coerceIn(.30,1.25));i("uTheme",d.theme);i("uEffects",d.effects);rgb("uBackground",look.background);i("uStyle",look.style)
        G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4);G.glBindVertexArray(0)
        hud(frame,w,h,cmp?.label,ratio)
    }
    private fun hud(f:OdysseyFrame,w:Int,h:Int,comparison:String?,ratio:Double){
        val bw=min(720,w.coerceAtLeast(1));val bh=(bw.toDouble()*h/w.coerceAtLeast(1)).roundToInt().coerceIn(1,1600)
        val fresh=bitmap?.width!=bw||bitmap?.height!=bh
        if(fresh){bitmap?.recycle();bitmap=Bitmap.createBitmap(bw,bh,Bitmap.Config.ARGB_8888);key=""}
        val b=checkNotNull(bitmap);val d=f.design
        val token="${f.variant}:${f.cuts}:${f.finished}:$w:$h"
        G.glActiveTexture(G.GL_TEXTURE0);G.glBindTexture(G.GL_TEXTURE_2D,texture)
        if(token!=key){
            key=token;b.eraseColor(Color.TRANSPARENT);val c=Canvas(b);val s=min(bw/480f,bh/600f)
            c.scale(s,s);val W=bw/s;val H=bh/s
            val dark=d.theme!=0||f.stage>=5;val ink=if(dark)0xffeef6ff.toInt() else 0xff23352d.toInt()
            val amber=if(dark)0xffffcc80.toInt() else 0xffa85e18.toInt()
            fun text(t:String,x:Float,y:Float,size:Float,col:Int=ink){paint.typeface=font;paint.textAlign=Paint.Align.CENTER;paint.textSize=size;paint.color=col;paint.style=Paint.Style.FILL;c.drawText(t,x,y,paint)}
            text(f.cuts.toString(),W*.5f,H*.105f,44f)
            text("CUTS  /  "+d.goal,W*.5f,H*.132f,13f,amber)
            text(if(f.finished)if(d.mode==3)"Original scale restored" else "Target scale reached" else d.spec.name+" · scale journey",W*.5f,H*.172f,16f)
            text(OdysseyScale.label(d,f.stage),W*.5f,H*.795f,23f)
            text(OdysseyScale.format(f.logSize),W*.5f,H*.837f,25f,amber)
            if(comparison!=null){
                text(comparison+" · "+String.format(java.util.Locale.US,"%.2g×",ratio),W*.5f,H*.885f,14f)
                if(ratio<.30||ratio>1.25)text("Comparison display size bounded",W*.5f,H*.911f,11f)
            }
            text(if(f.stage>=5)"Scientific illustration · not literal cutting" else "Equivalent volume length · illustrative geometry",W*.5f,H*.955f,11f)
            if(fresh)GLUtils.texImage2D(G.GL_TEXTURE_2D,0,b,0)else GLUtils.texSubImage2D(G.GL_TEXTURE_2D,0,0,0,b)
        }
        G.glUseProgram(textProgram);G.glUniform1i(G.glGetUniformLocation(textProgram,"uImage"),0)
        G.glBindVertexArray(vao);G.glEnable(G.GL_BLEND);G.glBlendFunc(G.GL_ONE,G.GL_ONE_MINUS_SRC_ALPHA);G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4);G.glDisable(G.GL_BLEND);G.glBindVertexArray(0)
    }
    override fun close(){if(texture!=0)G.glDeleteTextures(1,intArrayOf(texture),0);if(vao!=0)G.glDeleteVertexArrays(1,intArrayOf(vao),0);if(program!=0)G.glDeleteProgram(program);if(textProgram!=0)G.glDeleteProgram(textProgram);texture=0;vao=0;program=0;textProgram=0;bitmap?.recycle();bitmap=null;key=""}
    companion object{
        private val VERTEX="""
            #version 300 es
            out vec2 uv;
            void main(){vec2 p=vec2(float(gl_VertexID&1),float((gl_VertexID>>1)&1));uv=p;gl_Position=vec4(p*2.-1.,0.,1.);}
        """.trimIndent()
        private val FRAGMENT="""
            #version 300 es
            precision highp float;
            precision highp int;
            in vec2 uv;out vec4 frag;
            uniform float uAspect,uTime,uPhase,uNorm,uSplit,uRatio;
            uniform int uCut,uStage,uShape,uAnatomy,uAxis,uKeep,uCamera,uTool,uCompare,uTheme,uEffects,uStyle;
            uniform vec3 uRadii,uPeel,uFlesh,uAccent,uBounds,uCenter,uBackground;
            float box(vec3 p,vec3 b){vec3 q=abs(p)-b;return length(max(q,0.))+min(max(q.x,max(q.y,q.z)),0.);}
            float ball(vec3 p,float r){return length(p)-r;}
            float capsule(vec3 p,vec3 a,vec3 b,float r){vec3 q=p-a,v=b-a;return length(q-v*clamp(dot(q,v)/dot(v,v),0.,1.))-r;}
            float hash(vec3 p){return fract(sin(dot(p,vec3(127.1,311.7,74.7)))*43758.5453);}
            float axis(vec3 p){return uAxis==0?p.x:uAxis==1?p.y:p.z;}
            vec3 av(){return uAxis==0?vec3(1,0,0):uAxis==1?vec3(0,1,0):vec3(0,0,1);}
            float fruit(vec3 p){
                vec3 q=p/uRadii;
                float y=q.y;float az=atan(q.z,q.x);
                if(uShape==1){q.xz/=max(.64,1.+.12*y-.19*pow(abs(y),6.));}
                if(uShape==2){q.x-=.60*(y*y-.38);q.z*=1.1;}
                if(uShape==3){q.x+=.14*y;q.xz/=max(.64,1.+.14*y);}
                if(uShape==4){q.xz*=.94+.055*sin(az*12.+y*15.);q.y*=.98;}
                if(uShape==5){q.xz/=max(.32,.78+.32*y);}
                if(uShape==6){q.xz/=max(.32,.95-.38*y);}
                if(uShape==7){q.xz/=max(.50,1.-.24*pow(abs(y),3.));}
                if(uShape==8){q.xz*=1.+.035*cos(az*6.);}
                if(uShape==9){q.xz*=1.+.12*pow(max(0.,sin(az*7.+y*9.)),4.);}
                if(uShape==10){q.xz*=1.+.035*sin(az*3.);}
                return (length(q)-1.)*min(uRadii.x,min(uRadii.y,uRadii.z))*.62;
            }
            float parent(vec3 p){
                float b=box(p,uBounds);
                if(uStage==0)return max(b,fruit(p*uNorm+uCenter)/uNorm);
                if(uStage<5)return b;
                // A cage marks the selected volume; contents are pedagogical
                // models, not mechanically severable microscopic objects.
                vec3 q=abs(p)-uBounds;
                float cage=min(box(vec3(q.x,q.y,p.z),vec3(.025,.025,uBounds.z)),min(box(vec3(q.x,p.y,q.z),vec3(.025,uBounds.y,.025)),box(vec3(p.x,q.y,q.z),vec3(uBounds.x,.025,.025))));
                float inner=10.;
                if(uStage==5){
                    vec3 cell=mod(p+.23,.46)-.23;
                    inner=min(ball(cell,.10),min(capsule(cell,vec3(-.23,0,0),vec3(.23,0,0),.035),capsule(cell,vec3(0,-.23,0),vec3(0,.23,0),.035)));
                    inner=max(inner,box(p,uBounds*.92));
                }else if(uStage==6){inner=ball(p,.49+.045*sin(p.x*13.)*sin(p.z*15.));}
                else if(uStage==7){inner=ball(p,.045);}
                else if(uStage==8){
                    for(int j=0;j<7;j++){float a=float(j)*2.39996;vec3 pos=vec3(cos(a)*.29,sin(a*1.7)*.29,sin(a)*.29);inner=min(inner,ball(p-pos,.255));}
                }else if(uStage==9){
                    for(int j=0;j<3;j++){float a=float(j)*2.0944;inner=min(inner,ball(p-vec3(cos(a)*.33,.08*sin(a+uTime),sin(a)*.33),.23));}
                    inner=min(inner,capsule(p,vec3(-.16,0,.286),vec3(.33,0,0),.065));
                }else if(uStage==10){inner=ball(p,.23+.07*sin(p.y*12.+uTime)*sin(p.x*15.));}
                else {vec3 cell=mod(p+.20,.40)-.20;inner=abs(length(cell)-(.11+.025*sin(uTime*2.+hash(floor((p+.20)/.40))*6.)))-.018;inner=max(inner,box(p,uBounds*.90));}
                return min(cage,inner);
            }
            float comp(vec3 p){
                if(uCompare<0)return 100.;
                p=(p-vec3(1.45,-.05,.12))/max(.3,uRatio);
                float d=0.;
                if(uCompare==0)d=capsule(p,vec3(-.35,-.65,0),vec3(.35,.65,0),.16);
                else if(uCompare==1){d=length(vec2(length(p.xz)-.32,p.y*2.5))-.18;}
                else if(uCompare==2)d=capsule(p,vec3(-.35,0,0),vec3(.35,0,0),.25);
                else if(uCompare==3){d=ball(p,.36);for(int j=0;j<8;j++){float a=float(j)*.7854;vec3 z=vec3(cos(a)*.41,.16*sin(a*2.),sin(a)*.41);d=min(d,ball(p-z,.09));}}
                else if(uCompare==4){vec3 q=p;float a=p.y*8.;d=min(length(q.xz-vec2(cos(a),sin(a))*.21)-.055,length(q.xz+vec2(cos(a),sin(a))*.21)-.055);d=max(d,abs(p.y)-.65);}
                else d=ball(p,.42);
                return d*max(.3,uRatio);
            }
            float separation(){return smoothstep(.44,.86,uPhase);}
            float magnification(){
                float childHalf=abs(float(uKeep)*axis(uBounds)-uSplit)*.5;
                vec3 child=uBounds-av()*(axis(uBounds)-childHalf);
                return mix(1.,1./max(.08,max(child.x,max(child.y,child.z))),smoothstep(.67,1.,uPhase));
            }
            vec3 retained(vec3 q){
                float shift=(uSplit+float(uKeep)*axis(uBounds))*.5;
                return q/magnification()+av()*shift*smoothstep(.44,1.,uPhase);
            }
            vec3 discarded(vec3 q){
                float sep=separation();
                return q+av()*float(uKeep)*(sep*.7+2.1*smoothstep(.75,1.,uPhase))+vec3(0,sep*sep*.55,0);
            }
            vec2 world(vec3 p){
                vec3 q=p-vec3(-.27,.04,0);
                float sep=separation();
                float zoom=magnification();
                vec3 a=retained(q);
                vec3 b=discarded(q);
                float da=parent(a)*zoom;float db=parent(b);
                if(uPhase>.43){
                    da=max(da,(-float(uKeep)*(axis(a)-uSplit))*zoom);
                    db=max(db,float(uKeep)*(axis(b)-uSplit));
                }else db=100.;
                vec2 hit=da<db?vec2(da,1.):vec2(db,2.);
                if(uPhase>.03&&uPhase<.71&&uTool<2){
                    vec3 blade=q-av()*uSplit;
                    float sw=smoothstep(.03,.40,uPhase)-smoothstep(.43,.70,uPhase);
                    blade.y+=1.65*(1.-sw);
                    vec3 size=uAxis==0?vec3(.025,.64,1.05):uAxis==1?vec3(1.04,.025,.48):vec3(1.04,.64,.025);
                    float dd=box(blade,size);if(dd<hit.x)hit=vec2(dd,3.);
                    if(uTool==0){vec3 side=uAxis==0?vec3(0,0,1):vec3(1,0,0);float handle=capsule(blade,side*.83,side*1.55,.10);if(handle<hit.x)hit=vec2(handle,7.);}
                }
                if(uCut==0&&uStage==0&&uPhase<.44){
                    float stem=100.;
                    vec3 top=vec3(0,uBounds.y*.86,0);
                    if(uShape==4){for(int j=0;j<5;j++){float a=float(j)*1.2566;vec3 tip=top+vec3(cos(a)*.40,.51+.12*sin(a*2.),sin(a)*.40);stem=min(stem,capsule(q,top,tip,.075));}}
                    else if(uShape==5||uShape==8){for(int j=0;j<5;j++){float a=float(j)*1.2566;stem=min(stem,capsule(q,top,top+vec3(cos(a)*.32,.08,sin(a)*.32),.045));}}
                    else if(uShape==1||uShape==6||uShape==2){stem=capsule(q,top,top+vec3(.09,.25,-.03),.055);}
                    if(stem<hit.x)hit=vec2(stem,6.);
                }
                float cc=comp(p);if(cc<hit.x)hit=vec2(cc,4.);
                if(uEffects==1&&uPhase>.43&&uPhase<.86&&uStage<5){
                    for(int j=0;j<5;j++){float k=float(j);vec3 o=vec3(sin(k*2.4)*sep*1.1,sep*(.7+k*.08)-sep*sep*.65,cos(k*2.4)*sep*.6);float z=ball(q-o,.025+.013*hash(vec3(k)));if(z<hit.x)hit=vec2(z,5.);}
                }
                return hit;
            }
            vec3 normalAt(vec3 p){vec2 e=vec2(.003,0);return normalize(vec3(world(p+e.xyy).x-world(p-e.xyy).x,world(p+e.yxy).x-world(p-e.yxy).x,world(p+e.yyx).x-world(p-e.yyx).x));}
            vec3 material(vec3 p,vec3 n,float id){
                if(id==3.)return uTool==1?vec3(.24,.85,1.):vec3(.78,.83,.88);
                if(id==4.){if(uCompare==0)return vec3(.23,.12,.06);if(uCompare==1)return vec3(.77,.055,.08);if(uCompare==2)return vec3(.16,.68,.26);if(uCompare==3)return vec3(.48,.23,.81);return vec3(.40,.72,.92);}
                if(id==5.)return uFlesh;
                if(id==6.)return uShape==4||uShape==5?vec3(.18,.42,.12):vec3(.37,.22,.09);
                if(id==7.)return vec3(.19,.10,.06);
                vec3 q=p-vec3(-.27,.04,0);
                q=id==1.?retained(q):discarded(q);
                vec3 m=q*uNorm+uCenter;
                float noise=hash(floor(m*140.));float wave=sin(m.x*34.)*sin(m.y*31.)*sin(m.z*37.);
                if(uStage==0){
                    float skin=fruit(m);float radius=length(m/uRadii);
                    bool exterior=skin>-.012;
                    if(exterior||radius>.94&&skin>-.014){
                        vec3 c=uPeel*(.77+.23*noise);
                        if(uAnatomy==3)c*=.68+.32*sin(m.x*26.+sin(m.y*11.)*2.);
                        if(uShape==4)c*=.68+.32*abs(sin(m.y*25.+atan(m.z,m.x)*7.));
                        if(uShape==5)c=mix(c,uAccent,smoothstep(.94,.99,noise)*.8);
                        return c;
                    }
                    vec3 flesh=uFlesh*(.9+.10*wave);
                    if(uAnatomy==0){float a=atan(m.y,m.z);float seam=pow(abs(cos(a*5.)),28.);flesh=mix(flesh,uAccent,max(seam,1.-smoothstep(.03,.09,length(m.yz))));}
                    if(uAnatomy==1||uAnatomy==4){float pit=length(m*vec3(1.8,1.2,1.8));flesh=mix(flesh,uAccent,1.-smoothstep(uAnatomy==4?.36:.19,uAnatomy==4?.40:.24,pit));}
                    if(uAnatomy==2)flesh=mix(flesh,uAccent,pow(max(0.,cos(atan(m.z,m.x)*3.)),20.)*.4);
                    if(uAnatomy==3||uAnatomy==9||uAnatomy==10){float k=hash(floor(m*vec3(15.,11.,15.)));flesh=mix(flesh,uAccent,smoothstep(.90,.97,k)*(1.-smoothstep(.15,.47,length(fract(m*vec3(15.,11.,15.))-.5))));}
                    if(uAnatomy==5)flesh*=.84+.16*sin(m.y*70.);
                    if(uAnatomy==7){float ring=abs(length(m.xz)-.43);flesh=mix(flesh,uAccent,(1.-smoothstep(.025,.08,ring))*pow(abs(sin(atan(m.z,m.x)*20.)),12.));}
                    if(uAnatomy==8)flesh=mix(flesh,uAccent,pow(abs(sin(m.x*26.)*sin(m.y*26.)*sin(m.z*26.)),9.)*.6);
                    if(uAnatomy==11)flesh=mix(flesh,uAccent,smoothstep(.73,.88,radius));
                    return flesh;
                }
                if(uStage==1)return uFlesh*(.88+.12*sin(q.x*22.+sin(q.y*9.)));
                if(uStage==2){vec3 t=abs(sin(q*13.+sin(q.zxy*7.)*1.6));float edge=pow(max(t.x,max(t.y,t.z)),18.);return mix(uFlesh,vec3(.98,.89,.66),edge);}
                if(uStage==3)return mix(vec3(.75,.59,.35),vec3(.99,.90,.68),.5+.5*sin(q.y*65.));
                if(uStage==4)return mix(vec3(.69,.58,.37),vec3(.96,.88,.70),.5+.5*sin(q.x*45.+sin(q.z*10.)));
                if(uStage==5)return mix(vec3(.19,.46,.81),vec3(.91,.52,.21),step(.5,hash(floor((q+.23)/.46))));
                if(uStage==6)return vec3(.19,.48,.91);
                if(uStage==7)return vec3(.55,.75,1.);
                if(uStage==8)return mix(vec3(.83,.27,.22),vec3(.49,.57,.72),step(.45,hash(floor(q*3.))));
                if(uStage==9)return vec3(.47+.28*sin(q.x*6.),.42+.3*sin(q.z*6.),.83);
                if(uStage==10)return vec3(.56,.29,.86);
                return vec3(.20,.82,.74);
            }
            void main(){
                bool dark=uTheme==1||uStage>=5;
                vec3 bg=dark?vec3(.035,.060,.11):vec3(.77,.82,.75);
                if(uTheme==2)bg=mix(uBackground,bg,.25);
                vec3 floorColor=dark?vec3(.10,.13,.19):vec3(.87,.87,.83);
                if(uTheme==2)floorColor=mix(uBackground,vec3(.73),.35);
                float angle=uCamera==1?uTime*.23+.62:uCamera==3?0.:.62+float(uCut%3)*.14;
                vec3 forward=normalize(vec3(sin(angle),.38,cos(angle)));
                vec3 right=normalize(cross(vec3(0,1,0),forward));vec3 up=cross(forward,right);
                float span=uCamera==2?2.05:2.58;vec2 s=(uv-.5)*2.;
                vec3 ro=forward*5.+right*s.x*span*max(uAspect,.55)+up*s.y*span;
                vec3 rd=-forward;float floorT=(-uBounds.y-.025-ro.y)/rd.y;
                vec3 color=bg*(.88+.12*uv.y);float limit=9.;
                if(floorT>0.){
                    vec3 fp=ro+rd*floorT;limit=min(limit,floorT);
                    float shadow=exp(-dot((fp.xz-vec2(.12,-.20))*vec2(1.0,1.5),(fp.xz-vec2(.12,-.20))*vec2(1.0,1.5))*1.6);
                    float grid=pow(abs(sin(fp.x*3.1416)*sin(fp.z*3.1416)),.08);
                    color=floorColor*(.93+.06*grid)*(1.-.35*shadow);
                    color=mix(bg,color,1.-smoothstep(5.,12.,length(fp.xz)));
                }
                // Skip rays outside the bounded scene sphere; conservative
                // distance stepping only in the visible object region.
                float b=dot(ro,rd);float disc=b*b-dot(ro,ro)+9.;
                if(disc>=0.){
                    float t=max(0.,-b-sqrt(disc));float end=min(limit,-b+sqrt(disc));vec2 hit=vec2(1.,0.);
                    for(int j=0;j<72;j++){if(t>end)break;hit=world(ro+rd*t);if(hit.x<.0035)break;t+=max(.002,hit.x*.78);}
                    if(t<=end&&hit.x<.0035){
                        vec3 p=ro+rd*t;vec3 n=normalAt(p);vec3 c=material(p,n,hit.y);
                        vec3 light=normalize(vec3(-.6,1.,.45));float dif=max(0.,dot(n,light));float spec=pow(max(0.,dot(n,normalize(light-rd))),uStyle==1?12.:42.);
                        color=c*(.37+.63*dif)+vec3(.28)*spec;
                        if(uStage>=5&&hit.y<3.)color+=c*.28;
                        if(uTool==1&&hit.y==3.)color+=vec3(.18,.52,.7);
                    }
                }
                color*=1.-.10*dot(s,s);frag=vec4(clamp(color,0.,1.),1.);
            }
        """.trimIndent()
        private val TEXT_FRAGMENT="""
            #version 300 es
            precision mediump float;
            in vec2 uv;uniform sampler2D uImage;out vec4 frag;
            void main(){frag=texture(uImage,vec2(uv.x,1.-uv.y));}
        """.trimIndent()
    }
}
