package com.techwadh.engine

import kotlin.math.*

data class RailVec(val x:Double,val y:Double,val z:Double){
    operator fun plus(b:RailVec)=RailVec(x+b.x,y+b.y,z+b.z)
    operator fun minus(b:RailVec)=RailVec(x-b.x,y-b.y,z-b.z)
    operator fun times(k:Double)=RailVec(x*k,y*k,z*k)
    fun dot(b:RailVec)=x*b.x+y*b.y+z*b.z
    fun cross(b:RailVec)=RailVec(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x)
    fun norm()=sqrt(dot(this))
    fun unit():RailVec{val n=norm();require(n>1e-9);return this*(1/n)}
}
data class RailPose(val center:RailVec,val right:RailVec,val up:RailVec,val forward:RailVec)
data class RailProfile(val name:String,val radius:Double,val pitch:Double,val handedness:Int,val cruise:Double,val camera:Int){
    val slope=pitch/(2*PI)
    val arcPerRadian=hypot(radius,slope)
    val turnLength=arcPerRadian*2*PI
}
data class RailFrame(val variant:Int,val wagons:Int,val distance:Double,val velocity:Double,val joints:Long){
    init{require(RailDesign.valid(variant)&&wagons in HelixRailway.wagonCounts&&distance.isFinite()&&distance>=0&&velocity.isFinite()&&velocity>=0&&joints>=0)}
    val design get()=RailDesign.decode(variant)
    val upgraded get()=variant>=100
    val profile get()=HelixRailway.profiles[design.environment]
    val bodyLength get()=if(upgraded)listOf(2.40,2.80,3.20)[design.length] else HelixRailway.CAR_LENGTH
    val spacing get()=if(upgraded)bodyLength+.58 else HelixRailway.CAR_SPACING
    val bogieOffset get()=if(upgraded)bodyLength*.32 else HelixRailway.BOGIE_OFFSET
    val routeLength get()=if(design.route==0)profile.turnLength else RailRoutes.length(design.route)
    val turns get()=floor(distance/routeLength).toLong()
    val localDistance get()=distance-turns*routeLength
    val descent get()=distance/profile.turnLength*profile.pitch
}
data class RailCamera(val eye:RailVec,val target:RailVec)

/** Original ideal constrained railway model. Arc-length-parametric constant-radius
 * grade; gravity, rolling resistance and cruise governor. No rigid-body derailment. */
