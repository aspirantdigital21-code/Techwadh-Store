package com.techwadh.engine

import kotlin.math.*

/** Camera-relative, self-similar scale journey. A moving lattice samples a
 * continuous size/curve field; no all-flat scene and no rewind/reset shot.
 * Finite window edges are outside the main composition or tapered to zero. */
class DominoJourney(val design:DominoDesign,val count:Int){
    companion object{
        const val STEP=.58
        const val COLORS=18
        const val PERIOD=STEP*COLORS
    }
    private val g=ln(DominoDesign.growth[design.scale])
    private val spacing=doubleArrayOf(.49,.61,.73)[design.gap]
    private val thickness=doubleArrayOf(.085,.14,.23,.12,.21,.065)[design.model]
    private val limit=acos((thickness*1.12/spacing).coerceIn(.08,.95))
    private val end=18
    private val begin=end-count
    private val tableStart=-150.0
    private val resolution=20
    private val xs=DoubleArray((end+152)*resolution+1)
    private val zs=DoubleArray(xs.size)
    private val tilts=DoubleArray(xs.size)
    private fun heading(q:Double)=when(design.path){
        0->.22*q
        1->.82*sin(q*.20)-.06*q
        2->.12*q
        3->1.10*sin(q*.115)+.055*q
        else->.30*sin(q*.085)+.025*q
    }
    init{
        require(count in 32..144)
        for(i in 1 until xs.size){
            val q=tableStart+(i-.5)/resolution
            val step=spacing*exp(g*q)/resolution
            val a=heading(q)
            xs[i]=xs[i-1]+sin(a)*step;zs[i]=zs[i-1]+cos(a)*step
        }
        val zero=(-tableStart*resolution).toInt()
        val x=xs[zero];val z=zs[zero]
        for(i in xs.indices){xs[i]-=x;zs[i]-=z}
        // Limit each tilt by the following taller slab's supporting plane in
        // the local tangent section, including finite body thickness. This is
        // a constrained contact approximation, not a free-body solver.
        for(i in xs.indices.reversed()){
            val q=tableStart+i.toDouble()/resolution
            val desired=limit*smooth((2.6-q)/5.4)
            val j=i+resolution
            if(j>=xs.size){tilts[i]=desired;continue}
            val beta=tilts[j];val size=exp(g*q);val next=size*exp(g)
            val gap=hypot(xs[j]-xs[i],zs[j]-zs[i])
            val clearance=(gap*cos(beta)-thickness*(size+next)*.5)/size
            val stop=(beta+asin(clearance.coerceIn(-.98,.98))).coerceAtLeast(0.0)
            tilts[i]=min(desired,stop)
        }
    }
    private fun smooth(x:Double):Double{val t=x.coerceIn(0.0,1.0);return t*t*(3-2*t)}
    private fun point(q:Double,fade:Boolean):DominoPiece{
        val k=((q-tableStart)*resolution).coerceIn(0.0,xs.lastIndex.toDouble()-1e-7)
        val i=floor(k).toInt();val u=k-i
        // A tiny taper at the remote finite window boundary prevents entry pops.
        val weight=if(fade)smooth((q-begin+1)/4)*smooth((end-1-q)/4)else 1.0
        return DominoPiece(xs[i]+(xs[i+1]-xs[i])*u,zs[i]+(zs[i+1]-zs[i])*u,
            exp(g*q)*max(weight,.00001),heading(q)+PI)
    }
    private fun angle(q:Double):Double{
        // Negative rotation around the transverse axis tips toward the next
        // larger neighbor while keeping the colored back facing upward.
        val k=((q-tableStart)*resolution).coerceIn(0.0,tilts.lastIndex.toDouble()-1e-7)
        val i=floor(k).toInt();val u=k-i
        return -(tilts[i]+(tilts[i+1]-tilts[i])*u)
    }
    private fun phase(seconds:Double):Double{
        val t=(seconds%PERIOD)/STEP
        return if(design.direction==0)t else (COLORS-t)%COLORS
    }
    fun poses(seconds:Double):List<DominoPose>{
        val t=phase(seconds);val base=floor(t).toInt();val frac=t-base
        return List(count){j->
            val i=begin+j;val q=i-frac
            DominoPose(point(q,true),angle(q),Math.floorMod(i+base,COLORS))
        }
    }
    fun contacts(seconds:Double):Pair<Long,Int>{
        val n=floor(seconds/STEP).toLong()
        // A continuous cue for every travelling transition, including loop seam.
        return n to (2+((n%5).toInt()+1)/2).coerceIn(0,4)
    }
    private val framing by lazy {
        val az=when(design.path){0->-2.65;1->-2.65;2->-2.5;3->-2.6;else->-2.25}
        val normal=RailVec(sin(az)*.82,.64,cos(az)*.82).unit()
        val right=RailVec(0.0,1.0,0.0).cross(normal).unit()
        val up=normal.cross(right).unit()
        var xmin=Double.POSITIVE_INFINITY;var ymin=xmin;var xmax=-xmin;var ymax=-xmin
        val upper=if(design.camera==1)4 else 7
        val lower=if(design.camera==1)-17 else max(begin+1,-40)
        for(i in lower*4..upper*4){
            val q=i*.25;val p=point(q,false);val a=angle(q);val s=p.size
            val forward=RailVec(sin(p.yaw),0.0,cos(p.yaw))
            val side=RailVec(cos(p.yaw),0.0,-sin(p.yaw))
            val axis=RailVec(0.0,cos(a),0.0)+forward*sin(a)
            val face=forward*cos(a)-RailVec(0.0,sin(a),0.0)
            for(h in 0..1)for(w in listOf(-.33,.33))for(d in listOf(-.14,.14)){
                val pos=RailVec(p.x,thickness*.5*s*abs(sin(a)),p.z)+axis*(h*s)+side*(w*s)+face*(d*s)
                val x=pos.dot(right);val y=pos.dot(up)
                xmin=min(xmin,x);xmax=max(xmax,x);ymin=min(ymin,y);ymax=max(ymax,y)
            }
        }
        val focus=right*((xmin+xmax)*.5)+up*((ymin+ymax)*.5)
        val span=max(xmax-xmin,(ymax-ymin)*.57)*1.13
        DominoView(focus,focus+normal*(span*5),span)
    }
    fun view(seconds:Double):DominoView{
        val base=framing
        val t=2*PI*(seconds%PERIOD)/PERIOD
        // Fixed cinematic angle; slow breathing zoom, not per-object tracking.
        val zoom=when(design.camera){0->1-.12*(1-cos(t))*.5;1->1-.07*(1-cos(t))*.5;2->1.08;else->1.24}
        val direction=(base.eye-base.focus).unit()
        val sweep=if(design.camera==2).24*sin(t) else 0.0
        val n=RailVec(direction.x*cos(sweep)+direction.z*sin(sweep),direction.y,direction.z*cos(sweep)-direction.x*sin(sweep))
        return DominoView(base.focus,base.focus+n*(base.span*5),base.span*zoom)
    }
}
