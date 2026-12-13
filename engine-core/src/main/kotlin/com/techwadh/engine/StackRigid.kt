package com.techwadh.engine
import kotlin.math.*

/** Convex polyhedron SAT, world-space 3-axis angular response and friction.
 * One sequential contact per pair per substep; scalar inverse inertia is a
 * stable approximation. Debris is cosmetic and cannot injure the player. */
object StackRigid {
    private val X=RailVec(1.0,0.0,0.0);private val Y=RailVec(0.0,1.0,0.0);private val Z=RailVec(0.0,0.0,1.0)
    private const val INV_I=6.0
    private class Shape(v:Int,s:Int){
        val points=StackShape.vertices(v,s)
        val radius=points.maxOf{it.norm()}
        private fun unique(a:List<RailVec>):List<RailVec>{
            val out=ArrayList<RailVec>()
            for(n in a)if(out.none{abs(it.dot(n))>1-1e-10})out.add(n)
            return out
        }
        val normals=unique(StackShape.faces.map{StackShape.normal(points,it)})
        val edges=unique(StackShape.edges.map{(points[it[1]]-points[it[0]]).unit()})
    }
    private val shapes=Array(5){v->Array(StackShape.types(v)){s->Shape(v,s)}}
    data class Piece(var p:RailVec,var v:RailVec,var x:RailVec,var y:RailVec,var z:RailVec,var w:RailVec,
        val variant:Int,val sector:Int,val color:Float,val hazard:Boolean,var age:Double=0.0){
        fun rotate(q:RailVec)=x*q.x+y*q.y+z*q.z
        private val shape=shapes[variant][StackShape.type(variant,sector)]
        val local=shape.points
        val radius=shape.radius
        val normals=shape.normals
        val edges=shape.edges
        // Rotated LOCAL coordinates: positional correction never invalidates these.
        internal val points=DoubleArray(local.size*3)
        internal val axes=DoubleArray(normals.size*3)
        internal val directions=DoubleArray(edges.size*3)
        internal var minX=0.0;internal var maxX=0.0
        internal var minY=0.0;internal var maxY=0.0
        internal var minZ=0.0;internal var maxZ=0.0
        private fun transform(src:List<RailVec>,dst:DoubleArray){
            var k=0
            for(q in src){
                dst[k++]=x.x*q.x+y.x*q.y+z.x*q.z
                dst[k++]=x.y*q.x+y.y*q.y+z.y*q.z
                dst[k++]=x.z*q.x+y.z*q.y+z.z*q.z
            }
        }
        internal fun prepare(){
            transform(local,points);transform(normals,axes);transform(edges,directions)
            minX=points[0];maxX=minX;minY=points[1];maxY=minY;minZ=points[2];maxZ=minZ
            for(i in 3 until points.size step 3){
                minX=min(minX,points[i]);maxX=max(maxX,points[i])
                minY=min(minY,points[i+1]);maxY=max(maxY,points[i+1])
                minZ=min(minZ,points[i+2]);maxZ=max(maxZ,points[i+2])
            }
        }
    }
    fun create(v:Int,s:Int,a:Double,depth:Double,kick:Double,lift:Double,spin:Double,color:Float,hazard:Boolean):Piece{
        val x=RailVec(cos(a),0.0,sin(a));val z=RailVec(-sin(a),0.0,cos(a))
        return Piece(x*1.12+Y*(-depth),x*kick+Y*lift,x,Y,z,RailVec(spin*.41,spin*.65,spin),v,s,color,hazard)
    }
    private data class Contact(val normal:RailVec,val penetration:Double,val point:RailVec)
    /** Reused once per physics step; no lists, hulls or vectors allocated per SAT axis. */
    private class Sat {
        var best=0.0;var nx=0.0;var ny=0.0;var nz=0.0
        private var dx=0.0;private var dy=0.0;private var dz=0.0
        private fun axis(a:Piece,b:Piece,x:Double,y:Double,z:Double):Boolean{
            val sq=x*x+y*y+z*z
            if(sq<1e-14)return true
            val inv=1/sqrt(sq);val u=x*inv;val v=y*inv;val w=z*inv
            var amin=Double.POSITIVE_INFINITY;var amax=Double.NEGATIVE_INFINITY
            var bmin=Double.POSITIVE_INFINITY;var bmax=Double.NEGATIVE_INFINITY
            val ap=a.points;val bp=b.points
            for(i in ap.indices step 3){val q=ap[i]*u+ap[i+1]*v+ap[i+2]*w;amin=min(amin,q);amax=max(amax,q)}
            val offset=dx*u+dy*v+dz*w
            for(i in bp.indices step 3){val q=bp[i]*u+bp[i+1]*v+bp[i+2]*w+offset;bmin=min(bmin,q);bmax=max(bmax,q)}
            val o1=amax-bmin;val o2=bmax-amin
            if(o1<=0||o2<=0)return false
            val overlap=min(o1,o2)
            if(overlap<best){best=overlap;val sign=if(o1<o2)-1.0 else 1.0;nx=u*sign;ny=v*sign;nz=w*sign}
            return true
        }
        private fun support(p:Piece,x:Double,y:Double,z:Double):RailVec{
            val q=p.points;var d=Double.NEGATIVE_INFINITY
            for(i in q.indices step 3)d=max(d,q[i]*x+q[i+1]*y+q[i+2]*z)
            var sx=0.0;var sy=0.0;var sz=0.0;var count=0
            for(i in q.indices step 3)if(d-(q[i]*x+q[i+1]*y+q[i+2]*z)<.018){sx+=q[i];sy+=q[i+1];sz+=q[i+2];count++}
            return RailVec(p.p.x+sx/count,p.p.y+sy/count,p.p.z+sz/count)
        }
        fun contact(a:Piece,b:Piece):Contact?{
            dx=b.p.x-a.p.x;dy=b.p.y-a.p.y;dz=b.p.z-a.p.z
            val r=a.radius+b.radius
            if(dx*dx+dy*dy+dz*dz>=r*r)return null
            if(a.maxX<=b.minX+dx||a.minX>=b.maxX+dx||a.maxY<=b.minY+dy||a.minY>=b.maxY+dy||a.maxZ<=b.minZ+dz||a.minZ>=b.maxZ+dz)return null
            best=Double.POSITIVE_INFINITY
            for(i in a.axes.indices step 3)if(!axis(a,b,a.axes[i],a.axes[i+1],a.axes[i+2]))return null
            for(i in b.axes.indices step 3)if(!axis(a,b,b.axes[i],b.axes[i+1],b.axes[i+2]))return null
            for(i in a.directions.indices step 3)for(j in b.directions.indices step 3){
                val x=a.directions[i];val y=a.directions[i+1];val z=a.directions[i+2]
                val u=b.directions[j];val v=b.directions[j+1];val w=b.directions[j+2]
                if(!axis(a,b,y*w-z*v,z*u-x*w,x*v-y*u))return null
            }
            return Contact(RailVec(nx,ny,nz),best,(support(a,-nx,-ny,-nz)+support(b,nx,ny,nz))*.5)
        }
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
        a.prepare();b.prepare()
        val c=Sat().contact(a,b)?:return false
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
                p.x=rotate(p.x).unit();val yy=rotate(p.y);p.y=(yy-p.x*yy.dot(p.x)).unit()
                // The authored basis has x cross y = z.
                p.z=p.x.cross(p.y).unit()
            }
            val r=hypot(p.p.x,p.p.z)
            if(r>1e-7&&r<.48+.28){
                val n=RailVec(p.p.x/r,0.0,p.p.z/r);p.p=RailVec(n.x*.76,p.p.y,n.z*.76)
                val vn=p.v.dot(n);if(vn<0)p.v=p.v-n*(1.35*vn)
            }
            p.prepare()
            val low=p.minY
            if(r<StackDesign.OUTER+.55&&old.y+low>=-top&&p.p.y+low< -top&&p.v.y<0){
                p.p=RailVec(p.p.x,-top-low,p.p.z);p.v=RailVec(p.v.x*.83,-p.v.y*.34,p.v.z*.83);p.w=p.w*.82
            }
            if(p.age>1.25||r>8)pieces.removeAt(i)
        }
        val sorted=pieces.sortedBy{it.p.x}
        val sat=Sat()
        for(i in sorted.indices){
            val a=sorted[i]
            for(j in i+1 until sorted.size){
                val b=sorted[j]
                if(b.p.x-a.p.x>2.4)break
                if(abs(a.p.y-b.p.y)>a.radius+b.radius||abs(a.p.z-b.p.z)>a.radius+b.radius)continue
                val c=sat.contact(a,b)?:continue
                impulse(a,b,c)
            }
        }
    }
}
