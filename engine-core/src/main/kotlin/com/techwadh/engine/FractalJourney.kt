package com.techwadh.engine

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.*

/** Curated preperiodic Mandelbrot boundary points, computed to 80 digits.
 * Their short periodic reference orbits are reused, not iterated with rounded
 * GPU coordinates. Pixel perturbations remain independent of absolute c. */
object FractalDesign {
    data class Target(val name:String,val re:String,val im:String,val pre:Int,val period:Int)
    val targets=listOf(
        Target("Electric dendrite","0","1",2,2),
        Target("Crystal spiral","-0.1010963638456221610257854457386225654638054428262534838769311776607808407404705842748","0.956286510809141500771096057729977435809833336510529170034314321500524659065716732527",4,1),
        Target("Sapphire branches","-0.228155493653961819214572014099126006737398351174508032379597981084415663036013066757421043","1.1151425080399373597457646363150140681887780904679546036274680334810409092946355168572572",3,1),
        Target("Golden filaments","-1.54368901269207636157085597180174798652520329765098393524080403783116867392797386648515791","0",3,1),
        Target("Cosmic petals","0.3439069959725680883955224450964639271202514333174846735793747327903233924665943277628","0.7006200202350049313227230120574501064417901566056106366805665740251025257862315267489",4,1)
    )
    val rates=listOf(.20,.40,.80,1.20,1.60)
    const val MAX_DEPTH=24.0
    const val ITERATIONS=320
    const val BASE_SPAN=5.6
    private val mc=MathContext(80)
    private val two=BigDecimal(2)
    data class Orbit(val points:FloatArray,val pre:Int,val size:Int)
    fun orbit(index:Int):Orbit{
        val t=targets[index];val cr=BigDecimal(t.re,mc);val ci=BigDecimal(t.im,mc)
        var x=BigDecimal.ZERO;var y=BigDecimal.ZERO
        val n=t.pre+t.period;val out=FloatArray(10)
        var rx=BigDecimal.ZERO;var ry=BigDecimal.ZERO
        for(i in 0 until n){
            if(i==t.pre){rx=x;ry=y}
            out[2*i]=x.toFloat();out[2*i+1]=y.toFloat()
            val nx=x.multiply(x,mc).subtract(y.multiply(y,mc),mc).add(cr,mc)
            y=x.multiply(y,mc).multiply(two,mc).add(ci,mc);x=nx
        }
        check(x.subtract(rx).abs()<BigDecimal("1e-70")&&y.subtract(ry).abs()<BigDecimal("1e-70")){"Invalid periodic target"}
        return Orbit(out,t.pre,n)
    }
    fun depth(seconds:Double,rate:Int):Double=(rates[rate]*(seconds-1.6*(1-exp(-seconds/1.6)))).coerceIn(0.0,MAX_DEPTH)
    fun span(depth:Double)=BASE_SPAN*10.0.pow(-depth)
    /** Offset expressed in screen widths relative to reference, never absolute c addition. */
    fun centerOffset(variant:Int,depth:Double):Pair<Double,Double>{
        val t=targets[variant];val fade=10.0.pow(-depth.coerceAtMost(24.0))
        return ((-.5-t.re.toDouble())/BASE_SPAN*fade) to (-t.im.toDouble()/BASE_SPAN*fade)
    }
    /** CPU reference implementation for regression tests; matches GPU rebasing. */
    fun escape(variant:Int,dcx:Double,dcy:Double):Int{
        val o=orbit(variant);var dx=0.0;var dy=0.0;var k=0
        for(i in 1..ITERATIONS){
            val x=o.points[k*2].toDouble();val y=o.points[k*2+1].toDouble()
            val nx=2*(x*dx-y*dy)+dx*dx-dy*dy+dcx
            dy=2*(x*dy+y*dx)+2*dx*dy+dcy;dx=nx
            k++;if(k==o.size)k=o.pre
            val zx=o.points[k*2]+dx;val zy=o.points[k*2+1]+dy
            if(zx*zx+zy*zy>256)return i
            if(hypot(zx,zy)<hypot(dx,dy)){dx=zx;dy=zy;k=0}
        }
        return ITERATIONS
    }
}
data class FractalFrame(val variant:Int,val rate:Int,val seconds:Double,val version:Int=1){
    init{require(variant in FractalDesign.targets.indices&&rate in FractalDesign.rates.indices&&seconds.isFinite()&&seconds>=0&&version in 1..3)}
    val depth get()=if(version==1)FractalDesign.depth(seconds,rate)else FractalRoutes.shot(variant,seconds,rate,version).current.depth
    val span get()=FractalDesign.span(depth)
    val phase get()=(seconds*.52)%1.0
    val label get()=if(version==1)java.lang.String.format(java.util.Locale.US,"Zoom 10^%.1f× · %s",depth,FractalDesign.targets[variant].name) else java.lang.String.format(java.util.Locale.US,"Zoom 10^%.1f× · Journey %d",depth,FractalRoutes.shot(variant,seconds,rate,version).chapter+1)
}
class FractalJourney:Scene<FractalFrame>{
    override val descriptor=SceneDescriptor("fractal-studio","Infinite Fractal Studio",1)
    var variant=0
    var rate=2
    private var seconds=0.0
    override fun reset(seed:Long){seconds=0.0}
    override fun step(tick:Long,dtSeconds:Double){seconds+=dtSeconds}
    override fun snapshot()=FractalFrame(variant,rate,seconds,3)
    override fun close(){}
}
