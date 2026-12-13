package com.techwadh.store
import android.opengl.GLES30 as G
import com.techwadh.engine.StackFrame
import kotlin.math.*

/** Original procedural landscape, behind the depth-tested game. No network,
 * photos or reference assets. Independent palette from tower materials. */
class StackScenery:AutoCloseable{
    private var program=0;private var vao=0
    private var fbo=0;private var texture=0;private var tw=0;private var th=0
    private var lastMode=-1;private var lastTime=-1;private var lastHeight=-1
    private var lastAspect=0f
    private var aspect=-1;private var time=-1;private var height=-1;private var theme=-1
    private fun shader(kind:Int,src:String):Int{
        val s=G.glCreateShader(kind);G.glShaderSource(s,src);G.glCompileShader(s)
        val n=IntArray(1);G.glGetShaderiv(s,G.GL_COMPILE_STATUS,n,0)
        if(n[0]==0){val log=G.glGetShaderInfoLog(s);G.glDeleteShader(s);error(log)};return s
    }
    fun initialize(){
        val v=shader(G.GL_VERTEX_SHADER,VERTEX)
        val f=try{shader(G.GL_FRAGMENT_SHADER,FRAGMENT)}catch(e:Exception){G.glDeleteShader(v);throw e}
        program=G.glCreateProgram();G.glAttachShader(program,v);G.glAttachShader(program,f);G.glLinkProgram(program);G.glDeleteShader(v);G.glDeleteShader(f)
        val n=IntArray(1);G.glGetProgramiv(program,G.GL_LINK_STATUS,n,0);check(n[0]!=0){G.glGetProgramInfoLog(program)}
        G.glGenVertexArrays(1,n,0);vao=n[0];check(vao!=0)
        aspect=G.glGetUniformLocation(program,"uAspect");time=G.glGetUniformLocation(program,"uTime")
        height=G.glGetUniformLocation(program,"uHeight");theme=G.glGetUniformLocation(program,"uTheme")
    }
    private fun releaseTarget(){
        if(fbo!=0)G.glDeleteFramebuffers(1,intArrayOf(fbo),0)
        if(texture!=0)G.glDeleteTextures(1,intArrayOf(texture),0)
        fbo=0;texture=0;tw=0;th=0;lastMode=-1
    }
    private fun target(w:Int,h:Int){
        if(fbo!=0&&tw==w&&th==h)return
        releaseTarget()
        val n=IntArray(1)
        G.glGenTextures(1,n,0);texture=n[0];check(texture!=0)
        G.glActiveTexture(G.GL_TEXTURE0);G.glBindTexture(G.GL_TEXTURE_2D,texture)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
        G.glTexImage2D(G.GL_TEXTURE_2D,0,G.GL_RGBA8,w,h,0,G.GL_RGBA,G.GL_UNSIGNED_BYTE,null)
        G.glGenFramebuffers(1,n,0);fbo=n[0];check(fbo!=0)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER,fbo)
        G.glFramebufferTexture2D(G.GL_FRAMEBUFFER,G.GL_COLOR_ATTACHMENT0,G.GL_TEXTURE_2D,texture,0)
        check(G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER)==G.GL_FRAMEBUFFER_COMPLETE)
        tw=w;th=h
    }
    fun draw(f:StackFrame,w:Int,h:Int,mode:Int){
        if(mode==0)return
        val selected=if(mode==8)1+(f.level-1)%7 else mode.coerceIn(1,7)
        val bound=IntArray(1);G.glGetIntegerv(G.GL_FRAMEBUFFER_BINDING,bound,0)
        val scale=min(1.0,sqrt(420.0*746/(w.toDouble()*h.coerceAtLeast(1))))
        val rw=(w*scale).roundToInt().coerceAtLeast(1);val rh=(h*scale).roundToInt().coerceAtLeast(1)
        val ratio=w.toFloat()/h.coerceAtLeast(1)
        val rise=(f.camera/(f.total*.29)).toFloat().coerceIn(0f,1f)
        val stamp=(f.time*2).toInt();val heightStamp=(rise*32).toInt()
        target(rw,rh)
        G.glDisable(G.GL_DEPTH_TEST);G.glDisable(G.GL_BLEND)
        if(selected!=lastMode||stamp!=lastTime||heightStamp!=lastHeight||ratio!=lastAspect){
            G.glBindFramebuffer(G.GL_FRAMEBUFFER,fbo);G.glViewport(0,0,rw,rh)
            G.glUseProgram(program);G.glBindVertexArray(vao)
            G.glUniform1f(aspect,ratio);G.glUniform1f(time,stamp*.5f)
            G.glUniform1f(height,heightStamp/32f);G.glUniform1i(theme,selected)
            G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4);G.glBindVertexArray(0)
            lastMode=selected;lastTime=stamp;lastHeight=heightStamp;lastAspect=ratio
        }
        G.glBindFramebuffer(G.GL_READ_FRAMEBUFFER,fbo);G.glBindFramebuffer(G.GL_DRAW_FRAMEBUFFER,bound[0])
        G.glBlitFramebuffer(0,0,rw,rh,0,0,w,h,G.GL_COLOR_BUFFER_BIT,G.GL_LINEAR)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER,bound[0]);G.glViewport(0,0,w,h)
        G.glBindTexture(G.GL_TEXTURE_2D,0)
    }
    override fun close(){releaseTarget();if(vao!=0)G.glDeleteVertexArrays(1,intArrayOf(vao),0);if(program!=0)G.glDeleteProgram(program);vao=0;program=0}
    companion object{
        val names=listOf("Solid studio","Alpine valley","Sunset canyon","Moonlit highlands","Tropical coastline","Neon metropolis","Desert dunes","Orbital horizon","World tour · changes each level")
        private val VERTEX="""
            #version 300 es
            precision highp float;
            precision highp int;
            out vec2 vUv;
            void main(){vUv=vec2(float(gl_VertexID&1),float((gl_VertexID>>1)&1));gl_Position=vec4(vUv*2.0-1.0,0.0,1.0);}
        """.trimIndent()
        private val FRAGMENT="""
            #version 300 es
            precision highp float;
            precision highp int;
            in vec2 vUv;
            uniform float uAspect,uTime,uHeight;
            uniform int uTheme;
            out vec4 frag;
            float hash(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}
            float noise(vec2 p){
                vec2 i=floor(p),f=fract(p);f=f*f*(3.0-2.0*f);
                return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.0),f.x),f.y);
            }
            float fbm(vec2 p){float v=0.0,a=.5;for(int i=0;i<5;i++){v+=a*noise(p);p=mat2(1.7,1.1,-1.1,1.7)*p+7.2;a*=.5;}return v;}
            float ridge(float x,float seed,float sharp){
                float a=0.0,w=.54;
                for(int i=0;i<5;i++){
                    float n=noise(vec2(x,seed));
                    a+=w*pow(1.0-abs(2.0*n-1.0),sharp);x=x*2.08+4.3;seed+=2.6;w*=.47;
                }
                return a;
            }
            float rect(vec2 p,vec2 a,vec2 b){return step(a.x,p.x)*step(p.x,b.x)*step(a.y,p.y)*step(p.y,b.y);}
            float pine(vec2 p,float size){
                float h=p.y/size;float x=abs(p.x)/size;
                float crown=0.0;
                for(int k=0;k<3;k++){float t=h-float(k)*.19;crown=max(crown,step(0.0,t)*step(t,.55)*step(x,.24*(1.0-t/.55)));}
                return max(crown,step(x,.035)*step(0.0,h)*step(h,.40));
            }
            vec3 coast(vec2 p,float x,float y){
                vec3 c=mix(vec3(.81,.94,.97),vec3(.10,.55,.80),smoothstep(.45,1.0,y));
                float cloud=fbm(vec2(x*5.0+uTime*.015,y*23.0));
                c=mix(c,vec3(.99,.98,.92),smoothstep(.46,.68,cloud)*smoothstep(.56,.71,y)*.80);
                if(y<.48){
                    float depth=.48-y;
                    float wave=sin(90.0*depth+6.0*noise(vec2(x*12.0,depth*21.0))+uTime*.75);
                    c=mix(vec3(.19,.80,.75),vec3(.045,.35,.59),smoothstep(0.0,.42,depth));
                    c+=vec3(.20,.31,.29)*pow(max(0.0,wave),12.0)*(.35+depth);
                }
                for(int i=0;i<3;i++){
                    float l=float(i);float edge=-.31+l*.08+ridge(y*5.0+l*7.0,42.0+l,1.8)*.16;
                    float cliff=1.0-smoothstep(edge-.003,edge+.003,x);
                    float top=.50-l*.06+.14*ridge(x*8.0+l*3.0,52.0+l,1.5);
                    cliff*=1.0-smoothstep(top-.002,top+.002,y);
                    vec3 rock=mix(vec3(.20,.38,.22),vec3(.62,.48,.29),smoothstep(.03,.11,top-y));
                    rock*=.75+.5*fbm(vec2(x*35.0,y*52.0));
                    c=mix(c,rock,cliff);
                }
                return c;
            }
            vec3 city(vec2 p,float x,float y){
                vec3 c=mix(vec3(.46,.21,.43),vec3(.025,.045,.16),smoothstep(.15,1.0,y));
                float star=step(.996,hash(floor(vec2(x,y)*165.0)))*(1.0-smoothstep(.03,.2,length(fract(vec2(x,y)*165.0)-.5)));
                c+=star*.35;
                float moon=1.0-smoothstep(.061,.063,length(vec2(x-.17,y-.79)));
                c=mix(c,vec3(.83,.90,1.0),moon);
                for(int i=0;i<4;i++){
                    float l=float(i);float cell=(x+l*.021)*(16.0+l*7.0);float id=floor(cell);float q=fract(cell);
                    float h=.20+(1.0-hash(vec2(id,l+15.0)))*(.45-l*.058);
                    float building=step(.08,q)*step(q,.92)*step(y,h);
                    vec3 wall=mix(vec3(.16,.15,.32),vec3(.025,.035,.075),l/3.0);
                    float windows=step(.2,fract(q*5.0))*step(fract(q*5.0),.73)*step(.2,fract(y*48.0))*step(fract(y*48.0),.58);
                    float lit=step(.35,hash(vec2(floor(q*5.0)+id*7.0,floor(y*48.0)+l*13.0)));
                    vec3 light=mix(vec3(.09,.75,1.0),vec3(1.0,.39,.75),hash(vec2(id,l)));
                    c=mix(c,wall+light*windows*lit*.70,building);
                    float roof=step(abs(q-.5),.018)*step(h,y)*step(y,h+.065*hash(vec2(id,4.0)));
                    c=mix(c,light*.7,roof);
                }
                return c;
            }
            vec3 dunes(vec2 p,float x,float y){
                vec3 c=mix(vec3(1.0,.78,.47),vec3(.30,.53,.67),smoothstep(.32,1.0,y));
                float d=length(vec2(x+.16,y-.78));c+=vec3(1.0,.6,.25)*.20*exp(-d*6.0);
                c=mix(c,vec3(1.0,.94,.65),1.0-smoothstep(.060,.062,d));
                for(int i=0;i<6;i++){
                    float l=float(i);float f=2.1+l*.65;
                    float crest=.60-l*.079+.07*sin(x*f*4.0+l*1.9)+.035*sin(x*f*8.0+l*3.2);
                    float slope=cos(x*f*4.0+l*1.9);
                    float ripple=sin(190.0*(crest-y)+x*35.0+4.0*noise(vec2(x*13.0,y*18.0)));
                    vec3 sand=mix(vec3(.81,.46,.22),vec3(.98,.73,.38),.5+.45*slope);
                    sand*=.83+.17*smoothstep(0.0,.14,crest-y)+.035*ripple;
                    sand=mix(sand,vec3(.94,.66,.40),.36*(1.0-l/5.0));
                    c=mix(c,sand,1.0-smoothstep(crest-.002,crest+.002,y));
                }
                return c;
            }
            vec3 orbit(vec2 p,float x,float y){
                vec3 c=vec3(.014,.02,.07)+vec3(.12,.035,.24)*fbm(vec2(x*6.0,y*5.0));
                vec2 g=vec2(x,y)*180.0;
                float star=step(.991,hash(floor(g)))*(1.0-smoothstep(.02,.23,length(fract(g)-.5)));
                c+=star*vec3(.74,.85,1.0);
                vec2 q=vec2(x+.04,y-.23);float r=.39;
                float rr=length(q)/r;
                if(rr<1.0){
                    vec3 n=vec3(q/r,sqrt(max(0.0,1.0-rr*rr)));
                    float f=fbm(n.xy*7.0+vec2(uTime*.006,2.0));
                    vec3 surface=mix(vec3(.05,.22,.48),vec3(.31,.58,.23),smoothstep(.45,.59,f));
                    float clouds=smoothstep(.55,.71,fbm(n.xy*13.0+vec2(3.2,1.4)));
                    surface=mix(surface,vec3(.90,.95,1.0),clouds*.75);
                    float lit=max(0.0,dot(n,normalize(vec3(-.7,.7,.55))));
                    c=surface*(.12+.88*lit)+vec3(.09,.38,.80)*pow(rr,11.0);
                }else c+=vec3(.04,.19,.53)*exp(-(rr-1.0)*36.0);
                return c;
            }
            void main(){
                vec2 p=vUv;float x=(p.x-.5)*uAspect;
                float y=p.y+.035*uHeight;
                if(uTheme>=4){vec3 c=uTheme==4?coast(p,x,y):uTheme==5?city(p,x,y):uTheme==6?dunes(p,x,y):orbit(p,x,y);frag=vec4(clamp(c,0.0,1.0),1.0);return;}
                vec3 zen=vec3(.14,.40,.67),horizon=vec3(.79,.88,.92),farC=vec3(.39,.53,.65),nearC=vec3(.10,.24,.25);
                vec3 rock=vec3(.30,.40,.43),snow=vec3(.91,.95,.97);
                if(uTheme==2){zen=vec3(.25,.22,.44);horizon=vec3(1.0,.67,.39);farC=vec3(.59,.33,.36);nearC=vec3(.26,.12,.15);rock=vec3(.64,.31,.17);snow=vec3(.97,.63,.39);}
                if(uTheme==3){zen=vec3(.025,.045,.14);horizon=vec3(.25,.36,.49);farC=vec3(.22,.30,.42);nearC=vec3(.045,.10,.15);rock=vec3(.13,.20,.28);snow=vec3(.60,.71,.83);}
                vec3 c=mix(horizon,zen,smoothstep(.32,1.06,y));
                vec2 sun=vec2(x+.20,y-.82);float d=length(sun);
                c+=vec3(1.0,.78,.48)*.18*exp(-d*6.0);
                c=mix(c,uTheme==3?vec3(.92,.95,1.0):vec3(1.0,.91,.70),1.0-smoothstep(.055,.058,d));
                if(uTheme==3){
                    vec2 st=vec2(x,y)*145.0;float star=step(.993,hash(floor(st)))*(1.0-smoothstep(.03,.20,length(fract(st)-.5)));
                    c+=star*smoothstep(.55,.85,y)*.8;
                    float ribbon=.75+.11*sin(x*5.0+uTime*.06)+.035*sin(x*13.0);
                    c+=vec3(.09,.40,.29)*exp(-abs(y-ribbon)*31.0)*(.5+.5*sin(x*22.0));
                }else{
                    float cloud=fbm(vec2(x*5.0+uTime*.009,y*19.0));
                    c=mix(c,mix(horizon,vec3(1.0),.7),smoothstep(.47,.69,cloud)*smoothstep(.50,.67,y)*(1.0-smoothstep(.90,1.0,y))*.76);
                }
                for(int layer=0;layer<4;layer++){
                    float l=float(layer);
                    float xx=x*(2.4+l*.85)+l*11.0;
                    float peak=.52-l*.082+ridge(xx,5.0+l*8.0,1.25+l*.20)*(.31+l*.025);
                    float silhouette=1.0-smoothstep(peak-.002,peak+.002,y);
                    float detail=fbm(vec2(xx*8.0,y*41.0));
                    float slope=ridge(xx+.004,5.0+l*8.0,1.25+l*.20)-ridge(xx-.004,5.0+l*8.0,1.25+l*.20);
                    float snowline=peak-(.072+.045*noise(vec2(xx*12.0,y*25.0)));
                    float ice=smoothstep(snowline-.012,snowline+.017,y);
                    vec3 base=mix(farC,rock,l/3.0);
                    base=mix(base,snow,ice*(uTheme==2?.23:.90)*(1.0-l*.15));
                    base*=.80+.28*detail+clamp(slope*6.0,-.13,.13);
                    base=mix(base,horizon,.34*(1.0-l/4.0));
                    c=mix(c,base,silhouette);
                }
                // Distant stone citadel and terraces on the left ridge.
                if(uTheme!=2){
                    vec2 q=vec2(x+.245,y-.365);
                    float castle=rect(q,vec2(-.085,0.0),vec2(.079,.064));
                    castle=max(castle,rect(q,vec2(-.072,0.0),vec2(-.039,.11)));
                    castle=max(castle,rect(q,vec2(.037,0.0),vec2(.066,.093)));
                    castle=max(castle,rect(q,vec2(-.017,.025),vec2(.019,.133)));
                    float roof=step(abs(q.x+.055),max(0.0,.022-(q.y-.11)*.65))*step(.11,q.y)*step(q.y,.145);
                    roof=max(roof,step(abs(q.x),max(0.0,.026-(q.y-.133)*.65))*step(.133,q.y)*step(q.y,.173));
                    vec3 stone=mix(vec3(.43,.46,.47),horizon,.22);
                    float masonry=noise(q*vec2(160.0,290.0));
                    c=mix(c,stone*(.86+.25*masonry),castle);
                    c=mix(c,nearC,roof);
                    float window=step(abs(fract((q.x+.08)*42.0)-.5),.12)*step(abs(fract(q.y*36.0)-.5),.22);
                    c=mix(c,uTheme==3?vec3(.84,.65,.26):nearC,window*castle*.88);
                }
                for(int layer=0;layer<3;layer++){
                    float l=float(layer);
                    float ground=.18-l*.065+.12*ridge(x*(4.0+l*1.5)+l*5.0,64.0+l,1.4);
                    vec3 vegetation=mix(nearC,rock,.25*(1.0-l/3.0));
                    vegetation*=.9+.22*fbm(vec2(x*25.0,y*65.0));
                    float land=1.0-smoothstep(ground-.002,ground+.003,y);
                    if(uTheme!=2){
                        float cell=(x+l*.025)*(38.0+l*14.0);
                        float k=floor(cell);
                        float tree=pine(vec2((fract(cell)-.5)/(38.0+l*14.0),y-ground+.013),.045+hash(vec2(k,l))*.055);
                        land=max(land,tree);
                    }
                    c=mix(c,vegetation,land);
                }
                c=mix(c,nearC,.16*(1.0-smoothstep(0.0,.24,y)));
                float vignette=1.0-.15*dot(vUv-.5,vUv-.5);
                frag=vec4(clamp(c*vignette,0.0,1.0),1.0);
            }
        """.trimIndent()
    }
}
