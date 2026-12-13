package com.techwadh.engine
import kotlin.math.*

/** Longitudinal repeating routes, using arc-length lookup for uniform travel.
 * Two separated tracks have opposing traffic. World rebase is along Z only.
 * This is a constrained path model, not a network/signalling or derailment solver. */
object RailRoutes{
    const val PERIOD_Z=180.0
    const val LANE_GAP=3.6
    private const val N=2048
    private val up=RailVec(0.0,1.0,0.0)
    private fun raw(route:Int,u:Double):RailVec{
        val a=2*PI*u
        return when(route){
            1->RailVec(21*sin(a)+5*sin(2*a),5+5*sin(a-.7),PERIOD_Z*u)
            2->RailVec(8*sin(a),2.2+.6*cos(a),PERIOD_Z*u)
            3->RailVec(15*sin(a),14+3*sin(a),PERIOD_Z*u)
            4->RailVec(11*sin(a)+3*sin(2*a),3+2*cos(a),PERIOD_Z*u)
            else->error("not a longitudinal route")
        }
    }
    private class Arc(val route:Int){
        val s=DoubleArray(N+1)
        init{for(i in 1..N)s[i]=s[i-1]+(raw(route,i.toDouble()/N)-raw(route,(i-1).toDouble()/N)).norm()}
        val length get()=s.last()
        fun u(d:Double):Double{
            val tile=floor(d/length)
            val x=(d-tile*length).coerceIn(0.0,length)
            var lo=0;var hi=N
            while(hi-lo>1){val m=(hi+lo)/2;if(s[m]<=x)lo=m else hi=m}
            return tile+(lo+(x-s[lo])/(s[hi]-s[lo]))/N
        }
    }
    private val arcs by lazy{(1..4).associateWith{Arc(it)}}
    fun length(route:Int)=arcs.getValue(route).length
    fun centerAtZ(route:Int,z:Double)=raw(route,z/PERIOD_Z)
    fun point(route:Int,d:Double,lateral:Double=0.0):RailVec{
        val u=arcs.getValue(route).u(d)
        val t=(raw(route,u+.00001)-raw(route,u-.00001)).unit()
        return raw(route,u)+RailVec(t.z,0.0,-t.x).unit()*lateral
    }
    fun bogie(route:Int,d:Double,lane:Int=0,direction:Int=1):RailPose{
        val lateral=lane*LANE_GAP
        val a=point(route,d-.025,lateral);val b=point(route,d+.025,lateral)
        return HelixRailway.basis(point(route,d,lateral),(b-a)*direction.toDouble())
    }
    fun car(route:Int,d:Double,offset:Double,lane:Int=0,direction:Int=1):RailPose{
        val a=point(route,d-offset*direction,lane*LANE_GAP);val b=point(route,d+offset*direction,lane*LANE_GAP)
        return HelixRailway.basis((a+b)*.5,b-a)
    }
    fun local(f:RailFrame):Double{val l=length(f.design.route);return f.distance-floor(f.distance/l)*l}
    fun camera(f:RailFrame,aspect:Double):RailCamera{
        val route=f.design.route;val s=local(f)
        val h=bogie(route,s);val mid=bogie(route,s-min(50.0,f.wagons*f.spacing*.45))
        val width=max(1.0,.78/aspect)
        return when(f.design.camera){
            1->RailCamera(mid.center+mid.right*(43*width)+up*(56*width)-mid.forward*22.0,mid.center+mid.forward*12.0)
            2->RailCamera(h.center+up*1.90+h.forward*(f.bodyLength*.57),h.center+up*1.5+h.forward*28.0)
            3->{val w=bogie(route,s-f.spacing*2);RailCamera(w.center+w.right*2.2+up*.64-w.forward*1.2,w.center+up*.30+w.forward*.4)}
            4->{val p=bogie(route,s-f.spacing*2);RailCamera(p.center+p.right*.62+up*1.36,p.center+p.right*20.0+p.forward*8.0+up*1.4)}
            else->RailCamera(mid.center+mid.right*(29*width)+up*(24*width)-mid.forward*18.0,mid.center+mid.forward*12.0)
        }
    }
}
