package com.techwadh.engine

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.*

/** Three original, numerically searched Mandelbrot routes. The offsets are
 * normalized by the span at each knot, relative to an 80-digit orbit anchor.
 * No raster data is stored. Route 3/4 are conjugate orientations of 0/1. */
object FractalRoutes {
    const val LIMIT=2400
    const val CHAPTER_DEPTH=27.5
    const val OVERLAP=1.0
    const val BASE=5.6
    val rates=listOf(.20,.30,.40,.60,.80)
    val names=listOf("Seahorse expedition","Spiral labyrinth","Coral crown","Mirrored seahorse","Inverted labyrinth")
    data class Route(val re:String,val im:String,val initial:Double,val offsets:DoubleArray)
    private fun data(s:String)=s.trim().split(Regex("[,\\s]+")).map{it.toDouble()}.toDoubleArray()
    val routes=listOf(
        Route("-0.74364504261831865070951098021851395650348927599717485204631025447","0.13182738536412979425985848456384439700024759689026415919388886852",.0001,data("""
          .0115558117,-.014811588,.175779827,-.0907149262,.100683058,-.309052743,-.0556466439,.110911389,-.0840620397,.0817355604,.188614794,.126106706,-.0744149848,-.0189241327,-.0675421009,-.0125041724,.209663193,.261077732,.0939722087,.171955187,.0573332251,.0700859397,.0419991342,.0884652953,.085993074,-.208944304,.104611258,-.199332213,-.19088771,-.122435478,.000676096594,-.00726160428,-.022369005,.0807960547,.126603515,-.159187118,-.0149496551,.0320586111,-.0362639073,.00646888858,-.0956668142,-.0315822247,-.18200118,-.22488002,-.0948983298,.173182064,-.00918663873,-.0312101576,.00984022352,.166985406,-.115722656,.030327691,.101996528,-.118489583,.121527778,-.142361111,0,0
        """)),
        Route("-0.74584835410810952135506031524850803301541456768610132957239337889","0.11387835655155964099673903978956320463030783258399331941196117793",.004,data("""
          .137088527,-.294589138,.0133748829,.171064675,.0236657298,.174072953,-.171785273,-.0240830441,-.17983774,-.0537754637,-.0220352557,-.0690925988,-.0929487122,.252814765,.00641030253,.0502958989,-.143162024,-.180966142,-.117518416,-.0310624694,.0320748951,-.109610866,.00659916104,.0953352922,.136126622,-.209539885,.00567963998,-.148541299,-.149007325,.117225164,.0579414031,.29891242,-.119802109,-.0809228592,-.20841687,.0470615707,-.0840016276,.293159232,-.0331241321,.206384967,-.0705486122,-.0433647086,-.0921666755,-.096917669,-.209555626,-.136452463,.0179994371,-.00828637017,.116217719,-.260735406,-.15359158,-.00254991319,-.08984375,-.0481770833,-.0243055556,-.0243055556,0,0
        """)),
        Route("-0.095649685899677522275987519992350307045085164286626494189686869723","0.95900015451004487421422689719229868021302262048506331987076359237",.025,data("""
          -.217867118,-.108545748,-.159603609,.103856238,-.137939986,-.0302612076,.0909245559,.174577005,-.0226035525,-.0200506227,.0136160248,.034039463,-.0855162462,-.199906518,.0658700302,-.0159188099,-.00081753617,-.0440171455,.076793044,-.102137164,-.0245445371,-.0670973149,-.00191185238,.0465548145,-.0986281524,.0668829601,-.15013633,.00728590336,-.0622017533,.0305094491,.0301637515,.327408926,-.00868998788,-.019617479,-.0972976808,.0930601676,-.0839370019,-.0610742144,.0785039848,-.18303816,.155809656,-.158749721,.0520328018,-.408886658,.110706859,-.0766488181,.0800993178,.0256983439,-.109205458,.0111423069,-.123643663,-.327528212,.149739583,-.259114583,-.107638889,-.211805556,0,0
        """))
    )
    data class Orbit(val xy:FloatArray,val size:Int)
    private val orbits=HashMap<Int,Orbit>()
    @Synchronized fun orbit(index:Int):Orbit=orbits.getOrPut(index){
        val r=routes[index];val mc=MathContext(80);val cr=BigDecimal(r.re,mc);val ci=BigDecimal(r.im,mc)
        val two=BigDecimal(2);var x=BigDecimal.ZERO;var y=BigDecimal.ZERO
        val out=FloatArray((LIMIT+1)*2);var count=1
        for(i in 1..LIMIT){
            val nx=x.multiply(x,mc).subtract(y.multiply(y,mc),mc).add(cr,mc)
            y=x.multiply(y,mc).multiply(two,mc).add(ci,mc);x=nx
            out[2*i]=x.toFloat();out[2*i+1]=y.toFloat();count=i+1
            if(hypot(out[2*i].toDouble(),out[2*i+1].toDouble())>16.0)break
        }
        check(count>=2&&out.take(count*2).all{it.isFinite()})
        Orbit(out,count)
    }
    private fun smooth(x:Double):Double{val u=x.coerceIn(0.0,1.0);return u*u*(3-2*u)}
    fun travel(seconds:Double,rate:Int):Double{
        val t=seconds.coerceAtLeast(0.0)
        return rates[rate]*(t-.8*(1-exp(-t/.8))+5*smooth(t/8))
    }
    data class View(val route:Int,val depth:Double,val span:Double,val x:Double,val y:Double,val angle:Double,val mirror:Boolean,val iterations:Int)
    data class Shot(val current:View,val previous:View?,val mix:Double,val chapter:Long)
    fun view(variant:Int,chapter:Long,depth:Double):View{
        val ri=((variant%3+chapter%3)%3).toInt()
        val r=routes[ri];val d=depth.coerceIn(0.0,CHAPTER_DEPTH)
        val span=BASE*10.0.pow(-d);val initialDepth=log10(BASE/r.initial)
        val m=if(d<initialDepth){
            // Opening: whole Mandelbrot, followed by an authored camera approach.
            // Move center in world units, then divide by CURRENT span.
            val u=smooth((d/initialDepth).coerceAtMost(1.0))
            val startX=-.5-r.re.toDouble();val startY=-r.im.toDouble()
            // The broad opening shifts toward the target before the field gets narrow.
            val f=1-smooth((d/.8).coerceAtMost(1.0))
            val ox=startX*f+r.offsets[0]*r.initial*u
            val oy=startY*f+r.offsets[1]*r.initial*u
            Pair(ox/span,oy/span)
        }else{
            val q=((d-initialDepth)/log10(8.0)).coerceIn(0.0,28.0)
            val k=floor(q).toInt().coerceAtMost(27);val u=smooth(q-k)
            val s=r.initial/8.0.pow(k)
            Pair((r.offsets[2*k]*s*(1-u)+r.offsets[2*k+2]*(s/8)*u)/span,
                 (r.offsets[2*k+1]*s*(1-u)+r.offsets[2*k+3]*(s/8)*u)/span)
        }
        val level=((d-initialDepth)/log10(8.0)).coerceAtLeast(0.0)
        val iterations=(450+75*level).roundToInt().coerceIn(450,LIMIT)
        val angle=.13*sin(d*.54+ri*.8)*(1-exp(-d))
        return View(ri,d,span,m.first,m.second,angle,variant>=3,iterations)
    }
    fun shot(variant:Int,seconds:Double,rate:Int):Shot{
        val t=travel(seconds,rate);val length=CHAPTER_DEPTH-OVERLAP
        val chapter=floor(t/length).toLong();val d=t-chapter*length
        val current=view(variant,chapter,d)
        val old=if(chapter>0&&d<OVERLAP)view(variant,chapter-1,length+d)else null
        return Shot(current,old,if(old==null)1.0 else smooth(d/OVERLAP),chapter)
    }
    /** Reference for tests, follows nonperiodic GPU orbit/rebasing. */
    fun escape(v:View,px:Double,py:Double):Int{
        val o=orbit(v.route);val cx=(v.x+px)*v.span;val cy=(v.y+py)*v.span
        var dx=0.0;var dy=0.0;var k=0
        for(i in 1..v.iterations){
            val x=o.xy[k*2].toDouble();val y=o.xy[k*2+1].toDouble()
            val nx=2*(x*dx-y*dy)+dx*dx-dy*dy+cx
            dy=2*(x*dy+y*dx)+2*dx*dy+cy;dx=nx;k++
            val zx=o.xy[k*2]+dx;val zy=o.xy[k*2+1]+dy
            if(zx*zx+zy*zy>256)return i
            if(k>=o.size-1||max(abs(zx),abs(zy))<max(abs(dx),abs(dy))){dx=zx;dy=zy;k=0}
        }
        return v.iterations
    }
}
