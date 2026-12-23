package com.techwadh.engine

/** Single-owner scene runtime. Replacement closes the previous scene, resets the tick
 * clock and starts the next scene with a stable seed. No Android dependencies. */
class StudioSession(initialId:String="recursive-squares") : AutoCloseable {
    private val registry=SceneRegistry<Any>(listOf(
        SceneDescriptor("recursive-squares","Recursive Squares",1) to {RecursiveSquares()},
        SceneDescriptor("multiplication-reactor","Multiplication Reactor",1) to {ParticleReactor()},
        SceneDescriptor("cube-continuum","Cube Continuum",1) to {CubeContinuum()},
        SceneDescriptor("helix-railway","Helix Railway",1) to {HelixRailway()},
        SceneDescriptor("marble-fountain","Marble Fountain",1) to {MarbleFountain()},
        SceneDescriptor("fractal-studio","Infinite Fractal Studio",1) to {FractalJourney()},
        SceneDescriptor("stack-smash","Stack Smash",1) to {StackSmash()},
        SceneDescriptor("domino-cascade","Infinite Domino Cascade",1) to {DominoCascade()},
        SceneDescriptor("chromatic-compression","Chromatic Compression",1) to {CompressionScene()},
        SceneDescriptor("scale-odyssey","Scale Odyssey",1) to {OdysseyScene()},
        SceneDescriptor("terra-roll","TerraRoll",1) to {TerraContinuousScene()},
        SceneDescriptor("slice-forge","SliceForge Infinity",1) to {SliceScene(true)}
    ))
    val descriptors get()=registry.descriptors.filterNot{it.id=="marble-fountain"}
    private var active:Scene<Any>?=null
    private val clock=FixedStepClock()
    var playing=true
    var speed=1.0
        set(value){require(value in 0.25..2.0);field=if(active is TerraContinuousScene||active is SliceScene)1.0 else value}
    val id get()=checkNotNull(active).descriptor.id
    val tick get()=clock.tick
    init {switchTo(initialId)}
    fun switchTo(id:String){
        if(active?.descriptor?.id==id)return
        val next=registry.create(id)
        try{next.reset(0)}catch(e:Exception){next.close();throw e}
        active?.close();active=next;clock.reset();playing=true;speed=1.0
    }
    fun reset(){checkNotNull(active).reset(0);clock.reset()}
    fun parameter(index:Int){
        when(val s=active){
            is RecursiveSquares->{require(index in 0..4);s.maxDepth=index;s.seek(index);playing=false}
            is ParticleReactor->{require(index in ReactorProfile.caps.indices);s.limit=ReactorProfile.caps[index]}
            is CubeContinuum->{s.dwellIndex=index;clock.reset()}
            is HelixRailway->s.lengthIndex=index
            is MarbleFountain->{if(s.heightIndex!=index){s.heightIndex=index;reset()}}
            is TerraScene->{s.parameter=index}
            is TerraContinuousScene->Unit
            is SliceScene->s.rate=index
            is OdysseyScene->{s.parameter=index}
            is CompressionScene->{require(index in CompressionDesign.counts.indices);if(s.parameter!=index){s.parameter=index;clock.reset()}}
            is DominoCascade->{require(index in 0..4);if(s.parameter!=index){s.parameter=index;reset()}}
            is StackSmash->{require(index in 0..4);if(s.parameter!=index){s.parameter=index;reset()}}
            is FractalJourney->{require(index in FractalDesign.rates.indices);if(s.rate!=index){s.rate=index;reset()}}
        }
    }
    fun configureExport(parameter:Int,variant:Int,speed:Double){this.parameter(parameter);this.variant(variant);this.speed=speed;reset();(active as? StackSmash)?.auto(true);(active as? TerraScene)?.let{if(TerraDesign.decode(it.variant).mode==0)it.variant=TerraDesign.decode(it.variant).copy(mode=1).encode()};playing=true}
    fun variant(index:Int){val s=active;require(when(s){is CubeContinuum->ShapeDesign.valid(index);is HelixRailway->RailDesign.valid(index);is DominoCascade->DominoDesign.valid(index);is CompressionScene->CompressionDesign.valid(index);is OdysseyScene->OdysseyDesign.valid(index);is TerraScene->TerraDesign.valid(index);is TerraContinuousScene->TerraDesign.valid(index);is SliceScene->index in SliceCatalog.collections.indices;else->index in 0..4});if(s is SliceScene&&s.collection!=index){s.collection=index;reset()};if(s is TerraContinuousScene)s.configure(TerraDesign.decode(index));if(s is TerraScene&&s.variant!=index){s.variant=index};if(s is OdysseyScene&&s.variant!=index){s.variant=index;clock.reset()};if(s is CompressionScene&&s.variant!=index){s.variant=index;clock.reset()};if(s is DominoCascade&&s.variant!=index){s.variant=index;reset()};if(s is StackSmash&&s.variant!=index){s.variant=index;reset()};if(s is HelixRailway&&s.variant!=index){s.variant=index;clock.reset()};if(s is FractalJourney&&s.variant!=index){s.variant=index;reset()};if(s is MarbleFountain&&s.variant!=index){s.variant=index;reset()};if(s is ParticleReactor&&s.variant!=index){s.variant=index;reset()};if(s is CubeContinuum&&s.variant!=index){val old=ShapeDesign.decode(s.variant);val next=ShapeDesign.decode(index);s.variant=index;if(old.preset!=next.preset||old.movement!=next.movement||old.mode!=next.mode)clock.reset()}}
    private fun step(t:Long,dt:Double){if(playing)checkNotNull(active).step(t,dt*speed)}
    fun advanceLive(ns:Long){if(playing)clock.advanceLive(ns,::step,if(active is TerraContinuousScene||active is SliceScene)30 else 8)}
    fun advanceOffline(ticks:Int){if(playing)clock.advanceOffline(ticks,::step)}
    fun terraInput(x:Float,z:Float,active:Boolean,braking:Boolean=false){(activeSceneTerra())?.input(x,z,active,braking)}
    private fun activeSceneTerra()=active as? TerraScene
    fun terraRetry(){activeSceneTerra()?.retry()}
    fun terraJump(){activeSceneTerra()?.jump()}
    fun terraBoost(active:Boolean){activeSceneTerra()?.boost(active)}
    fun terraGhost()=activeSceneTerra()?.ghostRecord()
    fun terraLoadGhost(value:TerraGhost){activeSceneTerra()?.loadGhost(value)}
    fun odysseySeek(cuts:Int){(active as? OdysseyScene)?.seek(cuts)}
    fun odysseyCut(direction:Int){(active as? OdysseyScene)?.request(direction)}
    fun stackInput(down:Boolean){(active as? StackSmash)?.input(down)}
    fun stackAutomatic()=(active as? StackSmash)?.isAutomatic?:false
    fun stackAuto(value:Boolean){(active as? StackSmash)?.auto(value)}
    fun snapshot():Any=checkNotNull(active).snapshot()
    override fun close(){active?.close();active=null;clock.reset()}
}
