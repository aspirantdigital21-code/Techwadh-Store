package com.techwadh.engine
import kotlin.math.*

/** Convex polyhedron SAT, world-space 3-axis angular response and friction.
 * One sequential contact per pair per substep; scalar inverse inertia is a
 * stable approximation. Debris is cosmetic and cannot injure the player. */
object StackRigid {
    private val X=RailVec(1.0,0.0,0.0);private val Y=RailVec(0.0,1.0,0.0);private val Z=RailVec(0.0,0.0,1.0)
    private const val INV_I=6.0
    data class Piece(var p:RailVec,var v:RailVec,var x:RailVec,var y:RailVec,var z:RailVec,var w:RailVec,
        val variant:Int,val sector:Int,val color:Float,val hazard:Boolean,var age:Double=0.0){
        fun rotate(q:RailVec)=x*q.x+y*q.y+z*q.z
        val local=StackShape.vertices(variant,sector)
        val radius=local.maxOf{it.norm()}
        val normals=StackShape.faces.map{StackShape.normal(local,it)}
        val edges=StackShape.edges.map{(local[it[1]]-local[it[0]]).unit()}
    }
    fun create(v:Int,s:Int,a:Double,depth:Double,kick:Double,lift:Double,spin:Double,color:Float,hazard:Boolean):Piece{
        val x=RailVec(cos(a),0.0,sin(a));val z=RailVec(-sin(a),0.0,cos(a))
        return Piece(x*1.12+Y*(-depth),x*kick+Y*lift,x,Y,z,RailVec(spin*.41,spin*.65,spin),v,s,color,hazard)
    }
    private data class Hull(val body:Piece,val points:List<RailVec>,val normals:List<RailVec>,val edges:List<RailVec>)
    private fun hull(p:Piece)=Hull(p,p.local.map{p.p+p.rotate(it)},p.normals.map{p.rotate(it)},p.edges.map{p.rotate(it)})
    private data class Contact(val normal:RailVec,val penetration:Double,val point:RailVec)
    private fun contact(a:Hull,b:Hull):Contact?{
        var best=Double.POSITIVE_INFINITY;var normal=X
        fun axis(raw:RailVec):Boolean{
            val len=raw.norm();if(len<1e-7)return true
            val n=raw*(1/len);var amin=Double.POSITIVE_INFINITY;var amax=Double.NEGATIVE_INFINITY
            var bmin=Double.POSITIVE_INFINITY;var bmax=Double.NEGATIVE_INFINITY
            for(p in a.points){val q=p.dot(n);amin=min(amin,q);amax=max(amax,q)}
            for(p in b.points){val q=p.dot(n);bmin=min(bmin,q);bmax=max(bmax,q)}
            val o1=amax-bmin;val o2=bmax-amin
            if(o1<=0||o2<=0)return false
            val overlap=min(o1,o2)
            if(overlap<best){best=overlap;normal=if(o1<o2)n*(-1.0) else n}
            return true
        }
        for(n in a.normals)if(!axis(n))return null
        for(n in b.normals)if(!axis(n))return null
        for(x in a.edges)for(y in b.edges)if(!axis(x.cross(y)))return null
        fun support(points:List<RailVec>,n:RailVec):RailVec{
            val d=points.maxOf{it.dot(n)};var sum=RailVec(0.0,0.0,0.0);var count=0
            for(p in points)if(d-p.dot(n)<.018){sum=sum+p;count++}
            return sum*(1.0/count)
        }
        return Contact(normal,best,(support(a.points,normal*(-1.0))+support(b.points,normal))*.5)
    }
    private fun clamp(v:RailVec,cap:Double):RailVec{val n=v.norm();return if(n>cap)v*(cap/n)else v}
    private fun impulse(a:Piece,b:Piece,c:Contact){
        val n=c.normal;val ra=c.point-a.p;val rb=c.point-b.p
        val rv=a.v+a.w.cross(ra)-b.v-b.w.cross(rb)
        val vn=rv.dot(n)
        val correction=n*((c.penetration-.004).coerceAtLeast(0.0)*.38)
        a.p=a.p+correction;b.p=b.p-correction
        if(vn>=0)return
        fun denominator(t:RailVec)=2+INV_I*(ra.cross(t).dot(ra.cross(t))+rb.cross(t).dot(rb.cross(t)))
        val j=(-1.26*vn/denominator(n)).coerceAtMost(10.0)
        val tangent=rv-n*vn;val len=tangent.norm()
        val friction=if(len>1e-8){val t=tangent*(1/len);t*((-len/denominator(t)).coerceIn(-j*.38,j*.38))}else X*0.0
        val f=n*j+friction
        a.v=a.v+f;b.v=b.v-f
        a.w=clamp(a.w+ra.cross(f)*INV_I,24.0);b.w=clamp(b.w-rb.cross(f)*INV_I,24.0)
    }
    fun resolve(a:Piece,b:Piece):Boolean{
        if((a.p-b.p).norm()>=a.radius+b.radius)return false
        val c=contact(hull(a),hull(b))?:return false
        impulse(a,b,c);return true
    }
    fun advance(pieces:MutableList<Piece>,dt:Double,top:Double){
        for(i in pieces.indices.reversed()){
            val p=pieces[i];val old=p.p
            p.age+=dt;p.v=p.v+Y*(-12*dt);p.p=p.p+p.v*dt
            // Exponential rotation of orthonormal basis (Rodrigues).
            val speed=p.w.norm()
            if(speed>1e-7){
                val axis=p.w*(1/speed);val angle=speed*dt;val c=cos(angle);val s=sin(angle)
                fun rotate(v:RailVec)=v*c+axis.cross(v)*s+axis*(axis.dot(v)*(1-c))
                p.x=rotate(p.x).unit();val yy=rotate(p.y);p.y=(yy-p.x*yy.dot(p.x)).unit();p.z=p.y.cross(p.x)*(-1.0)
                // The authored basis has x cross y = z.
                p.z=p.x.cross(p.y).unit()
            }
            val r=hypot(p.p.x,p.p.z)
            if(r>1e-7&&r<.48+.28){
                val n=RailVec(p.p.x/r,0.0,p.p.z/r);p.p=RailVec(n.x*.76,p.p.y,n.z*.76)
                val vn=p.v.dot(n);if(vn<0)p.v=p.v-n*(1.35*vn)
            }
            val low=p.local.minOf{p.rotate(it).y}
            if(r<StackDesign.OUTER+.55&&old.y+low>=-top&&p.p.y+low< -top&&p.v.y<0){
                p.p=RailVec(p.p.x,-top-low,p.p.z);p.v=RailVec(p.v.x*.83,-p.v.y*.34,p.v.z*.83);p.w=p.w*.82
            }
            if(p.age>1.25||r>8)pieces.removeAt(i)
        }
        val sorted=pieces.sortedBy{it.p.x}
        for(i in sorted.indices){
            val a=sorted[i]
            for(j in i+1 until sorted.size){
                val b=sorted[j]
                if(b.p.x-a.p.x>2.4)break
                if(abs(a.p.y-b.p.y)>a.radius+b.radius||abs(a.p.z-b.p.z)>a.radius+b.radius)continue
                resolve(a,b)
            }
        }
    }
}