class HelixRailway:Scene<RailFrame>{
    override val descriptor=SceneDescriptor("helix-railway","Helix Railway",1)
    private var distance=0.0
    private var velocity=0.0
    var variant=0
        set(value){require(RailDesign.valid(value));if(field!=value){field=value;reset(0)}}
    var lengthIndex=2
        set(value){require(value in wagonCounts.indices);field=value}
    override fun reset(seed:Long){distance=0.0;velocity=0.0}
    override fun step(tick:Long,dtSeconds:Double){
        require(dtSeconds.isFinite()&&dtSeconds in 0.0..0.05)
        val p=profiles[RailDesign.decode(variant).environment]
        // Powered locomotive with gravitational grade assistance and continuous braking.
        val route=RailDesign.decode(variant).route
        val gravity=if(route==0)9.81*p.slope/p.arcPerRadian else -9.81*RailRoutes.bogie(route,distance).forward.y
        val drag=0.12+0.018*velocity*velocity
        val cruise=when(RailDesign.decode(variant).world){2->10.0;3->8.5;5->4.8;else->p.cruise}
        val traction=(cruise-velocity)*1.45
        val acceleration=(gravity-drag+traction).coerceIn(-3.0,2.4)
        val next=(velocity+acceleration*dtSeconds).coerceIn(0.0,cruise*1.12)
        distance+=(velocity+next)*0.5*dtSeconds
        velocity=next
    }
    override fun snapshot():RailFrame{
        val p=profiles[RailDesign.decode(variant).environment]
        return RailFrame(variant,wagonCounts[lengthIndex],distance,velocity,floor(distance/(if(RailDesign.decode(variant).route==0)p.turnLength/24 else 2.5)).toLong())
    }
    override fun close(){reset(0)}
    companion object{
        const val GAUGE=0.82
        const val CAR_SPACING=1.92
        const val CAR_LENGTH=1.64
        const val BOGIE_OFFSET=0.57
        const val WHEEL_RADIUS=0.22
        val wagonCounts=listOf(8,16,24,36,48)
        val profiles=listOf(
            RailProfile("Alpine Freight · Panorama",8.4,4.0,1,6.0,0),
            RailProfile("Copper Canyon · Chase",9.2,4.5,-1,7.0,1),
            RailProfile("Glacier Express · High angle",8.0,4.2,1,5.2,2),
            RailProfile("Neon Viaduct · Low angle",9.8,4.8,-1,7.4,3),
            RailProfile("Skyline Cargo · Orbit",10.6,5.0,1,6.8,4),
            RailProfile("Hill Station · Pine Valley",10.8,4.4,1,6.0,0),
            RailProfile("Coastal Cliffs · Ocean",11.4,4.7,-1,6.8,1),
            RailProfile("Desert Mesa · Sunset",11.8,5.1,1,6.5,2),
            RailProfile("Tropical Falls · Jungle",10.5,4.6,-1,5.8,0),
            RailProfile("Autumn Highlands · Stone Viaduct",11.0,4.8,1,6.3,4))
        /** s increases downhill. Track y is top of rail, not the ballast. */
        fun point(p:RailProfile,s:Double,radial:Double=0.0):RailVec{
            val a=p.handedness*s/p.arcPerRadian
            return RailVec((p.radius+radial)*cos(a),-s*p.slope/p.arcPerRadian,(p.radius+radial)*sin(a))
        }
        fun tangent(p:RailProfile,s:Double):RailVec{
            val a=p.handedness*s/p.arcPerRadian
            return RailVec(-p.radius*sin(a)*p.handedness,-p.slope,p.radius*cos(a)*p.handedness)*(1/p.arcPerRadian)
        }
        fun basis(center:RailVec,forward:RailVec):RailPose{
            val f=forward.unit();val r=RailVec(f.z,0.0,-f.x).unit()
            return RailPose(center,r,f.cross(r).unit(),f)
        }
        fun bogie(p:RailProfile,s:Double)=basis(point(p,s),tangent(p,s))
        /** Each car body spans the chord between independently tracked bogies. */
        fun car(p:RailProfile,s:Double,offset:Double=BOGIE_OFFSET):RailPose{
            val a=point(p,s-offset);val b=point(p,s+offset)
            return basis((a+b)*0.5,b-a)
        }
        fun carDistance(f:RailFrame,index:Int):Double{
            require(index in 0..f.wagons)
            return f.localDistance-index*f.spacing
        }
        fun camera(f:RailFrame,aspect:Double):RailCamera{
            require(aspect>0)
            if(f.design.route!=0)return RailRoutes.camera(f,aspect)
            val p=f.profile;val s=f.localDistance
            val head=point(p,s);val mid=point(p,s-f.wagons*f.spacing*.48)
            val a=p.handedness*s/p.arcPerRadian
            val radial=RailVec(cos(a),0.0,sin(a))
            val t=tangent(p,s)
            val width=max(1.0,0.95/aspect)
            if(f.design.camera!=0){
                val q=bogie(p,s);val c=bogie(p,s-f.spacing*2)
                return when(f.design.camera){
                    1->RailCamera(mid+RailVec(p.radius*2.1*width,p.radius*2.8*width,p.radius*2.1*width),mid)
                    2->RailCamera(head+q.up*1.90+q.forward*(f.bodyLength*.57),point(p,s+12)+q.up*1.5)
                    3->RailCamera(c.center+c.right*2.2+c.up*.64-c.forward*1.2,c.center+c.up*.30+c.forward*.4)
                    4->RailCamera(c.center+c.right*.62+c.up*1.36,c.center+c.right*20.0+c.forward*8.0+c.up*1.4)
                    5->RailCamera(head+q.forward*9.0+q.right*6.0+q.up*3.0,head-q.forward*3.0)
                    6->RailCamera(head+q.right*7.0+q.up*2.7,head+q.forward*8.0)
                    else->RailCamera(head+q.right*(9*cos(f.distance*.025))+q.forward*(9*sin(f.distance*.025))+q.up*5.0,head)
                }
            }
            return when(p.camera){
                1->RailCamera(head+radial*7.5+t*(-7.0)+RailVec(0.0,4.0,0.0),head+t*2.2)
                2->RailCamera(RailVec(p.radius*1.35*width,mid.y+p.radius*2.75*width,p.radius*1.65*width),RailVec(0.0,mid.y,0.0))
                3->RailCamera(head+radial*9.0+t*4.2+RailVec(0.0,1.8,0.0),head-t*2.5+RailVec(0.0,.6,0.0))
                4->{val yaw=2*PI*(f.distance/(p.turnLength*3.0)%1.0);val d=p.radius*3.1*width
                    RailCamera(RailVec(cos(yaw)*d,mid.y+p.radius*1.15*width,sin(yaw)*d),RailVec(0.0,mid.y,0.0))}
                else->RailCamera(RailVec(p.radius*2.4*width,mid.y+p.radius*.95*width,p.radius*2.1*width),RailVec(0.0,mid.y,0.0))
            }
        }
    }
}
