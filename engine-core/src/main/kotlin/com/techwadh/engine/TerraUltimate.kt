package com.techwadh.engine

import kotlin.math.*

data class TerraV(val x:Float,val y:Float,val z:Float){
    operator fun plus(v:TerraV)=TerraV(x+v.x,y+v.y,z+v.z)
    operator fun minus(v:TerraV)=TerraV(x-v.x,y-v.y,z-v.z)
    operator fun times(f:Float)=TerraV(x*f,y*f,z*f)
    fun dot(v:TerraV)=x*v.x+y*v.y+z*v.z
    fun cross(v:TerraV)=TerraV(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x)
    fun length()=sqrt(dot(this))
    fun unit()=this*(1f/length().coerceAtLeast(.00001f))
}
data class TerraRibbon(val start:Float,val points:List<TerraV>,val normals:List<TerraV>,val triangles:FloatArray){
    /** Nearest point on the centre-of-ball path (not a pose assignment). */
    fun guide(p:TerraV,v:TerraV,r:Float):TerraCommand{
        var best=Float.POSITIVE_INFINITY;var index=0;var fraction=0f
        for(i in 0 until points.lastIndex){
            val a=points[i]+normals[i]*r;val b=points[i+1]+normals[i+1]*r;val edge=b-a
            val u=((p-a).dot(edge)/edge.dot(edge).coerceAtLeast(.00001f)).coerceIn(0f,1f)
            val err=p-(a+edge*u);val d=err.dot(err)
            if(d<best){best=d;index=i;fraction=u}
        }
        val a=points[index]+normals[index]*r;val b=points[index+1]+normals[index+1]*r
        val center=a+(b-a)*fraction;val tangent=(b-a).unit()
        val normal=(normals[index]*(1-fraction)+normals[index+1]*fraction).unit()
        val error=center-p
        val lateral=v-tangent*v.dot(tangent)
        // Magnetically assisted stunt track: force controller, gravity and actual
        // mesh contact remain active. Never writes ball position or orientation.
        val drive=tangent*((10.5f-v.dot(tangent))*5f).coerceIn(-28f,28f)
        val correction=error*34f-lateral*8f
        val gravity=TerraV(0f,9.81f,0f)
        val force=drive+correction+gravity-normal*11f
        return TerraCommand(force.x.coerceIn(-55f,55f),force.z.coerceIn(-55f,55f),ay=force.y.coerceIn(-65f,65f),guided=true)
    }
}
object TerraUltimate {
    val names=listOf("Magnetic vertical loop","Full corkscrew","Physical falling bridge","Continuous banked spline")
    fun ribbon(type:Int,start:Float):TerraRibbon{
        val points=ArrayList<TerraV>();val normalHints=ArrayList<TerraV>()
        fun point(x:Float,y:Float,z:Float,n:TerraV=TerraV(0f,1f,0f)){points.add(TerraV(x,y,start+z));normalHints.add(n)}
        fun smooth(t:Float)=t*t*(3-2*t)
        when(type){
            64->{
                // Helical lateral separation prevents entry and exit colliders
                // from overlapping at the bottom of the inverted loop.
                for(i in 0..60){val u=i/60f;point(-2.6f*smooth(u),0f,18f*u)}
                for(i in 1..160){val u=i/160f;val a=2*PI.toFloat()*u;point(-2.6f+5.2f*u,5f*(1-cos(a)),18f+5f*sin(a),TerraV(0f,cos(a),-sin(a)))}
                for(i in 1..100){val u=i/100f;point(2.6f*(1-smooth(u)),0f,18f+30f*u)}
            }
            65->{
                for(i in 0..160){val u=i/160f;val z=48f*u;val a=2*PI.toFloat()*((z-8f)/32f).coerceIn(0f,1f)
                    point(3.3f*sin(a),3.3f*(1-cos(a)),z,TerraV(-sin(a),cos(a),0f))}
            }
            67->{
                for(i in 0..160){val u=i/160f;val a=2*PI.toFloat()*u;point(2.1f*sin(a)*sin(PI.toFloat()*u),.65f*sin(a).pow(2),48f*u,TerraV(-.28f*sin(a),1f,0f))}
            }
            else->error("Unsupported ribbon")
        }
        val normals=points.indices.map{i->
            val tangent=(points[min(points.lastIndex,i+1)]-points[max(0,i-1)]).unit()
            val hint=normalHints[i];(hint-tangent*hint.dot(tangent)).unit()
        }
        val left=ArrayList<TerraV>();val right=ArrayList<TerraV>()
        for(i in points.indices){val tangent=(points[min(points.lastIndex,i+1)]-points[max(0,i-1)]).unit()
            val side=normals[i].cross(tangent).unit();val width=if(type==64)1.14f else if(type==65)1.6f else 3.1f
            left.add(points[i]-side*width);right.add(points[i]+side*width)
        }
        val vertices=FloatArray((points.size-1)*18);var k=0
        fun vertex(v:TerraV){vertices[k++]=v.x;vertices[k++]=v.y;vertices[k++]=v.z}
        for(i in 0 until points.lastIndex){vertex(left[i]);vertex(left[i+1]);vertex(right[i]);vertex(right[i]);vertex(left[i+1]);vertex(right[i+1])}
        return TerraRibbon(start,points,normals,vertices)
    }
    fun bridge(s:Float):List<TerraBox>{
        val b=ArrayList<TerraBox>()
        fun deck(a:Float,z:Float,mat:Int){b.add(TerraBox(TerraPose(0f,-.2f,s+(a+z)/2),3.4f,.2f,(z-a)/2-(if(mat==20).025f else 0f),mat,friction=.9f))}
        deck(0f,12f,0);for(i in 0..11)deck(12f+i*2f,14f+i*2f,20);deck(36f,48f,0)
        return b
    }
    /** Query current native colliders before committing to a side corridor.
     * Only dodge families participate, never override a jump or a ribbon drive. */
    internal fun refine(handle:Long,track:TerraTrack,d:TerraDesign,s:FloatArray,cmd:TerraCommand):TerraCommand{
        val m=track.module(s[2]);val local=s[2]-m.start
        if(cmd.guided||cmd.jump||s[10]<.5f||m.type !in listOf(25,27,32,41,43,50,51)||local !in 12f..27f)return cmd
        val length=min(8f,max(2f,30f-local));val y=s[1]+.18f;val r=d.radius*.85f
        val straight=TerraNative.probe(handle,s[0],y,s[2],0f,0f,length,r)
        if(straight>.85f)return cmd
        val a=TerraNative.probe(handle,s[0],y,s[2],2.5f-s[0],0f,length,r)
        val b=TerraNative.probe(handle,s[0],y,s[2],-2.5f-s[0],0f,length,r)
        val lane=if(a>b)2.5f else -2.5f
        if(max(a,b)<straight+.15f)return cmd
        return cmd.copy(ax=((lane-s[0])*14f-s[7]*6f).coerceIn(-18f,18f))
    }
    fun command(track:TerraTrack,d:TerraDesign,s:FloatArray,score:Long):TerraCommand{
        val module=track.module(s[2]);val r=track.ribbons.firstOrNull{it.start==module.start}
        if(r!=null)return r.guide(TerraV(s[0],s[1],s[2]),TerraV(s[7],s[8],s[9]),d.radius)
        val desired=TerraChaos.speed(score,d.chaos,true,true).coerceAtMost(14f)
        return TerraCommand((-s[0]*12f-s[7]*5f).coerceIn(-15f,15f),((desired-s[9])*5f).coerceIn(-15f,19f))
    }
}
