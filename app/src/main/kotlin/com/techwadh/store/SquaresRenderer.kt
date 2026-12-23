package com.techwadh.store

import android.graphics.Color
import android.graphics.Bitmap
import java.util.concurrent.atomic.AtomicReference
import android.opengl.GLES30 as G
import android.opengl.GLSurfaceView
import com.techwadh.engine.StudioSession
import com.techwadh.engine.SquareFrame
import com.techwadh.engine.FountainFrame
import com.techwadh.engine.FractalFrame
import com.techwadh.engine.StackFrame
import com.techwadh.engine.DominoFrame
import com.techwadh.engine.CompressionFrame
import com.techwadh.engine.CompressionDesign
import com.techwadh.engine.OdysseyDesign
import com.techwadh.engine.OdysseyFrame
import com.techwadh.engine.TerraDesign
import com.techwadh.engine.SliceFrame
import com.techwadh.engine.TerraFrame
import com.techwadh.engine.CubeFrame
import com.techwadh.engine.RailFrame
import com.techwadh.engine.ParticleFrame
import com.techwadh.engine.ParticleReactor
import com.techwadh.engine.ReactorProfile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** GL thread owns simulation and GPU objects. Context recreation rebuilds all objects.
 * A single instanced draw generates every tile without per-tile CPU allocation.
 */
