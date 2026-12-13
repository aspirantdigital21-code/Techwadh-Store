package com.techwadh.engine
import kotlin.math.*

/** Bounded compound-sphere approximation of a tumbling annular wedge.
 * Equal-mass impulse contacts with angular response. Gameplay is unaffected. */
object StackDebris {
    const val RADIUS=.30
    const val ARM=.28
    const val BOUND=RADIUS+ARM
    private const val INERTIA=.18
    private val offsets=doubleArrayOf(-ARM,ARM)
    data class Piece(var x:Double,var y:Double,var z:Double,var vx:Double,var vy:Double,var vz:Double,
        var yaw:Double,var tilt:Double,var spin:Double,val color:Float,val hazard:Boolean,var age:Double=0.0)
    private fun ax(p:Piece)=cos(p.yaw)*cos(p.tilt)
    private fun ay(p:Piece)=-sin(p.tilt)
    private fun az(p:Piece)=sin(p.yaw)*cos(p.tilt)
    fun resolve(a:Piece,b:Piece):Boolean{
        if(abs(a.x-b.x)>2*BOUND||abs(a.y-b.y)>2*BOUND||abs(a.z-b.z)>2*BOUND)return false
        val ax=ax(a);val ay=ay(a);val az=az(a)
        val bx=ax(b);val by=ay(b);val bz=az(b)
        var hit=false
        for(sa in offsets)for(sb in offsets){
            val rx=a.x+ax*sa-b.x-bx*sb
            val ry=a.y+ay*sa-b.y-by*sb
            val rz=a.z+az*sa-b.z-bz*sb
            val sq=rx*rx+ry*ry+rz*rz
            if(sq>=4*RADIUS*RADIUS)continue
            val distance=sqrt(sq)
            val nx=if(distance<1e-8)1.0 else rx/distance
            val ny=if(distance<1e-8)0.0 else ry/distance
            val nz=if(distance<1e-8)0.0 else rz/distance
            val correction=(2*RADIUS-distance-.005).coerceAtLeast(0.0)*.35
            a.x+=nx*correction;a.y+=ny*correction;a.z+=nz*correction
            b.x-=nx*correction;b.y-=ny*correction;b.z-=nz*correction
            // Torque projected onto the visual tumble axis, not a full 6DOF tensor.
            val ta=sa*(ax*ny-ay*(nx*cos(a.yaw)+nz*sin(a.yaw)))
            val tb=sb*(bx*ny-by*(nx*cos(b.yaw)+nz*sin(b.yaw)))
            val vn=(a.vx-b.vx)*nx+(a.vy-b.vy)*ny+(a.vz-b.vz)*nz+a.spin*ta-b.spin*tb
            if(vn<0){
                val j=(-1.28*vn/(2+(ta*ta+tb*tb)/INERTIA)).coerceAtMost(8.0)
                a.vx+=j*nx;a.vy+=j*ny;a.vz+=j*nz
                b.vx-=j*nx;b.vy-=j*ny;b.vz-=j*nz
                a.spin=(a.spin+j*ta/INERTIA).coerceIn(-18.0,18.0)
                b.spin=(b.spin-j*tb/INERTIA).coerceIn(-18.0,18.0)
            }
            hit=true
        }
        return hit
    }
    fun advance(pieces:MutableList<Piece>,dt:Double,top:Double){
        for(i in pieces.indices.reversed()){
            val p=pieces[i];val oldY=p.y
            p.age+=dt;p.vy+=12*dt;p.x+=p.vx*dt;p.y+=p.vy*dt;p.z+=p.vz*dt;p.yaw+=p.spin*.65*dt;p.tilt+=p.spin*dt
            val r=hypot(p.x,p.z)
            // Keep the proxy outside the central shaft. No gameplay impulses.
            if(r in 1e-7..(.48+RADIUS)){
                val nx=p.x/r;val nz=p.z/r
                p.x=nx*(.48+RADIUS);p.z=nz*(.48+RADIUS)
                val vn=p.vx*nx+p.vz*nz
                if(vn<0){p.vx-=1.35*vn*nx;p.vz-=1.35*vn*nz}
            }
            if(r<StackDesign.OUTER+RADIUS&&oldY+RADIUS<=top&&p.y+RADIUS>top&&p.vy>0){
                p.y=top-RADIUS;p.vy*=-.34;p.vx*=.83;p.vz*=.83;p.spin*=.82
            }
            if(p.age>1.25||r>8)pieces.removeAt(i)
        }
        // Sweep-and-prune by X, then narrow phase at most four sphere contacts.
        val sorted=pieces.sortedBy{it.x}
        for(i in sorted.indices){
            val a=sorted[i]
            for(j in i+1 until sorted.size){
                val b=sorted[j]
                if(b.x-a.x>2*BOUND+.04)break
                resolve(a,b)
            }
        }
    }
}
