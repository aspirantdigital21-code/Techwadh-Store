package com.techwadh.engine

import kotlin.math.*

/** Original faceted landscape geometry. No Android dependency.
 * The central rock is sampled at absolute height, so the same world surface
 * survives each helix origin rebase. The far landscape is an elevation-following
 * scenic stage, not a finite geographical map. Vertex format xyz, normal, rgb. */
object RailScenery {
    private data class C(val r:Double,val g:Double,val b:Double){
        fun mix(q:C,t:Double)=C(r+(q.r-r)*t,g+(q.g-g)*t,b+(q.b-b)*t)
    }
    private fun col(r:Int,g:Int,b:Int)=C(r/255.0,g/255.0,b/255.0)
    private val snow=col(239,246,250)
    private val rock=col(117,107,98)
    private class Mesh{
        private var data=FloatArray(8192)
        private var n=0
        fun tri(a:RailVec,b:RailVec,c:RailVec,t:C){
            val v=(b-a).cross(c-a);if(v.norm()<1e-8)return
            val normal=v.unit()
            if(n+27>data.size)data=data.copyOf(data.size*2)
            for(p in listOf(a,b,c)){
                for(x in doubleArrayOf(p.x,p.y,p.z,normal.x,normal.y,normal.z,t.r,t.g,t.b))data[n++]=x.toFloat()
            }
        }
        fun quad(a:RailVec,b:RailVec,c:RailVec,d:RailVec,t:C){tri(a,b,c,t);tri(a,c,d,t)}
        fun box(x:Double,y:Double,z:Double,w:Double,h:Double,d:Double,t:C){
            val a=RailVec(x-w/2,y,z-d/2);val b=RailVec(x+w/2,y,z-d/2)
            val c=RailVec(x+w/2,y,z+d/2);val q=RailVec(x-w/2,y,z+d/2)
            val up=RailVec(0.0,h,0.0)
            quad(a,a+up,b+up,b,t);quad(b,b+up,c+up,c,t)
            quad(c,c+up,q+up,q,t);quad(q,q+up,a+up,a,t)
            quad(a+up,q+up,c+up,b+up,t.mix(snow,.12))
        }
        fun cone(x:Double,y:Double,z:Double,r:Double,h:Double,t:C,sides:Int=7,top:Double=0.0){
            for(i in 0 until sides){
                val a=i*2*PI/sides;val b=(i+1)*2*PI/sides
                val p=RailVec(x+r*cos(a),y,z+r*sin(a));val q=RailVec(x+r*cos(b),y,z+r*sin(b))
                val u=RailVec(x+top*cos(a),y+h,z+top*sin(a));val v=RailVec(x+top*cos(b),y+h,z+top*sin(b))
                quad(p,u,v,q,t)
            }
        }
        fun tree(x:Double,y:Double,z:Double,h:Double,leaf:C,pine:Boolean){
            cone(x,y,z,h*.075,h*.58,col(95,66,43),6,h*.045)
            if(pine){for(i in 0..2)cone(x,y+h*(.20+i*.21),z,h*(.27-i*.057),h*.49,leaf.mix(snow,i*.045))}
            else {cone(x,y+h*.36,z,h*.35,h*.40,leaf,8,h*.23);cone(x,y+h*.76,z,h*.23,h*.24,leaf.mix(snow,.08),8)}
        }
        fun house(x:Double,y:Double,z:Double,w:Double,h:Double,t:C){
            box(x,y,z,w,h,w*.8,t)
            val a=RailVec(x-w*.57,y+h,z-w*.48);val b=RailVec(x+w*.57,y+h,z-w*.48)
            val c=RailVec(x+w*.57,y+h,z+w*.48);val d=RailVec(x-w*.57,y+h,z+w*.48)
            val u=RailVec(x,y+h+w*.38,z-w*.48);val v=RailVec(x,y+h+w*.38,z+w*.48)
            val roof=col(142,57,39)
            quad(a,u,v,d,roof);quad(b,c,v,u,roof);tri(a,b,u,t);tri(d,v,c,t)
            box(x,y+h*.28,z+w*.405,w*.18,h*.35,.045,col(45,67,81))
        }
        fun result()=data.copyOf(n)
    }
    private fun smooth(a:Double,b:Double,x:Double):Double{val t=((x-a)/(b-a)).coerceIn(0.0,1.0);return t*t*(3-2*t)}
    private fun palette(v:Int)=when(v){
        0->col(76,132,69);1->col(176,93,53);2->col(141,181,201);3->col(39,51,85);4->col(121,135,148)
        5->col(108,157,74);6->col(195,185,142);7->col(216,155,83);8->col(46,130,70);else->col(151,118,60)
    }
    private fun wave(a:Double,r:Double,v:Int)=.55*sin(a*3+r*.065+v)+.28*cos(a*7-r*.095+v*.8)+.17*sin(a*13+r*.17)
    /** The first 54 units are a low valley, keeping terrain below the near train/camera.
     * Far ridges form distinct skylines, with no solid cylindrical backdrop. */
    fun height(v:Int,r:Double,a:Double):Double{
        require(v in 0..9)
        val far=smooth(48.0,92.0,r);val w=wave(a,r,v)
        return when(v){
            0->-20+6*w+far*(19+31*abs(sin(a*3+.4))*abs(cos(a*2)))
            1->-23+3*w+far*(12+23*smooth(-.45,.25,sin(a*5+r*.025)))
            2->-22+5*w+far*(23+39*abs(sin(a*4+.7)).pow(2))
            3->-24+1.3*w
            4->-21+1.7*w
            5->-18+5*w+far*(15+16*cos(a*3+r*.04))
            6->{val island=smooth(.02,.70,sin(a*3+.4)+.22*cos(r*.12));-23+island*(8+far*(14+13*abs(sin(a*6))))}
            7->-20+4*sin(a*4+r*.13)+far*(9+16*abs(cos(a*3)))
            8->-19+5*w+far*(17+25*abs(sin(a*3+r*.025)))
            else->-19+5*w+far*(16+18*abs(cos(a*4+.5)))
        }
    }
    private fun landColor(v:Int,h:Double,r:Double,a:Double):C{
        val base=palette(v);val w=wave(a,r,v)
        return when(v){
            0->base.mix(if(h>13)snow else rock,smooth(2.0,26.0,h)).mix(rock,(w+.9)*.11)
            1->base.mix(col(238,167,107),.20+.13*sin(h*.9))
            2->col(99,156,183).mix(snow,.45+.55*smooth(-10.0,18.0,h))
            3,4->base.mix(col(48,59,67),.25+.13*w)
            5->base.mix(col(191,185,104),.20+.18*w)
            6->if(h< -17)col(41,127,169) else base.mix(col(72,135,82),smooth(-17.0,-7.0,h))
            7->base.mix(col(248,207,137),.35+.20*w)
            8->base.mix(col(22,78,48),.30+.17*w)
            else->base.mix(col(203,146,67),.25+.18*w)
        }
    }
    fun landscape(v:Int,p:RailProfile):FloatArray{
        val m=Mesh()
        val inner=p.radius+3.0
        val nr=26;val na=120
        fun point(i:Int,j:Int):RailVec{
            val r=inner+(132-inner)*i/nr;val a=2*PI*j/na
            val h=height(v,r,a)
            return RailVec(r*cos(a),if(v==6)max(-17.0,h) else h,r*sin(a))
        }
        for(i in 0 until nr)for(j in 0 until na){
            val r=inner+(132-inner)*(i+.5)/nr;val a=2*PI*(j+.5)/na
            val t=landColor(v,height(v,r,a),r,a)
            m.quad(point(i,j),point(i,j+1),point(i+1,j+1),point(i+1,j),t)
        }
        // Geometry is placed on the actual sampled ground, not inside the helix.
        for(ring in 0..5)for(j in 0 until 36){
            val a=2*PI*(j+.28*sin(j*2.1+ring))/36
            val r=inner+8+ring*9+2*sin(j*1.31)
            val h=height(v,r,a);val x=r*cos(a);val z=r*sin(a)
            val k=.5+.5*sin(j*2.71+ring*1.8)
            when(v){
                0,5,8,9->{
                    val leaf=when(v){0->col(36,101,58);5->col(53,116,47);8->col(24,98,49);else->if(j%3==0)col(174,69,40)else col(223,150,48)}
                    m.tree(x,h,z,2.0+2.6*k,leaf,v==0||v==5)
                    if(v==5&&ring%2==0&&j%5==0)m.house(x+2,h,z+2,2.5,1.7,col(233,222,190))
                    if(v==9&&j%7==0)m.house(x+2,h,z,2.8,1.8,col(190,176,153))
                }
                1,7->if(j%3==0)m.cone(x,h,z,1.7+2*k,2+3*k,col(179,103,62),6,.9+k)
                2->if(j%3==0)m.cone(x,h,z,1.4+2*k,2+5*k,col(181,221,235),5,.15)
                3,4->{
                    val bh=2.0+11*k;val bw=1.7+1.8*k
                    m.box(x,h,z,bw,bh,bw,if(v==3)col(39,63,100)else col(130,155,169))
                    for(f in 1..min(6,(bh/.9).toInt()))m.box(x,h+f*.8,z,bw+.05,.12,bw+.05,if(v==3)col(51,204,220)else col(222,211,169))
                }
                6->if(h> -15&&j%4==0)m.house(x,h,z,2.6,1.7,col(245,231,205))
            }
        }
        return m.result()
    }
    /** Longitudinal world. Cross-sections follow the route, but valleys/ridges
     * occupy both sides of the railway rather than surrounding a vertical core. */
    fun routeLandscape(route:Int,v:Int):FloatArray{
        val m=Mesh();val base=palette(v);val water=col(32,125,169)
        val span=94.0
        fun ground(z:Double,x:Double):Double{
            val q=RailRoutes.centerAtZ(route,z)
            val d=abs(x-q.x-1.8);val a=2*PI*z/RailRoutes.PERIOD_Z
            val near=smooth(5.2,15.0,d);val far=smooth(15.0,58.0,d)
            val ridge=abs(sin(a*2+x*.045))*.65+.35
            return when(route){
                1->q.y-1.1+near*(-4+far*(12+26*ridge))
                5->-1.8+.12*sin(a*2+x*.1)
                6->-15.5+1.2*sin(x*.21+a*2)
                7->q.y-1.4+near*(-9+far*(24+38*ridge))
                2->-.8+.12*sin(x*.19+a*3)
                3->-8+near*far*(10+18*ridge)
                else->q.y-1.1+near*(2+far*(14+25*ridge))
            }
        }
        fun color(z:Double,x:Double,h:Double):C{
            val d=abs(x-RailRoutes.centerAtZ(route,z).x-1.8)
            if(route==5)return if(abs(x-q.x-1.8)<10)col(63,68,75) else col(99,113,105)
            if(route==6)return col(57,107,107).mix(col(142,177,151),.34+.19*sin(x*.18+z*.11))
            if(route==7&&h>35)return rock.mix(snow,smooth(35.0,55.0,h))
            if(route==2)return water.mix(col(77,177,202),.19+.12*sin(z*.11+x*.18))
            if(route==3&&d<14)return water.mix(col(84,150,164),.15)
            if(v==2)return col(145,187,210).mix(snow,.45+.5*smooth(1.0,22.0,h))
            if(d<5.2)return if(route==3)water else base.mix(rock,.45)
            return base.mix(if(v==7||v==1)col(228,168,105) else rock,smooth(7.0,28.0,h)*.45+.12)
        }
        val nz=200;val nx=40
        fun point(i:Int,j:Int):RailVec{
            val z=-2*RailRoutes.PERIOD_Z+5*RailRoutes.PERIOD_Z*i/nz
            val x=-span+2*span*j/nx
            return RailVec(x,ground(z,x),z)
        }
        for(i in 0 until nz)for(j in 0 until nx){
            val a=point(i,j);val b=point(i+1,j);val c=point(i+1,j+1);val d=point(i,j+1)
            val p=(a+c)*.5;m.quad(a,b,c,d,color(p.z,p.x,p.y))
        }
        for(tile in -2..2)for(j in 0 until 22)for(side in listOf(-1,1)){
            val z=tile*RailRoutes.PERIOD_Z+j*RailRoutes.PERIOD_Z/22
            val q=RailRoutes.centerAtZ(route,z)
            val k=.5+.5*sin(j*2.71+side*1.8)
            val x=q.x+1.8+side*(13+11*k)
            val h=ground(z,x)
            when{
                route==5->{
                    val bw=4.4+3*k;val bh=9+23*k
                    val wall=col(116,145,166).mix(col(207,216,219),k*.6)
                    m.box(x,h,z,bw,bh,bw*.8,wall)
                    for(floor in 1..(bh/1.65).toInt())m.box(x,h+floor*1.65,z,bw+.055,.26,bw*.8+.055,col(47,81,105))
                    if(j%3==0){m.box(x+side*8,h,z,5.0,4.5,5.5,col(210,207,190));m.tree(x-side*4,h,z,3.5,col(53,124,69),false)}
                }
                route==6->{
                    for(k2 in 0..3){val dx=x+(k2-1.5)*.65;val coral=if(j%2==0)col(217,119,109)else col(187,126,183);m.cone(dx,h,z,.32+ k2*.08,1.2+k*(1+k2*.30),coral,6,.10)}
                    if(j%4==0)m.cone(x+side*4,h,z,2.4,2.0,col(88,122,118),7,.6)
                }
                route==2->{if(j%8==0){val ix=side*(48+12*k);m.cone(ix,-1.1,z,10+5*k,3.2,col(218,202,157),10,6.0);m.tree(ix,2.1,z,3.5,col(48,118,64),false)}}
                v==2->m.cone(x,h,z,2.1+k,4+4*k,snow,6,.1)
                v==7||v==1->m.cone(x,h,z,2.2+k,3+4*k,base,6,1.0)
                v==3||v==4->m.box(x,h,z,3.0,4+9*k,3.0,base)
                else->{
                    m.tree(x,h,z,if(route==7)4.0+4*k else 2.8+3*k,if(v==9)col(215,135,47)else col(38,109,52),v!=8)
                    if(j%7==0&&route!=3)m.house(x+side*4,ground(z,x+side*4),z,3.1,2.0,col(237,221,187))
                    if(route==7&&j%2==0){val tx=x+side*9;m.tree(tx,ground(z,tx),z+1,5.1+2*k,col(32,86,48),true)}
                }
            }
        }
        return m.result()
    }
    /** Core only in natural cliff scenes. Radius is bounded inside the track.
     * Absolute elevation index prevents seams when the train origin rebases. */
    fun coreRadius(v:Int,p:RailProfile,a:Double,level:Long):Double{
        val z=level*.16
        val n=.48+.14*sin(3*a+z*.32)+.12*cos(5*a-z*.51)+.07*sin(11*a+z*.9)
        val shape=when(v){
            0->n+.08*sin(z*.7);1->n+.15*smooth(-.2,.3,sin(z*.8));2->n+.10*abs(cos(a*5+z*.3))
            5->n+.08*cos(z*.3+a);7->n+.10*cos(z*.5);8->n+.12*sin(a*2-z*.4);else->n
        }
        return (p.radius-1.75)*shape.coerceIn(.24,.94)
    }
    fun core(v:Int,p:RailProfile,turn:Long):FloatArray{
        if(v in listOf(3,4,6,9))return FloatArray(0)
        val m=Mesh();val n=48;val steps=6
        fun point(i:Int,j:Int):RailVec{
            val a=2*PI*j/n;val r=coreRadius(v,p,a,turn*steps+i)
            return RailVec(r*cos(a),-i*p.pitch/steps,r*sin(a))
        }
        for(i in -8*steps until 8*steps)for(j in 0 until n){
            val a=point(i,j);val b=point(i,j+1);val c=point(i+1,j+1);val d=point(i+1,j)
            val k=.5+.5*sin((turn*steps+i)*.47+j*1.72)
            val t=when(v){
                0,5->palette(v).mix(rock,k*.58)
                1,7->palette(v).mix(col(235,176,112),k*.32)
                2->palette(v).mix(snow,k*.75)
                8->palette(v).mix(col(33,76,48),k*.50)
                else->palette(v)
            }
            m.quad(a,b,c,d,t)
        }
        return m.result()
    }
}
