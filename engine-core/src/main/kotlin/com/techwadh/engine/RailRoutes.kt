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
            5->RailVec(5*sin(a),8.5+.7*cos(a*2),PERIOD_Z*u)
            6->RailVec(3*sin(a),-2.0+8.0*cos(a),PERIOD_Z*u)
            7->RailVec(27*sin(a)+8*sin(2*a),12+10*cos(a),PERIOD_Z*u)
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
    private val arcs by lazy{(1..7).associateWith{Arc(it)}}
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
        val width=max(1.0,.66/aspect)
        val lead=bogie(route,s-f.spacing*.55)
        val body=bogie(route,s-min(18.0,f.wagons*f.spacing*.35))
        val hero=RailCamera(lead.center+lead.right*10.0+lead.forward*10.0+up*4.6,lead.center-lead.forward*6.0+up*.8)
        val chase=RailCamera(body.center+body.right*(14*width)-body.forward*9.0+up*7.0,body.center+body.forward*5.0+up*.7)
        val aerial=RailCamera(mid.center+mid.right*(26*width)+up*(29*width)-mid.forward*12.0,mid.center+mid.forward*9.0)
        val front=RailCamera(h.center+h.right*5.5+h.forward*13.0+up*2.7,h.center-h.forward*4.0+up*.8)
        return when(f.design.camera){
            1->aerial
            2->RailCamera(h.center+up*1.90+h.forward*(f.bodyLength*.57),h.center+up*1.5+h.forward*28.0)
            3->{val w=bogie(route,s-f.spacing*2);RailCamera(w.center+w.right*2.2+up*.64-w.forward*1.2,w.center+up*.30+w.forward*.4)}
            4->{val p=bogie(route,s-f.spacing*2);RailCamera(p.center+p.right*.72+up*1.36,p.center+p.right*20.0+p.forward*8.0+up*1.4)}
            5->front
            6->{val marker=floor(f.distance/48)*48+24;val q=bogie(route,s+marker-f.distance)
                RailCamera(q.center-q.right*7.0+up*2.6,q.center+q.forward*9.0+up*.9)}
            7->{val a=f.distance*.025;RailCamera(body.center+body.right*(cos(a)*13)+body.forward*(sin(a)*13)+up*7.0,body.center+up*.8)}
            else->if(route==6){if(h.center.y<-.5)RailCamera(lead.center-lead.right*9.0-lead.forward*4.0+up*1.5,lead.center+up*.8) else hero}
                else when(floor(f.distance/35).toInt()%4){0->hero;1->chase;2->aerial;else->front}
        }
    }
}
