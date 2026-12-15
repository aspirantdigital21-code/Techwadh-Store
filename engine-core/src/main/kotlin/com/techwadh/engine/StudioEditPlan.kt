package com.techwadh.engine
import kotlin.math.*
/** Non-destructive ordered source clip track and independent camera track.
 * Source frames remain monotonic for streaming journal reads. */
data class StudioClip(val start:Int,val end:Int)
data class StudioShot(val at:Int,val camera:Int)
data class StudioEditPlan(val clips:List<StudioClip>,val shots:List<StudioShot>){
    val seconds=clips.sumOf{it.end-it.start}
    init{
        require(clips.isNotEmpty()&&clips.size<=32&&clips.all{it.start>=0&&it.end>it.start})
        require(clips.zipWithNext().all{(a,b)->a.end<=b.start}&&seconds in 1..3600)
        require(shots.size<=64&&shots.all{it.at in 0 until seconds&&it.camera in 0..4}&&shots.zipWithNext().all{(a,b)->a.at<b.at})
    }
    fun sourceFrame(output:Int):Int{
        require(output in 0 until seconds*30)
        var n=output
        for(c in clips){val frames=(c.end-c.start)*30;if(n<frames)return c.start*30+n;n-=frames}
        error("Clip frame outside plan")
    }
    fun cameraAt(output:Int):Int?=shots.lastOrNull{it.at*30<=output}?.camera
    companion object{
        fun parse(ranges:String,cameras:String,maxSeconds:Int):StudioEditPlan{
            require(ranges.length<=1024&&cameras.length<=1024)
            val c=ranges.split(',').map{val v=it.trim().split('-');require(v.size==2){"Use start-end clip ranges"};StudioClip(v[0].trim().toInt(),v[1].trim().toInt())}
            require(c.all{it.end<=maxSeconds}){"Clip exceeds saved recording"}
            val s=if(cameras.isBlank())emptyList()else cameras.split(',').map{val v=it.trim().split(':');require(v.size==2){"Use second:camera cut pairs"};StudioShot(v[0].trim().toInt(),v[1].trim().toInt())}
            return StudioEditPlan(c,s)
        }
        /** Original synthesized soundtrack, independent of recorded motion audio. */
        fun mix(base:ShortArray,offset:Int,rate:Int,kind:Int,gain:Float,total:Int):ShortArray{
            if(kind==0||gain<=0)return base
            val notes=intArrayOf(0,3,7,10,7,3,5,7)
            return ShortArray(base.size){i->
                val frame=offset+i;val t=frame.toDouble()/rate;val beat=t*(if(kind==1)2.25 else .75)
                val phase=beat-floor(beat);val note=notes[floor(beat).toLong().mod(8L).toInt()]
                val f=110.0*2.0.pow(note/12.0);val env=exp(-phase*4.0)*min(1.0,phase*25)
                val kick=sin(2*PI*(46*phase+4*(1-exp(-phase*12))))*exp(-phase*12)*min(1.0,phase*40)
                val pad=sin(2*PI*f*t)+.35*sin(2*PI*f*2*t)
                val wave=if(kind==1)pad*env*.56+kick*.44 else pad*.38*(.7+.3*sin(t*PI))
                val fade=min(1.0,min(frame.toDouble()/rate*4,(total-1-frame).toDouble()/rate*4)).coerceAtLeast(0.0)
                (base[i]*.82+wave*gain*10000*fade).toInt().coerceIn(-32767,32767).toShort()
            }
        }
    }
}
