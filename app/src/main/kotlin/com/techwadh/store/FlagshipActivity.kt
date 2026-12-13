package com.techwadh.store

import android.app.Activity
import android.os.Bundle
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.opengl.Matrix
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioFocusRequest
import android.media.SoundPool
import com.google.android.filament.*
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.*
import com.techwadh.engine.FlagshipJourney
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** Isolated real Filament pilot. Existing GLES studio and export remain untouched. */
class FlagshipActivity:Activity(){
    private lateinit var surface:SurfaceView
    private lateinit var status:TextView
    private var engine:Engine?=null
    private var renderer:Renderer?=null
    private var scene:Scene?=null
    private var view:com.google.android.filament.View?=null
    private var camera:Camera?=null
    private var swap:SwapChain?=null
    private var helper:UiHelper?=null
    private var asset:FilamentAsset?=null
    private var loader:AssetLoader?=null
    private var resourceLoader:ResourceLoader?=null
    private var provider:UbershaderProvider?=null
    private var sky:Skybox?=null
    private var indirect:IndirectLight?=null
    private var sun=0;private var cameraId=0
    private val cars=IntArray(4)
    private val fish=IntArray(8);private var jets=0;private var clouds=0
    private var initialized=false;private var submerged=false;private var muted=false
    private val transform=FloatArray(16)
    private var last=0L;private var time=0.0;private var running=true;private var active=false
    private var mode=0;private var aspect=.56;private var frames=0;private var statStart=0L
    private var departure=false;private var arrival=false
    private var pool:SoundPool?=null;private var horn=0;private var bell=0;private var rolling=0;private var rollStream=0;private val ready=HashSet<Int>()
    private var focus=false;private var request:AudioFocusRequest?=null
    private val audio by lazy{getSystemService(AudioManager::class.java)}
    private val choreographer by lazy{Choreographer.getInstance()}
    private val callback=object:Choreographer.FrameCallback{
        override fun doFrame(now:Long){
            if(!active)return
            try{tick(now)}catch(t:Exception){running=false;active=false;status.text="Filament error: "+t.message;return}
            choreographer.postFrameCallback(this)
        }
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        val layout=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(0xff101a28.toInt());setPadding(8,24,8,12)}
        status=TextView(this).apply{text="Filament · loading original journey";setTextColor(Color.WHITE);textSize=15f;setPadding(8,8,8,8)}
        layout.addView(status)
        surface=SurfaceView(this);layout.addView(surface,LinearLayout.LayoutParams(-1,0,1f))
        fun controls(vararg pairs:Pair<String,()->Unit>){
            val row=LinearLayout(this)
            for((label,action) in pairs)row.addView(Button(this).apply{text=label;setOnClickListener{action()}},LinearLayout.LayoutParams(0,-2,1f))
            layout.addView(row)
        }
        controls("Play / pause" to {running=!running},"Restart" to {time=0.0;departure=false;arrival=false;running=true},"Horn" to {sound(horn)})
        controls("Camera" to {mode=(mode+1)%4},"Sound" to {muted=!muted;if(muted)stopRolling()},"Back" to {finish()})
        setContentView(layout)
        try{initialize();initialized=true;initAudio()}catch(t:Exception){status.text="Filament initialization failed: "+t.message;running=false}
        catch(t:LinkageError){status.text="Filament native library unavailable: "+t.message;running=false}
    }
    private fun initialize(){
        Gltfio.init()
        val e=Engine.create(Engine.Backend.OPENGL);engine=e
        val r=e.createRenderer();renderer=r
        val s=e.createScene();scene=s
        val v=e.createView();view=v;v.scene=s
        cameraId=EntityManager.get().create()
        val c=e.createCamera(cameraId);camera=c;v.camera=c;c.setExposure(16f,1f/125f,100f)
        v.antiAliasing=com.google.android.filament.View.AntiAliasing.FXAA
        v.ambientOcclusionOptions=v.ambientOcclusionOptions.apply{enabled=true}
        val sk=Skybox.Builder().color(.28f,.49f,.72f,1f).build(e);sky=sk;s.skybox=sk
        val ibl=IndirectLight.Builder().irradiance(1,floatArrayOf(.42f,.46f,.52f)).intensity(24000f).build(e);indirect=ibl;s.indirectLight=ibl
        sun=EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL).color(1f,.94f,.83f).intensity(85000f).direction(-.48f,-.82f,-.30f).castShadows(true).build(e,sun)
        s.addEntity(sun)
        val p=UbershaderProvider(e);provider=p
        val al=AssetLoader(e,p,EntityManager.get());loader=al
        val rl=ResourceLoader(e,true);resourceLoader=rl
        val bytes=assets.open("flagship.glb").use{it.readBytes()}
        val buffer=ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder());buffer.put(bytes).flip()
        val model=checkNotNull(al.createAsset(buffer));asset=model
        rl.loadResources(model)
        fun entity(name:String):Int{val id=model.getFirstEntityByName(name);check(id!=0);return e.transformManager.getInstance(id).also{check(it!=0)}}
        for(i in cars.indices)cars[i]=entity("Train"+i)
        for(i in fish.indices)fish[i]=entity("Fish"+i)
        jets=entity("FountainJets");clouds=entity("CloudBank")
        model.releaseSourceData();s.addEntities(model.entities)
        val ui=UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK);helper=ui
        ui.renderCallback=object:UiHelper.RendererCallback{
            override fun onNativeWindowChanged(window:Surface){swap?.let{e.destroySwapChain(it)};swap=e.createSwapChain(window)}
            override fun onDetachedFromSurface(){swap?.let{e.destroySwapChain(it)};e.flushAndWait();swap=null}
            override fun onResized(w:Int,h:Int){aspect=w.toDouble()/h.coerceAtLeast(1);v.viewport=Viewport(0,0,w,h);c.setProjection(51.0,aspect,.1,180.0,Camera.Fov.VERTICAL)}
        }
        ui.attachTo(surface)
    }
    private fun initAudio(){
        val attrs=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val p=SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attrs).build();pool=p
        p.setOnLoadCompleteListener{_,id,result->if(result==0)ready.add(id)}
        fun load(name:String):Int{val f=java.io.File(cacheDir,"flagship-v1-"+name+".wav");assets.open(name+".wav").use{input->f.outputStream().use{input.copyTo(it)}};return p.load(f.absolutePath,1)}
        horn=load("horn");bell=load("bell");rolling=load("rolling")
        request=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).setOnAudioFocusChangeListener{change->focus=change==AudioManager.AUDIOFOCUS_GAIN;if(!focus){stopRolling();p.autoPause()}}.build()
    }
    private fun sound(id:Int){if(focus&&!muted&&id in ready)pool?.play(id,.7f,.7f,1,0,1f)}
    private fun stopRolling(){if(rollStream!=0){pool?.stop(rollStream);rollStream=0}}
    private fun roll(speed:Double){
        if(!focus||muted||!running||speed<.05){stopRolling();return}
        if(rolling !in ready)return
        val gain=(.28*speed/5.2).toFloat().coerceIn(0f,.32f)
        val rate=(.65+speed*.07).toFloat().coerceIn(.5f,2f)
        if(rollStream==0)rollStream=pool?.play(rolling,gain,gain,0,-1,rate)?:0
        else{pool?.setVolume(rollStream,gain,gain);pool?.setRate(rollStream,rate)}
    }
    private fun tick(now:Long){
        val e=engine?:return;val r=renderer?:return;val v=view?:return;val c=camera?:return
        val dt=if(last==0L)0.0 else ((now-last)*1e-9).coerceIn(0.0,.08);last=now
        if(running)time=(time+dt).coerceAtMost(FlagshipJourney.DURATION)
        val q=FlagshipJourney.sample(time)
        roll(q.speed)
        if(time>=2.75&&!departure){sound(horn);departure=true}
        if(time>=FlagshipJourney.DURATION&&!arrival){sound(bell);arrival=true}
        for(i in cars.indices){
            val z=q.z-i*4.15;val y=FlagshipJourney.elevation(z)
            val slope=atan2(FlagshipJourney.elevation(z+.1)-FlagshipJourney.elevation(z-.1),.2)
            Matrix.setIdentityM(transform,0);Matrix.translateM(transform,0,0f,y.toFloat(),z.toFloat())
            Matrix.rotateM(transform,0,(-slope*180/PI).toFloat(),1f,0f,0f)
            e.transformManager.setTransform(cars[i],transform)
        }
        val z=q.z;val y=FlagshipJourney.elevation(z)
        Matrix.setIdentityM(transform,0);Matrix.translateM(transform,0,-7f,2.7f,78f);Matrix.scaleM(transform,0,1f,(.80+.20*sin(time*3)).toFloat(),1f)
        e.transformManager.setTransform(jets,transform)
        Matrix.setIdentityM(transform,0);Matrix.translateM(transform,0,(time*.28).toFloat(),0f,0f);e.transformManager.setTransform(clouds,transform)
        for(i in fish.indices){
            val phase=time*.45+i*1.57
            val x=sin(phase)*5.5+(if(i%2==0)7.0 else -7.0)
            Matrix.setIdentityM(transform,0);Matrix.translateM(transform,0,x.toFloat(),(-5.0+sin(phase*.8)*2).toFloat(),(118+i*6+cos(phase)*2).toFloat())
            Matrix.rotateM(transform,0,(cos(phase)*70).toFloat(),0f,1f,0f);e.transformManager.setTransform(fish[i],transform)
        }
        val below=y< -1.0
        if(below!=submerged){submerged=below
            if(below){sky?.setColor(.035f,.22f,.32f,1f);e.lightManager.setIntensity(e.lightManager.getInstance(sun),26000f);e.lightManager.setColor(e.lightManager.getInstance(sun),.38f,.76f,1f)}
            else{sky?.setColor(.28f,.49f,.72f,1f);e.lightManager.setIntensity(e.lightManager.getInstance(sun),85000f);e.lightManager.setColor(e.lightManager.getInstance(sun),1f,.94f,.83f)}
        }
        val shot=if(mode==0){if(z>112)1 else (floor(time/8).toInt()%3)+1}else mode
        when(shot){
            1->c.lookAt(8.5,y+4.0,z+9,0.0,y+.9,z-3,0.0,1.0,0.0)
            2->c.lookAt(-13.0,y+11.0,z-6,0.0,y+.9,z-2,0.0,1.0,0.0)
            else->c.lookAt(0.0,y+1.8,z+2.1,0.0,FlagshipJourney.elevation(z+20)+1.5,z+20,0.0,1.0,0.0)
        }
        val sc=swap
        if(sc!=null&&helper?.isReadyToRender==true&&r.beginFrame(sc,now)){r.render(v);r.endFrame();frames++}
        if(statStart==0L)statStart=now
        if(now-statStart>1_000_000_000L){
            val fps=frames*1e9/(now-statStart);frames=0;statStart=now
            status.text="FILAMENT · OpenGL · "+q.phase+"\n"+String.format(java.util.Locale.US,"%.0f rendered FPS · %.1f / %.0fs · %s",fps,time,FlagshipJourney.DURATION,listOf("Director","Hero","Aerial","POV")[mode])
        }
    }
    override fun onResume(){super.onResume();last=0L;statStart=0L;frames=0;active=initialized;request?.let{focus=audio.requestAudioFocus(it)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED};if(active)choreographer.postFrameCallback(callback)}
    override fun onPause(){active=false;choreographer.removeFrameCallback(callback);stopRolling();pool?.autoPause();request?.let{audio.abandonAudioFocusRequest(it)};focus=false;super.onPause()}
    override fun onDestroy(){
        active=false;choreographer.removeFrameCallback(callback);pool?.release();pool=null
        val e=engine
        if(e!=null){
            helper?.detach();swap?.let{e.destroySwapChain(it)};swap=null
            asset?.let{scene?.removeEntities(it.entities);loader?.destroyAsset(it)}
            resourceLoader?.destroy();loader?.destroy();provider?.destroyMaterials();provider?.destroy()
            scene?.skybox=null;scene?.indirectLight=null
            sky?.let{e.destroySkybox(it)};indirect?.let{e.destroyIndirectLight(it)}
            if(sun!=0){e.destroyEntity(sun);EntityManager.get().destroy(sun)}
            view?.let{e.destroyView(it)};renderer?.let{e.destroyRenderer(it)};scene?.let{e.destroyScene(it)}
            if(cameraId!=0){e.destroyCameraComponent(cameraId);EntityManager.get().destroy(cameraId)}
            e.destroy()
        }
        engine=null;super.onDestroy()
    }
}
