package com.techwadh.engine

import kotlin.math.*
import com.techwadh.engine.NestedCinema.V
import com.techwadh.engine.NestedCinema.Incoming
import com.techwadh.engine.NestedCinema.Camera

/** Convex extruded shapes, same-shape recursive sockets, nominal edge-contact motion.
 * All geometry is normalized to current generation. A disc tumbles face-over-face,
 * not a wheel rolling continuously on its rim. */
object ShapeNesting {
    const val MARKER=-3
    const val MOTION_V2=-4
    const val PRE_START=36
    const val LEAD=4
    data class Point(val x:Double,val z:Double)
    enum class Shape(val sides:Int,val radius:Double,val height:Double,val offset:Double){
        SQUARE(4,sqrt(0.5),1.0,PI/4),
        HEX(6,0.57,0.78,0.0),
        TRIANGLE(3,0.64,0.84,PI/2),
        DISC(64,0.55,0.44,0.0),
        OCTAGON(8,0.57,0.72,PI/8), DIAMOND(4,0.68,0.78,0.0), PENTAGON(5,0.62,0.78,PI/2),
        STAR(10,0.66,0.74,PI/2), CROSS(12,0.66,0.74,0.0);
        val outline=when(name){
            "DIAMOND"->listOf(Point(0.68,0.0),Point(0.0,0.43),Point(-0.68,0.0),Point(0.0,-0.43))
            "CROSS"->listOf(Point(.21,-.59),Point(.21,-.21),Point(.59,-.21),Point(.59,.21),Point(.21,.21),Point(.21,.59),Point(-.21,.59),Point(-.21,.21),Point(-.59,.21),Point(-.59,-.21),Point(-.21,-.21),Point(-.21,-.59))
            else->List(sides){i->val r=if(name=="STAR"&&i%2==1)radius*0.48 else radius;Point(r*cos(offset+i*2*PI/sides),r*sin(offset+i*2*PI/sides))}
        }
    }
    fun shape(variant:Int)=when(ShapeDesign.decode(variant).preset){6->Shape.HEX;7->Shape.TRIANGLE;8->Shape.DISC;9->Shape.OCTAGON;10->Shape.DIAMOND;11->Shape.PENTAGON;12->Shape.STAR;13->Shape.CROSS;else->Shape.SQUARE}
    fun shapeAt(variant:Int,stage:Long):Shape {
        return shape(stageVariant(variant,stage))
    }
    fun stageVariant(variant:Int,stage:Long):Int{
        val d=ShapeDesign.decode(variant)
        if(d.mode!=1&&d.mode!=5)return variant
        val start=ShapeDesign.shapePresets.indexOf(if(d.preset in 0..4)0 else d.preset).coerceAtLeast(0)
        val shift=if(d.mode==1)stage else {
            // Deterministic seeded permutation per nine-generation block.
            // Index zero stays selected; the other eight are shuffled, avoiding repeats at boundaries.
            val index=Math.floorMod(stage,9L).toInt()
            val order=IntArray(9){it}
            var seed=Math.floorDiv(stage,9L)*-7046029254386353131L+d.preset
            for(k in 8 downTo 2){
                seed=(seed xor (seed ushr 30))*-4658895280553007687L
                seed=(seed xor (seed ushr 27))*-7723592293110705685L
                seed=seed xor (seed ushr 31)
                val j=1+Math.floorMod(seed,k.toLong()).toInt()
                val value=order[k];order[k]=order[j];order[j]=value
            }
            order[index].toLong()
        }
        return d.copy(preset=ShapeDesign.shapePresets[Math.floorMod(start.toLong()+shift,9L).toInt()],mode=0).encode()
    }
    fun stageSteps(variant:Int)=if(ShapeDesign.decode(variant).mode in listOf(1,5))4 else mainSteps(variant)
    fun mainSteps(variant:Int)=if(shape(variant)==Shape.SQUARE)3 else 4
    fun dir(v:Int,s:Long):NestedCinema.Direction{
        val config=ShapeDesign.decode(v)
        val sign=if(s%2L==0L)1 else -1
        return when(config.movement){
            1->NestedCinema.Direction(1,0);2->NestedCinema.Direction(-1,0)
            3->NestedCinema.Direction(0,1);4->NestedCinema.Direction(0,-1)
            5->NestedCinema.Direction(sign,0);6->NestedCinema.Direction(0,sign)
            7->listOf(NestedCinema.Direction(1,0),NestedCinema.Direction(0,1),NestedCinema.Direction(-1,0),NestedCinema.Direction(0,-1))[Math.floorMod(s,4L).toInt()]
            else->NestedCinema.direction(config.preset,s)
        }
    }
    data class Roll(val incoming:Incoming,val completed:Int)
    private data class Support(val front:Double,val bottom:Double)
    private fun support(shape:Shape,d:NestedCinema.Direction,quarter:Int):Support{
        val lo=shape.outline.minOf{it.x*d.x+it.z*d.z}
        val hi=shape.outline.maxOf{it.x*d.x+it.z*d.z}
        val h=shape.height/2
        return when(Math.floorMod(quarter,4)){
            0->Support(hi,-h);1->Support(h,lo);2->Support(-lo,-h);else->Support(h,-hi)
        }
    }
    /** Rotate the projected support rectangle about its actual leading bottom edge.
     * The rectangle is the projection of the convex prism onto the travel/vertical plane. */
    fun pose(v:Int,stage:Long,start:Int,steps:Int,progress:Double,size:Double=1.0,continuous:Boolean=false):Roll{
        require(start>=steps&&steps>0&&size>0)
        val sh=shape(stageVariant(v,stage));val d=dir(v,stage)
        val t=progress.coerceIn(0.0,1.0)*steps
        val completed=floor(t).toInt().coerceAtMost(steps)
        val remaining=start-completed
        var x=0.0
        for(q in 1..remaining){val p=support(sh,d,q);x-=p.front-p.bottom}
        val sup=support(sh,d,remaining)
        val a=if(completed==steps)0.0 else (if(continuous)contactEase(t-completed) else NestedCube.smooth(t-completed))*PI/2
        x+=sup.front*(1-cos(a))-sup.bottom*sin(a)
        val y=-sup.bottom*cos(a)+sup.front*sin(a)
        return Roll(Incoming(V(x*d.x*size,y*size,x*d.z*size),-d.z.toFloat(),d.x.toFloat(),(remaining*90-a*180/PI).toFloat(),size),completed)
    }
    // Nonzero derivative at contacts; the last downward velocity is carried into the seat.
    fun contactEase(t:Double):Double {val x=t.coerceIn(0.0,1.0);return 0.65*x+0.35*NestedCube.smooth(x)}
    fun seatEase(t:Double,slope:Double):Double {
        val x=t.coerceIn(0.0,1.0)
        return NestedCube.smooth(x)+slope.coerceIn(0.0,2.0)*x*(1-x)*(1-x)
    }
    fun seatSlope(v:Int,stage:Long,steps:Int):Double{
        val sh=shapeAt(v,stage);val p=support(sh,dir(v,stage),1)
        return (-p.bottom)*PI/2*steps/NestedCube.APPROACH*0.65*NestedCube.SEAT/sh.height
    }
    fun frame(time:Double,variant:Int,dwell:Double,continuous:Boolean=false):CubeFrame{
        val duration=NestedCube.APPROACH+NestedCube.SEAT+dwell+NestedCube.ZOOM
        val stage=floor(time/duration).toLong()
        val local=(time-stage*duration).coerceAtLeast(0.0)
        val steps=if(continuous)stageSteps(variant) else mainSteps(variant)
        val base=stage*(steps+LEAD)
        val h=(if(continuous)shapeAt(variant,stage) else shape(variant)).height/2
        val d=dir(variant,stage)
        var a=Incoming(V(0.0,h,0.0),-d.z.toFloat(),d.x.toFloat(),0f,1.0)
        var phase="Rolling";var p=0f;var fits=stage;var rolls=base
        when{
            local<NestedCube.APPROACH->{p=(local/NestedCube.APPROACH).toFloat();val roll=pose(variant,stage,steps,steps,p.toDouble(),continuous=continuous);a=roll.incoming;rolls+=roll.completed}
            local<NestedCube.APPROACH+NestedCube.SEAT->{phase="Fit";p=((local-NestedCube.APPROACH)/NestedCube.SEAT).toFloat();a=a.copy(center=V(0.0,h*(1-2*(if(continuous)seatEase(p.toDouble(),seatSlope(variant,stage,steps)) else NestedCube.smooth(p.toDouble()))),0.0));rolls+=steps}
            local<NestedCube.APPROACH+NestedCube.SEAT+dwell->{phase="Fitted";p=((local-NestedCube.APPROACH-NestedCube.SEAT)/dwell).coerceIn(0.0,1.0).toFloat();a=a.copy(center=V(0.0,-h,0.0));fits++;rolls+=steps}
            else->{phase="Zoom";p=((local-NestedCube.APPROACH-NestedCube.SEAT-dwell)/NestedCube.ZOOM).coerceIn(0.0,1.0).toFloat();a=a.copy(center=V(0.0,-h,0.0));fits++;rolls+=steps+pose(variant,stage+1,steps+LEAD,LEAD,p.toDouble(),continuous=continuous).completed}
        }
        return CubeFrame(a.center.x.toFloat(),a.center.y.toFloat(),a.center.z.toFloat(),a.axisX,a.axisZ,a.angle,variant,rolls,fits,phase,0,0,stage,0,if(continuous)MOTION_V2 else MARKER,p,false)
    }
    fun successor(f:CubeFrame):Incoming{
        val continuous=f.trackD==MOTION_V2
        val start=(if(continuous)stageSteps(f.variant) else mainSteps(f.variant))+LEAD
        return if(f.phase=="Zoom")pose(f.variant,f.stage+1,start,LEAD,f.local.toDouble(),NestedCube.RATIO.toDouble(),continuous).incoming
        else pose(f.variant,f.stage+1,PRE_START,PRE_START-start,ViewerCinema.preProgress(ViewerCinema.phase(f)),NestedCube.RATIO.toDouble(),continuous).incoming
    }
    /** Actual transformed vertices, rather than conservative cubic proxy, for portrait framing. */
    fun corners(v:Int,a:Incoming):List<V>{
        val sh=shape(v);val theta=a.angle*PI/180;val c=cos(theta);val s=sin(theta)
        val axis=V(a.axisX.toDouble(),0.0,a.axisZ.toDouble())
        return sh.outline.flatMap{p->listOf(-sh.height/2,sh.height/2).map{y->
            val q=V(p.x,y,p.z)
            val cross=V(-axis.z*q.y,axis.z*q.x-axis.x*q.z,axis.x*q.y)
            a.center+(q*c+cross*s+axis*(axis.dot(q)*(1-c)))*a.size
        }}
    }
    private fun cavity(v:Int,size:Double)=shape(v).outline.map{V(it.x*size,0.0,it.z*size)}
    private fun safety(target:V,az:Double,distance:Double,points:List<V>,aspect:Double):Camera{
        val basis=Camera(target,az,1.0)
        var d=distance
        for(p in points){val q=p-target;d=max(d,q.dot(basis.back)+max(abs(q.dot(basis.right))/(NestedCinema.TAN*aspect*0.81),abs(q.dot(basis.up))/(NestedCinema.TAN*0.81)))}
        return Camera(target,az,d)
    }
    fun camera(f:CubeFrame,aspect:Double):Camera{
        require(aspect>0)
        val p=ViewerCinema.phase(f);val az=ViewerCinema.azimuth(ShapeDesign.decode(f.variant).preset,f.stage,p)
        val main=NestedCinema.active(f);val next=successor(f)
        val current=if(f.trackD==MOTION_V2)stageVariant(f.variant,f.stage) else f.variant
        val following=if(f.trackD==MOTION_V2)stageVariant(f.variant,f.stage+1) else f.variant
        val start=max(7.5,5.6/aspect);val middle=start*0.87
        val a=V(main.center.x*0.46,0.0,main.center.z*0.46)
        val b=V(next.center.x*0.46,0.0,next.center.z*0.46)
        val q=NestedCube.smooth(f.local.toDouble())
        val target=when(f.phase){"Fitted"->a+(b-a)*q;"Zoom"->b;else->a}
        val dist=when(f.phase){"Rolling"->start+(middle-start)*q;"Zoom"->middle*(start*NestedCube.RATIO/middle).pow(q);else->middle}
        val points=ArrayList<V>()
        when(f.phase){
            "Zoom"->{points.addAll(corners(following,next));points.addAll(cavity(following,NestedCube.RATIO.toDouble()));points.addAll(corners(current,main).map{it*(1-q)});points.addAll(cavity(current,1-q))}
            "Fitted"->{points.addAll(corners(current,main));points.addAll(cavity(current,1.0));points.addAll(corners(following,next).map{it*q});points.addAll(cavity(following,NestedCube.RATIO.toDouble()))}
            else->{points.addAll(corners(current,main));points.addAll(cavity(current,1.0))}
        }
        return safety(target,az,dist,points,aspect)
    }
}