class SquaresRenderer(initialId:String, private val report: (String, String, String) -> Unit) : GLSurfaceView.Renderer {
    private val initialSceneId=initialId
    private data class Still(val w:Int,val h:Int,val callback:(Result<Bitmap>)->Unit)
    private val still=AtomicReference<Still?>(null)
    fun requestStill(w:Int,h:Int,callback:(Result<Bitmap>)->Unit){still.set(Still(w,h,callback))}
    fun cancelStill(){still.set(null)}
    private var painter:ScenePainter?=null
    private var variant=0
    private var width=1;private var height=1
    private var last=0L;private var lastReport=0L
    private var gpu="";private var failure="";private var look=StudioLook()
    private var sampleStart=0L;private var sampleFrames=0;private var sampleWorst=0.0
    private var stats="";private var reportedDepth=-1
    private var simMs=0.0;private var submitMs=0.0;private var captureMs=0.0;private var stageSamples=0
    fun setLook(value:StudioLook){look=value}
    fun setVariant(value:Int){variant=when(StudioRuntime.state().id){"cube-continuum"->if(com.techwadh.engine.ShapeDesign.valid(value))value else 0;"helix-railway"->if(com.techwadh.engine.RailDesign.valid(value))value else 100;"domino-cascade"->if(com.techwadh.engine.DominoDesign.valid(value))value else com.techwadh.engine.DominoDesign().encode();"chromatic-compression"->if(CompressionDesign.valid(value))value else CompressionDesign().encode();"scale-odyssey"->if(OdysseyDesign.valid(value))value else OdysseyDesign().encode();"terra-roll"->if(TerraDesign.valid(value))value else TerraDesign().encode();"slice-forge"->value.coerceIn(0,5);else->value.coerceIn(0,4)};StudioRuntime.variant(variant);last=0}
    fun odysseySeek(cuts:Int){StudioRuntime.odysseySeek(cuts);last=0}
    fun odysseyCut(direction:Int){StudioRuntime.odysseyCut(direction);last=0}
    fun setPlaying(value:Boolean){StudioRuntime.play(value);last=0}
    fun setDepth(value:Int){StudioRuntime.parameter(value);last=0}
    fun setSpeed(value:Double){StudioRuntime.speed(value)}
    fun reset(){StudioRuntime.reset();last=0}
    fun select(id:String){StudioRuntime.select(id);reportedDepth=-1;resumeClock()}
    fun closeScene()=Unit
    fun resumeClock(){last=0;sampleStart=0;sampleFrames=0;sampleWorst=0.0;simMs=0.0;submitMs=0.0;captureMs=0.0;stageSamples=0}
    override fun onSurfaceCreated(gl:GL10?,config:EGLConfig?){
        last=0;lastReport=0;failure="";sampleStart=0;sampleFrames=0;sampleWorst=0.0;stats="";reportedDepth=-1
        gpu=(G.glGetString(G.GL_RENDERER)?:"Unknown GPU")+" | "+(G.glGetString(G.GL_VERSION)?:"")
        // Previous handles belong to the lost context: do not delete them in the new context.
        painter=null
        val p=ScenePainter(preview=true)
        try{p.initialize();painter=p}catch(e:Exception){p.close();failure="Renderer error: "+e.message}
    }
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width=w.coerceAtLeast(1); height=h.coerceAtLeast(1)
        G.glViewport(0,0,width,height)
    }
    override fun onDrawFrame(gl: GL10?) {
        val now=System.nanoTime()
        val elapsed=if(last==0L||painter==null)0L else (now-last).coerceAtLeast(0)
        if (last != 0L) {
            if (sampleStart == 0L) sampleStart = last
            sampleFrames++
            sampleWorst = maxOf(sampleWorst, (now-last)/1e6)
            if (now-sampleStart >= 1_000_000_000L) {
                val fps=sampleFrames*1e9/(now-sampleStart)
                stats=java.lang.String.format(java.util.Locale.US,"%.1f callback fps · max %.1f ms",fps,sampleWorst)
                if(stageSamples>0)stats+=java.lang.String.format(java.util.Locale.US," · CPU sim %.1f / submit %.1f / capture %.1f ms",simMs/stageSamples,submitMs/stageSamples,captureMs/stageSamples)
                simMs=0.0;submitMs=0.0;captureMs=0.0;stageSamples=0
                sampleStart=now; sampleFrames=0; sampleWorst=0.0
            }
        }
        last=now
        val simStart=System.nanoTime();val frame=StudioRuntime.frame(elapsed,false);val simEnd=System.nanoTime()
        try{painter?.draw(frame,width,height,look,variant)?:run{G.glClearColor(0.025f,0.04f,0.075f,1f);G.glClear(G.GL_COLOR_BUFFER_BIT)}}catch(e:Exception){failure="Renderer error: "+e.message;G.glDisable(G.GL_DEPTH_TEST);G.glClearColor(0.025f,0.04f,0.075f,1f);G.glClear(G.GL_COLOR_BUFFER_BIT)}
        val submitEnd=System.nanoTime()
        if(failure.isEmpty()&&painter!=null)LiveCapture.offer(frame,look,variant,now)
        if(frame is StackFrame||frame is TerraFrame||frame is SliceFrame){simMs+=(simEnd-simStart)/1e6;submitMs+=(submitEnd-simEnd)/1e6;captureMs+=(System.nanoTime()-submitEnd)/1e6;stageSamples++}
        still.getAndSet(null)?.let{request->
            val result=runCatching{check(failure.isEmpty()){failure};FrozenPreview.render(checkNotNull(painter),frame,look,variant,request.w,request.h)}
            request.callback(result)
        }
        val metric=when(frame){is SquareFrame->frame.depth;is ParticleFrame->frame.count;is CubeFrame->frame.rolls.toInt();is RailFrame->frame.joints.toInt();is FountainFrame->frame.impacts.toInt();is FractalFrame->(frame.depth*10).toInt();is StackFrame->frame.score;is DominoFrame->frame.impacts.toInt();is CompressionFrame->(frame.hits+frame.breaks).toInt();is OdysseyFrame->frame.cuts;is TerraFrame->frame.score.coerceAtMost(Int.MAX_VALUE.toLong()).toInt();is SliceFrame->frame.cuts.coerceAtMost(Int.MAX_VALUE.toLong()).toInt();else->0}
        if(metric!=reportedDepth && now-lastReport>=100_000_000L || now-lastReport>=500_000_000L){
            lastReport=now;reportedDepth=metric
            val title=when(frame){
                is SquareFrame->java.text.NumberFormat.getIntegerInstance().format(frame.count)+" tiles  ·  Level "+frame.depth
                is ParticleFrame->java.text.NumberFormat.getIntegerInstance().format(frame.count)+" / "+frame.limit+" particles  ·  "+frame.hits+" hits"
                is SliceFrame->frame.label
                is TerraFrame->frame.label
                is OdysseyFrame->frame.label
                is CompressionFrame->frame.label
                is DominoFrame->frame.label
                is StackFrame->frame.label
                is FractalFrame->frame.label
                is FountainFrame->java.lang.String.format(java.util.Locale.US,"%.1f m drop · %d marbles · %d launches",frame.height,frame.count,if(frame.mechanical)frame.launches else frame.impacts)
                is RailFrame->java.lang.String.format(java.util.Locale.US,"%d wagons · %.1f km/h · %d turns",frame.wagons,frame.velocity*3.6,frame.turns)
                is CubeFrame->{
                    val mode=if(frame.trackD==com.techwadh.engine.ShapeNesting.MOTION_V2)com.techwadh.engine.ShapeDesign.decode(frame.variant).mode else 0
                    when(mode){
                        2->"${frame.rolls} pieces · ${frame.fits} assemblies"
                        3->"${frame.rolls} turns · ${frame.fits} releases"
                        4->"${frame.rolls} rolls · ${frame.fits} fits · Dual"
                        else->"${frame.rolls} rolls · ${frame.fits} fits · ${frame.phase}"
                    }
                }
                else->""
            }
            report(StudioRuntime.state().id,title,if(failure.isEmpty())gpu+"\n"+stats+(if(frame is StackFrame)" · debris "+frame.debris.size/7 else "") else failure)
        }
    }
}
