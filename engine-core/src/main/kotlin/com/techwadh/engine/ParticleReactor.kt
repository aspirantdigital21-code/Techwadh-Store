package com.techwadh.engine

import kotlin.math.*
import kotlin.random.Random

/** Independent particle/rotating-reactor collision model. Particles do not collide with
 * each other in this prototype. Bounded arrays and a per-tick spawn budget prevent runaway.
 */
class ParticleFrame(val count:Int,val angle:Float,val limit:Int,val hits:Long,val packed:FloatArray)

class ParticleReactor : Scene<ParticleFrame> {
    override val descriptor=SceneDescriptor("multiplication-reactor","Multiplication Reactor",1)
    private val x=DoubleArray(CAPACITY); private val y=DoubleArray(CAPACITY)
    private val vx=DoubleArray(CAPACITY); private val vy=DoubleArray(CAPACITY)
    private val hue=FloatArray(CAPACITY); private val cooldown=DoubleArray(CAPACITY)
    private var random=Random(0); private var count=0; private var angle=0.0; private var hits=0L
    var limit=512
        set(value){require(value in 8..CAPACITY);field=value;count=minOf(count,value)}
    override fun reset(seed:Long){
        random=Random(seed);count=0;angle=0.0;hits=0
        repeat(6){i->
            val a=i*PI/3.0+random.nextDouble(-0.12,0.12)
            add(cos(a)*0.68,sin(a)*0.68,-cos(a)*0.48,-sin(a)*0.48)
        }
    }
    private fun add(px:Double,py:Double,dx:Double,dy:Double){
        if(count>=limit)return
        val i=count++;x[i]=px;y[i]=py;vx[i]=dx;vy[i]=dy;hue[i]=random.nextFloat();cooldown[i]=0.09
    }
    override fun step(tick:Long,dtSeconds:Double){
        require(dtSeconds.isFinite() && dtSeconds in 0.0..0.05)
        angle=(angle+dtSeconds*0.85)%(2*PI)
        val initial=count;var spawned=0
        for(i in 0 until initial){
            cooldown[i]=(cooldown[i]-dtSeconds).coerceAtLeast(0.0)
            x[i]+=vx[i]*dtSeconds;y[i]+=vy[i]*dtSeconds
            val d=hypot(x[i],y[i])
            val nx=if(d>1e-8)x[i]/d else 1.0;val ny=if(d>1e-8)y[i]/d else 0.0
            val gear=0.215+0.035*cos(12*(atan2(ny,nx)-angle))
            val radial=vx[i]*nx+vy[i]*ny
            if(d<gear+RADIUS){
                x[i]=nx*(gear+RADIUS+0.001);y[i]=ny*(gear+RADIUS+0.001)
                if(radial<0){
                    vx[i]-=2*radial*nx;vy[i]-=2*radial*ny
                    if(cooldown[i]<=0.0){
                        hits++
                        if(count<limit && spawned<16){
                            val a=atan2(ny,nx)+random.nextDouble(-0.8,0.8)
                            add(x[i]+nx*0.004,y[i]+ny*0.004,cos(a)*0.56,sin(a)*0.56);spawned++
                        }
                        cooldown[i]=0.12
                    }
                }
            }else if(d>ARENA-RADIUS){
                x[i]=nx*(ARENA-RADIUS);y[i]=ny*(ARENA-RADIUS)
                if(radial>0){vx[i]-=2*radial*nx;vy[i]-=2*radial*ny
                    // Small seeded steering toward the reactor avoids endless grazing trajectories.
                    vx[i]=vx[i]*0.85-nx*0.10;vy[i]=vy[i]*0.85-ny*0.10
                    val speed=hypot(vx[i],vy[i]).coerceAtLeast(0.001)
                    val target=speed.coerceIn(0.42,0.78);vx[i]*=target/speed;vy[i]*=target/speed
                }
            }
        }
    }
    override fun snapshot():ParticleFrame {
        val out=FloatArray(count*3)
        for(i in 0 until count){out[i*3]=x[i].toFloat();out[i*3+1]=y[i].toFloat();out[i*3+2]=hue[i]}
        return ParticleFrame(count,angle.toFloat(),limit,hits,out)
    }
    override fun close(){count=0}
    companion object {const val CAPACITY=1024;const val ARENA=0.86;const val RADIUS=0.014}
}
