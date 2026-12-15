package com.techwadh.store

import android.app.Activity
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.opengl.GLSurfaceView
import android.view.Gravity
import android.view.View
import android.view.MotionEvent
import android.view.HapticFeedbackConstants
import android.view.WindowInsetsController
import android.app.PictureInPictureParams
import android.util.Rational
import android.view.WindowInsets
import android.widget.*
import java.util.Locale
import com.techwadh.engine.GestureAction
import com.techwadh.engine.GestureZone
import com.techwadh.engine.GesturePolicy
import com.techwadh.engine.ShapeDesign
import com.techwadh.engine.RailDesign
import com.techwadh.engine.RailWorlds
import com.techwadh.engine.DominoDesign
import com.techwadh.engine.CompressionDesign
import com.techwadh.engine.OdysseyDesign
import com.techwadh.engine.TerraDesign
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private var surface: GLSurfaceView? = null
    private var renderer: SquaresRenderer? = null
    private var playing=true
    private var activityStarted=false
    private var exportPaused=false
    private var frozenView:ImageView?=null
    private var preparingExport=false
    private var prepareToken=0L
    private fun showFrozen(){
        frozenView?.apply{setImageBitmap(FrozenPreview.bitmap);visibility=if(FrozenPreview.bitmap!=null)View.VISIBLE else View.GONE}
        releaseStackTouch();releaseTerraTouch();surface?.onPause();surface?.visibility=View.INVISIBLE;StudioRuntime.setVisible(false);exportPaused=true;updateTerraOverlay()
    }
    private fun resumePreview(){
        exportPaused=false;updateTerraOverlay();surface?.visibility=View.VISIBLE;StudioRuntime.setVisible(true);surface?.onResume();send{it.resumeClock()}
        frozenView?.visibility=View.GONE;frozenView?.setImageDrawable(null);FrozenPreview.bitmap=null
    }
    private fun cancelPreparation(){prepareToken++;preparingExport=false;renderer?.cancelStill()}
    private var exportStatusLabel:TextView?=null
    private var captureLabel:TextView?=null
    private val monitor=android.os.Handler(android.os.Looper.getMainLooper())
    private val refreshJobs=object:Runnable{
        override fun run(){
            if(!activityStarted)return
            val s=ExportJobs.status;val c=LiveCapture.state
            if(s.active&&!exportPaused)showFrozen()
            if(!s.active&&exportPaused)resumePreview()
            exportStatusLabel?.text=if(s.active)s.message+" · "+s.percent+"%" else s.message
            captureLabel?.text=if(c.active)"Recording · "+c.frames/30+" s" else if(c.saving)"Saving take…" else c.message.ifBlank{"Live session idle"}
            monitor.postDelayed(this,400)
        }
    }
    private fun showExportStatus(){
        val s=ExportJobs.status
        val b=AlertDialog.Builder(this).setTitle("Video export").setMessage(s.message+(if(s.active)" · "+s.percent+"%" else s.result?.let{"\n"+it.name+"\nMovies/TechWadh Store"}?:"")).setNegativeButton("Close",null)
        if(s.active)b.setPositiveButton("Cancel export"){_,_->ExportJobs.cancel()}
        else s.result?.let{out->
            b.setPositiveButton("Play"){_,_->runCatching{startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(out.uri,"video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}.onFailure{Toast.makeText(this,"Open video in Gallery",Toast.LENGTH_SHORT).show()}}
            b.setNeutralButton("Share"){_,_->runCatching{startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM,out.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Share MP4"))}}
        }
        b.show()
    }
    private fun startTake(){
        if(ExportJobs.status.active||LiveCapture.state.active||LiveCapture.state.saving)return
        if(surface==null){Toast.makeText(this,"OpenGL ES 3 required",Toast.LENGTH_SHORT).show();return}
        AlertDialog.Builder(this).setTitle("Record live session")
            .setMessage("Captures actual simulation states at up to 30 FPS, including changes to design, colors, text and volume. No microphone or Android UI. Stop from System tab. Each successful take is preserved in the local library; exported MP4s are preserved. Leaving the app stops and saves the take.")
            .setNegativeButton("Cancel",null).setPositiveButton("Start"){_,_->
                runCatching{LiveCapture.start(this,sceneId)}.onSuccess{collapsed=true;panelUpdate?.invoke(true)}.onFailure{Toast.makeText(this,it.message?:"Capture failed",Toast.LENGTH_LONG).show()}
            }.show()
    }
    private fun exportScene(layers:TextLayers,recorded:LiveCapture.Take?=null){
        if(preparingExport)return
        if(ExportJobs.status.active){showExportStatus();return}
        if(LiveCapture.state.active||LiveCapture.state.saving){Toast.makeText(this,"Stop and save recording first",Toast.LENGTH_SHORT).show();return}
        if(Build.VERSION.SDK_INT<29||surface==null){Toast.makeText(this,"Export requires Android 10+ and OpenGL ES 3",Toast.LENGTH_LONG).show();return}
        val prefs=getSharedPreferences("studio",MODE_PRIVATE)
        val form=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(8),dp(20),dp(8))}
        fun selector(name:String,items:List<String>,index:Int):Spinner{
            form.addView(label(name,13f,muted))
            val s=Spinner(this);s.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,items);s.setSelection(index.coerceIn(items.indices));form.addView(s);return s
        }
        val profiles=SceneExporter.profiles.filter{recorded==null||it.fps==30}
        val res=selector("Resolution / frame rate · 9:16",profiles.map{it.title},prefs.getInt("export-profile",0))
        val codec=selector("Video codec",listOf("H.264 / AVC","H.265 / HEVC"),prefs.getInt("export-codec",0))
        val replayCamera=if(recorded!=null&&sceneId=="terra-roll")selector("TerraRoll replay camera",listOf("Recorded camera")+TerraDesign.choices[2],0)else null
        val replayHud=if(recorded!=null&&sceneId=="terra-roll")selector("Replay presentation",listOf("Recorded HUD","Director HUD","Minimal HUD","Clean footage"),0)else null
        val trimStart=if(recorded!=null)EditText(this).apply{hint="Clip start (seconds)";inputType=android.text.InputType.TYPE_CLASS_NUMBER;setText("0");form.addView(this)}else null
        val trimEnd=if(recorded!=null)EditText(this).apply{hint="Clip end (seconds)";inputType=android.text.InputType.TYPE_CLASS_NUMBER;setText(recorded.seconds.toString());form.addView(this)}else null
        if(recorded!=null)form.addView(label("Trim is non-destructive, whole seconds. Camera and HUD can be changed without altering captured physics.",12f,muted))
        val cuts=if(recorded!=null)EditText(this).apply{hint="Optional clip ranges: 0-5,10-20";inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;form.addView(this)}else null
        val shots=if(recorded!=null&&sceneId=="terra-roll")EditText(this).apply{hint="Camera cuts: 0:4,5:2,10:0";inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;form.addView(this)}else null
        if(shots!=null)form.addView(label("Camera numbers: 0 Chase · 1 Aerial · 2 Side · 3 Front · 4 Director. Times are output seconds.",12f,muted))
        val overlayTrack=if(recorded!=null)selector("Text overlay track",listOf("Captured text","Current studio text","No text overlays"),0)else null
        val soundtrack=selector("Original soundtrack track",listOf("Off","Adventure pulse","Cinematic ambience"),0)
        val musicGain=SeekBar(this).apply{max=100;progress=25;contentDescription="Soundtrack volume"}
        form.addView(label("Soundtrack mix volume",13f,muted));form.addView(musicGain)
        val durations=listOf(5,10,15,20,30,60,120,300,600)
        val length=if(recorded==null)selector("Duration",durations.map{if(it<60)it.toString()+" seconds" else (it/60).toString()+" minutes"}+listOf("Custom seconds"),prefs.getInt("export-duration",1)) else null
        val custom=EditText(this).apply{hint="Custom seconds (1–3600)";inputType=android.text.InputType.TYPE_CLASS_NUMBER;visibility=View.GONE};form.addView(custom)
        length?.onItemSelectedListener=object:android.widget.AdapterView.OnItemSelectedListener{
            override fun onItemSelected(parent:android.widget.AdapterView<*>?,v:View?,position:Int,id:Long){custom.visibility=if(position==durations.size)View.VISIBLE else View.GONE}
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?)=Unit
        }
        if(recorded!=null)form.addView(label("Saved take · "+recorded.frames+" timeline frames · "+recorded.seconds+" s output (end padding under 1 s)",13f,muted))
        val audio=CheckBox(this).apply{text="Include conceptual audio";isChecked=recorded!=null||soundEnabled;setTextColor(ink)}
        form.addView(audio)
        val initialGain=if(recorded!=null)100 else volume
        val gainLabel=label("Export sound volume · "+initialGain+"%",13f,muted);form.addView(gainLabel)
        val gain=SeekBar(this).apply{max=100;progress=initialGain;contentDescription="Export sound volume"};form.addView(gain)
        gain.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(s:SeekBar?,p:Int,fromUser:Boolean){gainLabel.text="Export sound volume · "+p+"%"}
            override fun onStartTrackingTouch(s:SeekBar?)=Unit
            override fun onStopTrackingTouch(s:SeekBar?)=Unit
        })
        form.addView(label(if(recorded==null)"Quick export starts from initial scene and uses fixed settings. Longer/high-resolution exports are experimental. Background export supported; keep sufficient storage." else "Uses recorded scene states and recorded volume changes. Slow preview may repeat frames. Background export supported.",12f,muted))
        val dialog=AlertDialog.Builder(this).setTitle(if(recorded==null)"Quick export · 9:16" else "Export recorded session · 9:16").setView(ScrollView(this).apply{addView(form)}).setNegativeButton("Cancel",null).setPositiveButton("Export",null).create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            val start=trimStart?.text?.toString()?.toIntOrNull()?:0
            val end=trimEnd?.text?.toString()?.toIntOrNull()
            if(recorded!=null&&(trimStart?.text?.toString()?.toIntOrNull()==null||end==null||start<0||end>recorded.seconds||end<=start)){trimEnd?.error="Choose 0 ≤ start < end ≤ "+recorded.seconds;return@setOnClickListener}
            val edit=if(recorded!=null)runCatching{com.techwadh.engine.StudioEditPlan.parse(cuts?.text?.toString().orEmpty().ifBlank{"$start-$end"},shots?.text?.toString().orEmpty(),recorded.seconds)}.getOrElse{cuts?.error=it.message?:"Invalid clip or camera ranges";return@setOnClickListener}else null
            val seconds=edit?.seconds?:length?.selectedItemPosition?.let{if(it==durations.size)custom.text.toString().toIntOrNull() else durations[it]}
            if(seconds==null||seconds !in 1..3600){custom.error="Enter 1–3600 seconds";return@setOnClickListener}
            prefs.edit().putInt("export-profile",res.selectedItemPosition).putInt("export-codec",codec.selectedItemPosition).putInt("export-duration",length?.selectedItemPosition?:1).apply()
            val request=SceneExporter.Request(sceneId,look,selectedVariant(),parameterBar?.progress?:defaultParameter(),((speedBar?.progress?:3)+1)*0.25,layers.exportSnapshot(window.decorView.width),profiles[res.selectedItemPosition],seconds,if(codec.selectedItemPosition==0)"video/avc" else "video/hevc",audio.isChecked,gain.progress/100f,recorded,replayCamera?.selectedItemPosition?.takeIf{it>0}?.minus(1),if(edit!=null)0 else start,replayHud?.selectedItemPosition?.takeIf{it>0},edit,overlayTrack?.selectedItemPosition?:0,soundtrack.selectedItemPosition,musicGain.progress/100f)
            if(preparingExport)return@setOnClickListener
            val engine=renderer?:return@setOnClickListener
            preparingExport=true;val token=++prepareToken
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=false
            // Use portrait window proportions, not the short settings-panel surface.
            val metrics=resources.displayMetrics
            val w=720
            val h=(w.toDouble()*metrics.heightPixels/metrics.widthPixels.coerceAtLeast(1)).toInt().coerceIn(720,1800)
            engine.requestStill(w,h){result->runOnUiThread{
                if(token!=prepareToken||!activityStarted||!dialog.isShowing||isDestroyed)return@runOnUiThread
                preparingExport=false
                result.onSuccess{bitmap->
                    FrozenPreview.bitmap=bitmap
                    showFrozen()
                    runCatching{ExportJobs.submit(this,request)}.onSuccess{
                        dialog.dismiss()
                        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),84)
                        Toast.makeText(this,"Export started · you may minimize the app",Toast.LENGTH_SHORT).show()
                    }.onFailure{resumePreview();dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=true;Toast.makeText(this,it.message?:"Export start failed",Toast.LENGTH_LONG).show()}
                }.onFailure{
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=true
                    Toast.makeText(this,it.message?:"Could not preserve preview; retry export",Toast.LENGTH_LONG).show()
                }
            }}
            surface?.requestRender()
            monitor.postDelayed({
                if(token==prepareToken&&preparingExport){cancelPreparation();if(dialog.isShowing){dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=true;Toast.makeText(this,"Preview snapshot timed out; retry export",Toast.LENGTH_LONG).show()}}
            },5000)
            dialog.setOnDismissListener{if(preparingExport&&token==prepareToken)cancelPreparation()}
        }
    }
    private var haptics=true
    private var soundEnabled=true
    private var collapsed=false
    private var variant=0
    private var shapeDesign=ShapeDesign()
    private var dominoDesign=DominoDesign()
    private var compressionDesign=CompressionDesign()
    private var odysseyDesign=OdysseyDesign()
    private var terraDesign=TerraDesign()
    private var terraRow:View?=null
    private var terraPlayRow:View?=null
    private var terraArcadeRow:View?=null
    private var terraTouch=false
    private var terraX=0f;private var terraY=0f
    private var terraModeLabel:TextView?=null
    private var terraOverlay:FrameLayout?=null
    private var terraJumpView:View?=null;private var terraBoostView:View?=null
    private var terraOverlayEnabled=true
    private var terraButtonGesture=false;private var terraBoostPointer=-1;private var terraPrimary=-1
    private var terraTiltRegistered=false
    private var terraTiltValue=0f
    private val terraSensor by lazy {getSystemService(SENSOR_SERVICE) as SensorManager}
    private val terraTilt=object:SensorEventListener{
        override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int)=Unit
        override fun onSensorChanged(event:SensorEvent){
            if(sceneId!="terra-roll"||terraDesign.controls!=1||terraDesign.mode !in listOf(0,2)||terraTouch||terraButtonGesture||!playing||exportPaused||pipMode||!hasWindowFocus())return
            val raw=(-event.values[0]/4.0f).coerceIn(-1f,1f)
            terraTiltValue+=.18f*(raw-terraTiltValue)
            StudioRuntime.terraInput(if(abs(terraTiltValue)<.08f)0f else terraTiltValue,.80f,true,false)
        }
    }
    private fun updateTerraTilt(){
        val wanted=activityStarted&&sceneId=="terra-roll"&&!terraDesign.fantasy&&terraDesign.controls==1&&terraDesign.mode in listOf(0,2)&&!exportPaused&&!pipMode
        if(wanted&&!terraTiltRegistered){
            val sensor=terraSensor.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            terraTiltRegistered=sensor!=null&&terraSensor.registerListener(terraTilt,sensor,SensorManager.SENSOR_DELAY_GAME)
            if(!terraTiltRegistered)Toast.makeText(this,"Tilt sensor unavailable; drag controls remain available",Toast.LENGTH_SHORT).show()
        }else if(!wanted&&terraTiltRegistered){terraSensor.unregisterListener(terraTilt);terraTiltRegistered=false;terraTiltValue=0f;StudioRuntime.terraInput(0f,0f,false,false)}
    }
    private fun updateTerraOverlay(){
        terraOverlay?.visibility=if(sceneId=="terra-roll"&&!terraDesign.fantasy&&terraOverlayEnabled&&!exportPaused&&!pipMode)View.VISIBLE else View.GONE
        updateTerraTilt()
    }
    private fun terraButtonAt(x:Float,y:Float):Int{
        if(terraOverlay?.visibility!=View.VISIBLE)return 0
        val rect=android.graphics.Rect()
        if(terraJumpView?.getGlobalVisibleRect(rect)==true&&rect.contains(x.toInt(),y.toInt()))return 1
        if(terraBoostView?.getGlobalVisibleRect(rect)==true&&rect.contains(x.toInt(),y.toInt()))return 2
        return 0
    }
    private fun terraButton(kind:Int,pointer:Int){
        if(kind==1){StudioRuntime.terraJump();haptic(window.decorView)}
        if(kind==2){terraBoostPointer=pointer;StudioRuntime.terraBoost(true)}
    }
    private var odysseyRow:View?=null
    private var odysseyStepRow:View?=null
    private var compressionRow:View?=null
    private var dominoRow:View?=null
    private var designSummary:TextView?=null
    private var shapeStudioRow:View?=null
    private var railStudioRow:View?=null
    private var railLength=1
    private var railStock=0
    private var railRoute=1
    private var railCamera=0
    private var railEngine=0
    private var railWorld=0
    private var worldRow:View?=null
    private fun selectedVariant()=when(sceneId){"cube-continuum"->shapeDesign.encode();"helix-railway"->RailDesign(variant,railLength,railStock,railRoute,railCamera,railEngine,railWorld).encode();"domino-cascade"->dominoDesign.encode();"chromatic-compression"->compressionDesign.encode();"scale-odyssey"->odysseyDesign.encode();"terra-roll"->terraDesign.encode();else->variant}
    private fun loadDesign(){
        val prefs=getSharedPreferences("studio",MODE_PRIVATE)
        variant=prefs.getInt("variant-"+sceneId,0).coerceIn(0,variants().lastIndex)
        railLength=prefs.getInt("rail-body-length",1).coerceIn(0,2);railStock=prefs.getInt("rail-stock",0).coerceIn(0,2)
        railRoute=prefs.getInt("rail-route-v3",1).coerceIn(RailDesign.routes.indices);railCamera=prefs.getInt("rail-camera-v3",0).coerceIn(RailDesign.cameras.indices);railEngine=prefs.getInt("rail-engine-v3",0).coerceIn(RailDesign.engines.indices)
        railWorld=prefs.getInt("rail-world-v4",0).coerceIn(0,6)
        if(sceneId=="terra-roll"){
            terraDesign=runCatching{TerraDesign.decode(prefs.getInt("terra-design-v1",TerraDesign(world=variant).encode()))}.getOrDefault(TerraDesign(world=variant))
            if(!prefs.getBoolean("terra-chaos-intro-v1",false)){
                terraDesign=terraDesign.copy(course=2,chaos=5,mode=1,camera=4)
                prefs.edit().putBoolean("terra-chaos-intro-v1",true).putInt("terra-design-v1",terraDesign.encode()).apply()
            }
            if(!prefs.getBoolean("terra-studio-intro-v2",false)){if(terraDesign.fantasy)terraDesign=terraDesign.copy(studio=1);prefs.edit().putBoolean("terra-studio-intro-v2",true).putInt("terra-design-v1",terraDesign.encode()).apply()}
            if(!prefs.getBoolean("terra-ultimate-intro-v1",false)){if(terraDesign.fantasy)terraDesign=terraDesign.copy(ultimate=true,studio=maxOf(1,terraDesign.studio));prefs.edit().putBoolean("terra-ultimate-intro-v1",true).putInt("terra-design-v1",terraDesign.encode()).apply()};variant=terraDesign.world
        }
        if(sceneId=="scale-odyssey"){odysseyDesign=runCatching{OdysseyDesign.decode(prefs.getInt("odyssey-design-v1",OdysseyDesign(fruit=variant).encode()))}.getOrDefault(OdysseyDesign(fruit=variant));variant=odysseyDesign.fruit}
        if(sceneId=="chromatic-compression"){compressionDesign=runCatching{CompressionDesign.decode(prefs.getInt("compression-design-v1",CompressionDesign(mode=variant).encode()))}.getOrDefault(CompressionDesign(mode=variant));variant=compressionDesign.mode}
        if(sceneId=="domino-cascade"){dominoDesign=runCatching{DominoDesign.decode(prefs.getInt("domino-design-v1",DominoDesign(path=variant).encode()))}.getOrDefault(DominoDesign(path=variant));variant=dominoDesign.path}
        if(sceneId=="cube-continuum"){
            shapeDesign=runCatching{ShapeDesign.decode(prefs.getInt("shape-design-v1",variant))}.getOrDefault(ShapeDesign(variant))
            variant=shapeDesign.preset
        }
        refreshDesign()
    }
    private fun fantasyClock()=sceneId=="terra-roll"&&terraDesign.fantasy
    private fun speedCaption(speed:Double)=if(fantasyClock())"Playback · $speed× (score controls ball speed)" else "Speed $speed×"
    private fun refreshDesign(){
        speedBar?.let{bar->bar.max=if(fantasyClock())3 else 7;speedText?.text=speedCaption((bar.progress+1)*.25)}
        designSummary?.text=if(sceneId=="cube-continuum"&&variant!=5)
            variants()[variant]+" · "+ShapeDesign.materials[shapeDesign.material]+" · "+ShapeDesign.patterns[shapeDesign.pattern]+" · "+ShapeDesign.modes[shapeDesign.mode]
            else if(sceneId=="helix-railway")(RailWorlds.get(railWorld)?.name?.plus(" · ")?:"")+RailDesign.routes[railRoute]+" · "+RailDesign.cameras[railCamera]+" · "+RailDesign.engines[railEngine]+" · "+RailDesign.lengths[railLength]+" · "+RailDesign.stocks[railStock] else "Design · "+variants()[variant]
        if(sceneId=="domino-cascade")designSummary?.text=DominoDesign.paths[dominoDesign.path]+" · "+DominoDesign.models[dominoDesign.model]+" · "+DominoDesign.modes[dominoDesign.mode]+" · "+(if(dominoDesign.mode==0)DominoDesign.scales else DominoDesign.legacyScales)[dominoDesign.scale]
        updateTerraOverlay()
        terraRow?.visibility=if(sceneId=="terra-roll")View.VISIBLE else View.GONE
        terraPlayRow?.visibility=if(sceneId=="terra-roll"&&!terraDesign.fantasy)View.VISIBLE else View.GONE
        terraArcadeRow?.visibility=if(sceneId=="terra-roll"&&!terraDesign.fantasy)View.VISIBLE else View.GONE
        if(sceneId=="terra-roll"){designSummary?.text=if(terraDesign.fantasy)TerraDesign.choices[13][terraDesign.chaos]+" · Score-driven endless" else TerraDesign.choices[0][terraDesign.world]+" · "+TerraDesign.choices[1][terraDesign.mode]+" · "+TerraDesign.choices[10][terraDesign.course];terraModeLabel?.text=if(terraDesign.mode==0)"Switch to Auto" else "Switch to Manual"}
        odysseyRow?.visibility=if(sceneId=="scale-odyssey")View.VISIBLE else View.GONE
        odysseyStepRow?.visibility=if(sceneId=="scale-odyssey")View.VISIBLE else View.GONE
        if(sceneId=="scale-odyssey")designSummary?.text=odysseyDesign.spec.name+" · "+OdysseyDesign.choices[1][odysseyDesign.mode]+" · "+odysseyDesign.goal+" cuts to target"
        compressionRow?.visibility=if(sceneId=="chromatic-compression")View.VISIBLE else View.GONE
        if(sceneId=="chromatic-compression")designSummary?.text=CompressionDesign.choices[0][compressionDesign.mode]+" · "+CompressionDesign.choices[1][compressionDesign.material]+" · "+CompressionDesign.choices[2][compressionDesign.progression]
        dominoRow?.visibility=if(sceneId=="domino-cascade")View.VISIBLE else View.GONE
        stackRow?.visibility=if(sceneId=="stack-smash")View.VISIBLE else View.GONE
        stackMode?.text=if(sceneId=="stack-smash"&&StudioRuntime.stackAutomatic())"Auto run · ON" else "Manual · Hold to smash"
        shapeStudioRow?.visibility=if(sceneId=="cube-continuum")View.VISIBLE else View.GONE
        railStudioRow?.visibility=if(sceneId=="helix-railway")View.VISIBLE else View.GONE
        worldRow?.visibility=if(sceneId=="helix-railway")View.VISIBLE else View.GONE
    }
    private fun setDesign(index:Int){
        if(ExportJobs.status.active||preparingExport)return
        if(sceneId=="cube-continuum"){
            val next=if(index==5||variant==5)ShapeDesign(index) else shapeDesign.copy(preset=index)
            applyShapeDesign(next)
        }else if(sceneId=="terra-roll"){applyTerra(terraDesign.copy(world=index))}
        else if(sceneId=="scale-odyssey"){applyOdyssey(odysseyDesign.copy(fruit=index))}
        else if(sceneId=="chromatic-compression"){applyCompression(compressionDesign.copy(mode=index))}
        else if(sceneId=="domino-cascade"){applyDomino(dominoDesign.copy(path=index))}
        else{
            variant=index
            getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("variant-"+sceneId,index).apply()
            refreshDesign();val encoded=selectedVariant();send{it.setVariant(encoded)}
        }
    }
    private fun applyTerra(next:TerraDesign){
        if(sceneId!="terra-roll"||ExportJobs.status.active||preparingExport)return
        releaseTerraTouch()
        terraDesign=if(next.chaos>0)next.copy(course=2,mode=1) else next;variant=terraDesign.world
        getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("terra-design-v1",terraDesign.encode()).putInt("variant-"+sceneId,variant).apply()
        refreshDesign();val encoded=terraDesign.encode();send{it.setVariant(encoded)}
    }
    private fun terraStudio(){
        if(sceneId!="terra-roll"||ExportJobs.status.active||preparingExport)return
        val d=terraDesign;val values=d.values()
        val ids=if(d.fantasy)listOf(13,14,2,3,4,5,7,8,9) else listOf(13)+TerraDesign.titles.indices.filter{it!=13}
        val menu=ids.map{i->TerraDesign.titles[i]+" · "+TerraDesign.choices[i][values[i]]}
        choose("TerraRoll Adventure Studio",menu,-1){index->val i=ids[index];choose(TerraDesign.titles[i],TerraDesign.choices[i],values[i]){j->applyTerra(d.option(i,j))}}
    }
    private fun releaseTerraTouch(){
        if(terraTouch||terraButtonGesture||terraBoostPointer!=-1||terraTiltRegistered){terraTouch=false;terraButtonGesture=false;terraBoostPointer=-1;terraPrimary=-1;StudioRuntime.terraInput(0f,0f,false,false);StudioRuntime.terraBoost(false)}
    }
    private fun applyOdyssey(next:OdysseyDesign){
        if(sceneId!="scale-odyssey"||ExportJobs.status.active||preparingExport)return
        odysseyDesign=next;variant=next.fruit
        getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("odyssey-design-v1",next.encode()).putInt("variant-"+sceneId,variant).apply()
        refreshDesign();val encoded=next.encode();send{it.setVariant(encoded)}
    }
    private fun odysseyStudio(){
        if(sceneId!="scale-odyssey"||ExportJobs.status.active||preparingExport)return
        val d=odysseyDesign;val values=d.values()
        val menu=OdysseyDesign.titles.indices.map{i->OdysseyDesign.titles[i]+" · "+OdysseyDesign.choices[i][values[i]]}
        choose("Scale Odyssey Studio",menu,-1){i->choose(OdysseyDesign.titles[i],OdysseyDesign.choices[i],values[i]){j->applyOdyssey(d.option(i,j))}}
    }
    private fun odysseySeek(){
        if(sceneId!="scale-odyssey"||ExportJobs.status.active||preparingExport)return
        val input=EditText(this).apply{inputType=android.text.InputType.TYPE_CLASS_NUMBER;hint="0 – "+odysseyDesign.goal}
        AlertDialog.Builder(this).setTitle("Go to cut").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Go"){_,_->
            val n=input.text.toString().toIntOrNull()
            if(n==null||n !in 0..odysseyDesign.goal)Toast.makeText(this,"Enter a valid cut count",Toast.LENGTH_SHORT).show()
            else{applyOdyssey(odysseyDesign.copy(mode=2));send{it.odysseySeek(n)}}
        }.show()
    }
    private fun applyCompression(next:CompressionDesign){
        if(sceneId!="chromatic-compression"||ExportJobs.status.active||preparingExport)return
        compressionDesign=next;variant=next.mode
        getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("compression-design-v1",next.encode()).putInt("variant-"+sceneId,variant).apply()
        refreshDesign();val encoded=next.encode();send{it.setVariant(encoded)}
    }
    private fun compressionStudio(){
        if(sceneId!="chromatic-compression"||ExportJobs.status.active||preparingExport)return
        val d=compressionDesign;val values=d.values()
        val menu=CompressionDesign.titles.indices.map{i->CompressionDesign.titles[i]+" · "+CompressionDesign.choices[i][values[i]]}
        choose("Compression Studio",menu,-1){i->choose(CompressionDesign.titles[i],CompressionDesign.choices[i],values[i]){j->applyCompression(d.option(i,j))}}
    }
    private fun applyDomino(next:DominoDesign){
        if(sceneId!="domino-cascade"||ExportJobs.status.active||preparingExport)return
        dominoDesign=next;variant=next.path
        getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("domino-design-v1",next.encode()).putInt("variant-"+sceneId,variant).apply()
        refreshDesign();val encoded=next.encode();send{it.setVariant(encoded)}
    }
    private fun dominoStudio(){
        if(sceneId!="domino-cascade"||ExportJobs.status.active||preparingExport)return
        val d=dominoDesign
        val items=listOf("Path · "+DominoDesign.paths[d.path],"Object · "+DominoDesign.models[d.model],"Camera · "+DominoDesign.cameras[d.camera],"Movement · "+DominoDesign.modes[d.mode],"Direction · "+DominoDesign.directions[d.direction],"Scale range · "+(if(d.mode==0)DominoDesign.scales else DominoDesign.legacyScales)[d.scale],"Spacing · "+DominoDesign.gaps[d.gap],"Palette · "+DominoDesign.palettes[d.palette])
        choose("Domino Studio",items,-1){i->when(i){
            0->choose("Chain design",DominoDesign.paths,d.path){applyDomino(d.copy(path=it))}
            1->choose("Object model",DominoDesign.models,d.model){applyDomino(d.copy(model=it))}
            2->choose("Camera",DominoDesign.cameras,d.camera){applyDomino(d.copy(camera=it))}
            3->choose("Movement",DominoDesign.modes,d.mode){applyDomino(d.copy(mode=it))}
            4->choose("Cascade direction",DominoDesign.directions,d.direction){applyDomino(d.copy(direction=it))}
            5->choose(if(d.mode==0)"Growth per object" else "Scale range",if(d.mode==0)DominoDesign.scales else DominoDesign.legacyScales,d.scale){applyDomino(d.copy(scale=it))}
            6->choose("Object spacing",DominoDesign.gaps,d.gap){applyDomino(d.copy(gap=it))}
            7->choose("Palette",DominoDesign.palettes,d.palette){applyDomino(d.copy(palette=it))}
        }}
    }
    private fun chooseRailWorld(){
        if(sceneId!="helix-railway"||ExportJobs.status.active||preparingExport)return
        choose("Cinematic Railway Worlds",RailWorlds.all.map{it.name},railWorld-1){index->
            val w=RailWorlds.all[index];val d=w.design
            railWorld=d.world;variant=d.environment;railLength=d.length;railStock=d.stock
            railRoute=d.route;railCamera=d.camera;railEngine=d.engine
            getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("rail-world-v4",railWorld).putInt("variant-"+sceneId,variant).putInt("rail-body-length",railLength).putInt("rail-stock",railStock).putInt("rail-route-v3",railRoute).putInt("rail-camera-v3",railCamera).putInt("rail-engine-v3",railEngine).apply()
            applyLook(look.copy(first=w.color,second=w.accent,style=0))
            parameterBar?.progress=w.wagonIndex;parameterText?.text=capLabel(w.wagonIndex)
            refreshDesign();val encoded=selectedVariant();send{it.setVariant(encoded);it.setDepth(w.wagonIndex)}
        }
    }
    private fun railSettings(){
        if(sceneId!="helix-railway"||ExportJobs.status.active||preparingExport)return
        val form=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(8),dp(20),dp(8))}
        fun selector(title:String,values:List<String>,initial:Int):Spinner{
            form.addView(label(title,14f,ink))
            return Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,values);setSelection(initial);form.addView(this)}
        }
        val route=selector("Route geometry",RailDesign.routes,railRoute)
        val camera=selector("Camera",RailDesign.cameras,railCamera)
        val engine=selector("Locomotive",RailDesign.engines,railEngine)
        val length=selector("Individual wagon body length",RailDesign.lengths,railLength)
        val stock=selector("Rolling stock",RailDesign.stocks,railStock)
        android.app.AlertDialog.Builder(this).setTitle("Railway Studio").setView(ScrollView(this).apply{addView(form)}).setNegativeButton("Cancel",null).setPositiveButton("Apply"){_,_->
            if(railRoute!=route.selectedItemPosition||railEngine!=engine.selectedItemPosition||railStock!=stock.selectedItemPosition)railWorld=0
            railLength=length.selectedItemPosition;railStock=stock.selectedItemPosition
            railRoute=route.selectedItemPosition;railCamera=camera.selectedItemPosition;railEngine=engine.selectedItemPosition
            getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("rail-body-length",railLength).putInt("rail-stock",railStock).putInt("rail-route-v3",railRoute).putInt("rail-camera-v3",railCamera).putInt("rail-engine-v3",railEngine).putInt("rail-world-v4",railWorld).apply()
            refreshDesign();val encoded=selectedVariant();send{it.setVariant(encoded)}
        }.show()
    }
    private fun applyShapeDesign(next:ShapeDesign){
        if(sceneId!="cube-continuum"||ExportJobs.status.active||preparingExport)return
        shapeDesign=next;variant=next.preset
        getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("variant-"+sceneId,variant).putInt("shape-design-v1",next.encode()).apply()
        refreshDesign();val encoded=next.encode();send{it.setVariant(encoded)}
    }
    private fun shapeStudio(){
        if(sceneId!="cube-continuum"||ExportJobs.status.active||preparingExport)return
        val current=if(variant==5)ShapeDesign() else shapeDesign
        val shapeIndex=ShapeDesign.shapePresets.indexOf(current.preset).coerceAtLeast(0)
        val container=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(8),dp(20),dp(8))}
        fun pick(title:String,items:List<String>,index:Int):Spinner{
            container.addView(label(title,13f,muted))
            return Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,items);setSelection(index);container.addView(this)}
        }
        val shape=pick("Shape",ShapeDesign.shapeNames,shapeIndex)
        val material=pick("Material shader",ShapeDesign.materials,current.material)
        val pattern=pick("Surface pattern",ShapeDesign.patterns,current.pattern)
        val direction=pick("Movement direction (world axes)",ShapeDesign.directions,current.movement)
        val mode=pick("Simulation mode",ShapeDesign.modes,current.mode)
        val evolve=CheckBox(this).apply{text="Evolve material and pattern";isChecked=current.evolution;container.addView(this)}
        container.addView(label("Mixed uses exact next-shape sockets. Fusion assembles four vertical pieces; direction preset does not apply. Reverse unseats and zooms out. Double splits the screen into two simulations; sound follows the primary. Random shape mode also evolves finish. Frosted is opaque. Classic Loop remains in Choose design.",12f,muted))
        AlertDialog.Builder(this).setTitle("Shape Studio").setView(ScrollView(this).apply{addView(container)})
            .setNegativeButton("Cancel",null).setPositiveButton("Apply"){_,_->
                val i=shape.selectedItemPosition
                val preset=if(i==0&&current.preset in 0..4)current.preset else ShapeDesign.shapePresets[i]
                applyShapeDesign(ShapeDesign(preset,material.selectedItemPosition,pattern.selectedItemPosition,direction.selectedItemPosition,evolve.isChecked,mode.selectedItemPosition))
            }.show()
    }
    private var volume=90
    private val squareVariants=listOf("Classic grid","Diamond mosaic","Radial bloom","Row cascade","Twist lattice")
    private val sceneIds=listOf("recursive-squares","multiplication-reactor","cube-continuum","helix-railway","fractal-studio","stack-smash","domino-cascade","chromatic-compression","scale-odyssey","terra-roll")
    private val sceneNames=listOf("Recursive Squares","Multiplication Reactor","Cube Continuum","Helix Railway","Infinite Fractal Studio","Stack Smash","Infinite Domino Cascade","Chromatic Compression","Scale Odyssey","TerraRoll")
    private val sceneCategories=listOf("GEOMETRY / 09","PARTICLES / 07","3D / 16","RAILWAY / 08","MATHEMATICS / 17","GAME / 18","3D / 19","PHYSICS / 20","SCIENCE / 21","ADVENTURE / 22")
    private fun sceneIndex()=sceneIds.indexOf(sceneId).coerceAtLeast(0)
    private fun defaultParameter()=when(sceneId){"recursive-squares"->4;"cube-continuum","helix-railway","fractal-studio","stack-smash","domino-cascade","chromatic-compression","scale-odyssey","terra-roll"->2;else->3}
    private fun parameterMax()=if(sceneId=="multiplication-reactor")6 else 4
    private fun variants()=when(sceneId){"recursive-squares"->squareVariants;"cube-continuum"->com.techwadh.engine.CubeContinuum.tracks.map{it.name};"helix-railway"->com.techwadh.engine.HelixRailway.profiles.map{it.name};"fractal-studio"->com.techwadh.engine.FractalRoutes.names;"stack-smash"->com.techwadh.engine.StackDesign.names;"domino-cascade"->DominoDesign.paths;"chromatic-compression"->CompressionDesign.choices[0];"scale-odyssey"->OdysseyDesign.choices[0];"terra-roll"->TerraDesign.choices[0];else->com.techwadh.engine.ReactorProfile.variants.map{it.title}}
    private var stackRow:LinearLayout?=null
    private var stackMode:TextView?=null
    private var stackTouch=false
    private var stackPending=false
    private val stackHold=Runnable{
        if(stackPending&&!gestureCanceled&&!gestureMoved&&sceneId=="stack-smash"&&!StudioRuntime.stackAutomatic()&&!exportPaused){
            stackPending=false;gestureZone=null;stackTouch=true;StudioRuntime.stackInput(true)
        }
    }
    private fun cancelStackHold(){monitor.removeCallbacks(stackHold);stackPending=false}
    private fun releaseStackTouch(){cancelStackHold();stackTouch=false;gestureZone=null;StudioRuntime.stackInput(false)}
    private lateinit var gestureSettings:FullscreenGestureSettings
    private var gestureLayers:TextLayers?=null
    private var gestureZone:GestureZone?=null
    private var gestureAction=GestureAction.OFF
    private var gestureX=0f;private var gestureY=0f
    private var gestureTime=0L;private var gestureCanceled=false
    private var gestureApplied=false;private var gestureMoved=false
    private var gestureStartValue=0
    private var volumeBar:SeekBar?=null
    private var volumeLabel:TextView?=null

    private fun togglePlayback(){
        playing=!playing
        if(::playButton.isInitialized)playButton.text=if(playing)"Pause" else "Play"
        val p=playing;send{it.setPlaying(p)}
    }
    private fun setGestureVolume(value:Int){
        volume=value.coerceIn(0,100)
        volumeBar?.progress=volume;volumeLabel?.text="Sound volume · "+volume+"%"
        getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("sound-volume",volume).apply()
        StudioRuntime.setVolume(volume/100f)
    }
    private fun setGestureSpeed(value:Int){
        val p=value.coerceIn(0,if(fantasyClock())3 else 7);speedBar?.progress=p
        val speed=(p+1)*0.25;speedText?.text=speedCaption(speed);send{it.setSpeed(speed)}
    }
    private fun capLabel(p:Int):String {
        if(sceneId=="multiplication-reactor")return "Particle cap  ·  "+com.techwadh.engine.ReactorProfile.caps[p]
        if(sceneId=="cube-continuum")return "Fit hold · "+com.techwadh.engine.CubeContinuum.dwells[p]+" s"
        if(sceneId=="helix-railway")return "Train length · "+com.techwadh.engine.HelixRailway.wagonCounts[p]+" wagons + locomotive"
        if(sceneId=="terra-roll")return "Course modules · "+TerraDesign.lengths[p]
        if(sceneId=="scale-odyssey")return "Cut rate · "+OdysseyDesign.rates[p]+" / sec"
        if(sceneId=="chromatic-compression")return "Layer count · "+CompressionDesign.counts[p]
        if(sceneId=="domino-cascade")return "Object count · "+DominoDesign.counts[p]
        if(sceneId=="stack-smash")return "Tower length · "+com.techwadh.engine.StackDesign.lengths[p]+" starting layers"
        if(sceneId=="fractal-studio")return "Zoom rate · "+com.techwadh.engine.FractalRoutes.rates[p]+" decades/s"
        val n=com.techwadh.engine.RecursiveSquares.side(p)
        return "Max depth "+p+"  ·  "+java.text.NumberFormat.getIntegerInstance().format(n*n)+" tiles"
    }
    private fun stepGesture(action:GestureAction,direction:Int):Boolean {
        when(action){
            GestureAction.OFF->return false
            GestureAction.VOLUME->{val v=(volume+direction*10).coerceIn(0,100);if(v==volume)return false;setGestureVolume(v)}
            GestureAction.SPEED->{val p=speedBar?.progress?:3;val v=(p+direction).coerceIn(0,7);if(p==v)return false;setGestureSpeed(v)}
            GestureAction.CAP->{
                val bar=parameterBar?:return false;val p=(bar.progress+direction).coerceIn(0,bar.max)
                if(p==bar.progress)return false
                bar.progress=p;parameterText?.text=capLabel(p)
                val resume=playing;send{it.setDepth(p);it.setPlaying(resume)}
            }
            GestureAction.LOOK->{val list=StudioLook.quickLooks;val i=list.indexOfFirst{it.second==look};applyGameLook(list[if(i<0){if(direction>0)0 else list.lastIndex}else GesturePolicy.cycle(i,direction,list.size)].second)}
            GestureAction.PALETTE->{val list=StudioLook.palettes;val i=list.indexOf(look.first to look.second);val p=list[if(i<0){if(direction>0)0 else list.lastIndex}else GesturePolicy.cycle(i,direction,list.size)];applyLook(look.copy(first=p.first,second=p.second))}
            GestureAction.BACKGROUND->{val list=StudioLook.backgrounds;val i=list.indexOfFirst{it.second==look.background};applyLook(look.copy(background=list[if(i<0){if(direction>0)0 else list.lastIndex}else GesturePolicy.cycle(i,direction,list.size)].second))}
            GestureAction.MATERIAL->applyLook(look.copy(style=GesturePolicy.cycle(look.style,direction,StudioLook.styles.size)))
            GestureAction.BACKDROP->applyLook(look.copy(backdrop=GesturePolicy.cycle(look.backdrop,direction,if(sceneId=="stack-smash")StackScenery.names.size else StudioLook.backdrops.size)))
            GestureAction.DESIGN->{if(ExportJobs.status.active||preparingExport)return false;setDesign(GesturePolicy.cycle(variant,direction,variants().size))}
            GestureAction.SHAPE->{
                if(sceneId=="chromatic-compression"){if(ExportJobs.status.active||preparingExport)return false;applyCompression(compressionDesign.copy(material=GesturePolicy.cycle(compressionDesign.material,direction,CompressionDesign.choices[1].size)));return true}
                if(sceneId=="domino-cascade"){if(ExportJobs.status.active||preparingExport)return false;applyDomino(dominoDesign.copy(model=GesturePolicy.cycle(dominoDesign.model,direction,DominoDesign.models.size)));return true}
                if(sceneId=="stack-smash"){if(ExportJobs.status.active||preparingExport)return false;setDesign(GesturePolicy.cycle(variant,direction,variants().size));return true}
                if(sceneId!="cube-continuum"||ExportJobs.status.active||preparingExport)return false
                val current=if(variant==5)ShapeDesign() else shapeDesign
                val index=ShapeDesign.shapePresets.indexOf(current.preset).coerceAtLeast(0)
                applyShapeDesign(current.copy(preset=ShapeDesign.shapePresets[GesturePolicy.cycle(index,direction,ShapeDesign.shapePresets.size)]))
            }
            GestureAction.PATTERN->{
                if(sceneId=="chromatic-compression"){if(ExportJobs.status.active||preparingExport)return false;applyCompression(compressionDesign.copy(palette=1-compressionDesign.palette));return true}
                if(sceneId=="domino-cascade"){if(ExportJobs.status.active||preparingExport)return false;applyDomino(dominoDesign.copy(palette=1-dominoDesign.palette));return true}
                if(sceneId!="cube-continuum"||variant==5||ExportJobs.status.active||preparingExport)return false
                applyShapeDesign(shapeDesign.copy(pattern=GesturePolicy.cycle(shapeDesign.pattern,direction,ShapeDesign.patterns.size),evolution=false))
            }
            GestureAction.DIRECTION->{
                if(sceneId=="domino-cascade"){if(ExportJobs.status.active||preparingExport)return false;applyDomino(dominoDesign.copy(direction=1-dominoDesign.direction));return true}
                if(sceneId!="cube-continuum"||variant==5||ExportJobs.status.active||preparingExport)return false
                applyShapeDesign(shapeDesign.copy(movement=GesturePolicy.cycle(shapeDesign.movement,direction,ShapeDesign.directions.size)))
            }
        }
        return true
    }
    private fun applyContinuous(travel:Float):Boolean {
        val magnitude=(abs(travel)-dp(24)).coerceAtLeast(0f)
        val signed=if(travel>0)magnitude else -magnitude
        return when(gestureAction){
            GestureAction.VOLUME->{val value=(gestureStartValue+signed/dp(2)).roundToInt().coerceIn(0,100);if(value==volume)false else{setGestureVolume(value);true}}
            GestureAction.SPEED->{val value=(gestureStartValue+signed/dp(36)).roundToInt().coerceIn(0,7);if(value==speedBar?.progress)false else{setGestureSpeed(value);true}}
            else->false
        }
    }
    override fun dispatchTouchEvent(event:MotionEvent):Boolean{
        if(terraTouch||terraButtonGesture){
            val i=event.actionIndex
            when(event.actionMasked){
                MotionEvent.ACTION_MOVE->{
                    val j=event.findPointerIndex(terraPrimary)
                    if(terraTouch&&j>=0){
                        val dx=(event.getX(j)+event.rawX-event.x-terraX)/dp(65)
                        val dz=(terraY-(event.getY(j)+event.rawY-event.y))/dp(65)
                        StudioRuntime.terraInput(dx.coerceIn(-1f,1f),dz.coerceIn(-1f,1f),true,false)
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN->{val kind=terraButtonAt(event.getX(i)+event.rawX-event.x,event.getY(i)+event.rawY-event.y);terraButton(kind,event.getPointerId(i))}
                MotionEvent.ACTION_POINTER_UP->{
                    val id=event.getPointerId(i)
                    if(id==terraBoostPointer){terraBoostPointer=-1;StudioRuntime.terraBoost(false)}
                    if(id==terraPrimary){terraTouch=false;terraPrimary=-1;StudioRuntime.terraInput(0f,0f,false,false);terraButtonGesture=true}
                }
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->releaseTerraTouch()
            }
            return true
        }
        if(sceneId=="terra-roll"&&!terraDesign.fantasy&&!pipMode&&!exportPaused&&!ExportJobs.status.active&&!preparingExport&&event.actionMasked==MotionEvent.ACTION_DOWN&&gestureLayers?.hitTest(event.rawX,event.rawY)!=true){
            val kind=terraButtonAt(event.rawX,event.rawY)
            if(kind!=0){terraButtonGesture=true;terraButton(kind,event.getPointerId(0));return true}
            val v=surface;val rect=android.graphics.Rect()
            if(v!=null&&v.getGlobalVisibleRect(rect)&&rect.contains(event.rawX.toInt(),event.rawY.toInt())&&(!collapsed||event.rawY<rect.bottom-dp(72))){
                // Lower half of the preview is the floating drag joystick;
                // top half and the bottom settings gesture remain available.
                if(event.rawY>rect.centerY()){terraTouch=true;terraPrimary=event.getPointerId(0);terraX=event.rawX;terraY=event.rawY;StudioRuntime.terraInput(0f,0f,true,true);return true}
            }
        }
        if(stackTouch){
            if(event.actionMasked==MotionEvent.ACTION_UP||event.actionMasked==MotionEvent.ACTION_CANCEL||event.actionMasked==MotionEvent.ACTION_POINTER_DOWN)releaseStackTouch()
            return true
        }
        if(event.actionMasked==MotionEvent.ACTION_DOWN)cancelStackHold()
        var manualStack=false
        if(sceneId=="stack-smash"&&!pipMode&&!exportPaused&&event.actionMasked==MotionEvent.ACTION_DOWN&&gestureLayers?.hitTest(event.rawX,event.rawY)!=true&&!StudioRuntime.stackAutomatic()){
            val v=surface;val rect=android.graphics.Rect()
            manualStack=v!=null&&v.getGlobalVisibleRect(rect)&&rect.contains(event.rawX.toInt(),event.rawY.toInt())
            if(manualStack&&!collapsed){stackTouch=true;StudioRuntime.stackInput(true);return true}
        }
        if(!collapsed||pipMode||!::gestureSettings.isInitialized){gestureZone=null;return super.dispatchTouchEvent(event)}
        if(event.actionMasked==MotionEvent.ACTION_DOWN){
            gestureZone=null;gestureCanceled=false;gestureApplied=false;gestureMoved=false
            if(gestureLayers?.hitTest(event.rawX,event.rawY)==true)return super.dispatchTouchEvent(event)
            val decor=window.decorView
            if(decor.width<=0||decor.height<=0)return super.dispatchTouchEvent(event)
            val zone=GesturePolicy.zone(event.x,event.y,decor.width.toFloat(),decor.height.toFloat(),dp(64).toFloat())
            val action=gestureSettings.action(zone)
            if(manualStack&&!com.techwadh.engine.StackTouchPolicy.reserveGesture(collapsed,gestureSettings.enabled,zone,action)){
                stackTouch=true;StudioRuntime.stackInput(true);return true
            }
            if(zone!=GestureZone.BOTTOM&&!gestureSettings.enabled)return super.dispatchTouchEvent(event)
            gestureZone=zone;gestureAction=action
            if(manualStack&&zone!=GestureZone.BOTTOM){stackPending=true;monitor.postDelayed(stackHold,com.techwadh.engine.StackTouchPolicy.HOLD_MS)}
            gestureX=event.x;gestureY=event.y;gestureTime=event.eventTime
            gestureStartValue=if(gestureAction==GestureAction.VOLUME)volume else speedBar?.progress?:3
            return true
        }
        val zone=gestureZone?:return super.dispatchTouchEvent(event)
        val dx=event.x-gestureX;val dy=event.y-gestureY
        if(!com.techwadh.engine.StackTouchPolicy.canHold(dx,dy,dp(12).toFloat())){gestureMoved=true;cancelStackHold()}
        when(event.actionMasked){
            MotionEvent.ACTION_POINTER_DOWN->{gestureCanceled=true;cancelStackHold();return true}
            MotionEvent.ACTION_MOVE->{
                if(!gestureCanceled&&(gestureAction==GestureAction.VOLUME||gestureAction==GestureAction.SPEED)){
                    GesturePolicy.signedTravel(zone,dx,dy,dp(24).toFloat())?.let{if(applyContinuous(it))gestureApplied=true}
                }
                return true
            }
            MotionEvent.ACTION_UP->{
                val pending=stackPending
                cancelStackHold();gestureZone=null
                if(gestureCanceled)return true
                if(pending&&!gestureMoved&&sceneId=="stack-smash"&&!StudioRuntime.stackAutomatic()){
                    StudioRuntime.stackInput(true);StudioRuntime.stackInput(false);return true
                }
                val travel=GesturePolicy.signedTravel(zone,dx,dy,dp(if(zone==GestureZone.BOTTOM)36 else 24).toFloat())
                if(zone==GestureZone.BOTTOM){
                    if(travel!=null){collapsed=false;haptic(window.decorView);panelUpdate?.invoke(false)}
                    return true
                }
                if(travel!=null){
                    val changed=if(gestureAction==GestureAction.VOLUME||gestureAction==GestureAction.SPEED){
                        if(gestureApplied)applyContinuous(travel) else stepGesture(gestureAction,if(travel>0)1 else -1)
                    }else stepGesture(gestureAction,if(travel>0)1 else -1)
                    if(changed||gestureApplied)haptic(window.decorView)
                }else if((sceneId!="stack-smash"||StudioRuntime.stackAutomatic())&&!gestureMoved&&gestureSettings.tapEnabled&&GesturePolicy.tap(dx,dy,event.eventTime-gestureTime,dp(12).toFloat())){
                    togglePlayback();haptic(window.decorView)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL->{cancelStackHold();gestureZone=null;return true}
            else->return true
        }
    }
    @Deprecated("Back fallback for clean preview")
    override fun onBackPressed(){
        if(collapsed&&!pipMode){collapsed=false;panelUpdate?.invoke(false)}else super.onBackPressed()
    }
    private var pipMode=false
    private var panelUpdate:((Boolean)->Unit)?=null
    private var backgroundLabel:TextView?=null
    private fun haptic(view:View){if(haptics)view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)}
    override fun onWindowFocusChanged(hasFocus:Boolean){super.onWindowFocusChanged(hasFocus);if(!hasFocus){releaseStackTouch();releaseTerraTouch()}}
    override fun onPictureInPictureModeChanged(inPip:Boolean,newConfig:android.content.res.Configuration){super.onPictureInPictureModeChanged(inPip,newConfig);if(inPip){releaseStackTouch();releaseTerraTouch()};pipMode=inPip;panelUpdate?.invoke(inPip||collapsed)}
    private var sceneId="recursive-squares"
    private var parameterBar:SeekBar?=null
    private var speedBar:SeekBar?=null
    private var parameterText:TextView?=null
    private var speedText:TextView?=null
    private var look=StudioLook()
    private lateinit var state: TextView
    private lateinit var gpu: TextView
    private lateinit var lookSummary: TextView
    private lateinit var playButton: TextView
    private val ink=0xffeaf1ff.toInt()
    private val muted=0xffa3b3cc.toInt()
    private val accent=0xff69e7d2.toInt()
    private val panel=0xff18243a.toInt()
    private fun dp(n:Int)=(n*resources.displayMetrics.density+0.5f).toInt()
    private fun rounded(color:Int,r:Int=16,stroke:Int=0)=GradientDrawable().apply {
        setColor(color); cornerRadius=dp(r).toFloat(); if(stroke!=0)setStroke(dp(1),stroke)
    }
    private fun label(s:String,size:Float,color:Int=ink,bold:Boolean=false)=TextView(this).apply {
        text=s; textSize=size; setTextColor(color); if(bold)setTypeface(typeface,Typeface.BOLD)
    }
    private fun send(action:(SquaresRenderer)->Unit) { val e=renderer?:return; surface?.queueEvent { action(e) } }
    private fun applyGameLook(value:StudioLook){applyLook(if(sceneId=="stack-smash"||sceneId=="domino-cascade")value.copy(backdrop=look.backdrop)else value)}
    private fun chooseStackScenery(){choose("Scenery presets · independent of game",StackScenery.names,look.backdrop){applyLook(look.copy(backdrop=it))}}
    private fun applyLook(value:StudioLook) {
        look=value
        getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("bg",look.background).putInt("a",look.first).putInt("b",look.second).putInt("style",look.style).putInt(when(sceneId){"stack-smash"->"stack-backdrop-v2";"domino-cascade"->"domino-backdrop-v1";else->"backdrop"},look.backdrop).apply()
        send { it.setLook(value) }
        if(::lookSummary.isInitialized)lookSummary.text=StudioLook.styles[look.style]+"  ·  "+(if(sceneId=="stack-smash")StackScenery.names else if(sceneId=="domino-cascade")listOf("Custom floor","Pearl studio","Midnight studio","Ivory studio") else StudioLook.backdrops)[look.backdrop]
    }
    private fun choose(title:String,items:List<String>,selected:Int,action:(Int)->Unit) {
        AlertDialog.Builder(this).setTitle(title).setSingleChoiceItems(items.toTypedArray(),selected){d,i->action(i);d.dismiss()}.setNegativeButton("Cancel",null).show()
    }
    private fun colorDialog(title:String,initial:Int,onColor:(Int)->Unit) {
        val body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(12),dp(20),dp(8))}
        val sample=TextView(this).apply { gravity=Gravity.CENTER; textSize=16f; setTypeface(typeface,Typeface.BOLD) }
        body.addView(sample,LinearLayout.LayoutParams(-1,dp(58)))
        val values=intArrayOf(Color.red(initial),Color.green(initial),Color.blue(initial))
        fun refresh(){val c=Color.rgb(values[0],values[1],values[2]);sample.background=rounded(c,12);sample.text=String.format(Locale.US,"#%06X",c and 0xffffff);sample.setTextColor(if(0.299*values[0]+0.587*values[1]+0.114*values[2]>140)Color.BLACK else Color.WHITE)}
        for(i in 0..2){
            val t=label(listOf("Red","Green","Blue")[i],14f,muted);body.addView(t)
            body.addView(SeekBar(this).apply{max=255;progress=values[i];contentDescription=t.text;progressTintList=ColorStateList.valueOf(accent);thumbTintList=ColorStateList.valueOf(accent)
                setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                    override fun onProgressChanged(s:SeekBar?,p:Int,fromUser:Boolean){values[i]=p;refresh()}
                    override fun onStartTrackingTouch(s:SeekBar?)=Unit
                    override fun onStopTrackingTouch(s:SeekBar?)=Unit
                })
            })
        }
        refresh()
        AlertDialog.Builder(this).setTitle(title).setView(body).setNegativeButton("Cancel",null).setPositiveButton("Apply"){_,_->onColor(Color.rgb(values[0],values[1],values[2]))}.show()
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        if(Build.VERSION.SDK_INT>=30){window.setDecorFitsSystemWindows(false);window.attributes=window.attributes.apply{layoutInDisplayCutoutMode=android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS}}
        else if(Build.VERSION.SDK_INT>=28)window.attributes=window.attributes.apply{layoutInDisplayCutoutMode=android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES}
        val prefs=getSharedPreferences("studio",MODE_PRIVATE)
        gestureSettings=FullscreenGestureSettings(prefs)
        look=StudioLook(prefs.getInt("bg",look.background),prefs.getInt("a",look.first),prefs.getInt("b",look.second),prefs.getInt("style",0).coerceIn(0,4),prefs.getInt("backdrop",1).coerceIn(0,3))
        sceneId=prefs.getString("scene","recursive-squares")?.takeIf{it in sceneIds}?:"recursive-squares"
        if(sceneId=="stack-smash")look=look.copy(backdrop=prefs.getInt("stack-backdrop-v2",look.backdrop).coerceIn(StackScenery.names.indices))
        if(sceneId=="domino-cascade")look=look.copy(backdrop=prefs.getInt("domino-backdrop-v1",1).coerceIn(0,3))
        StudioRuntime.initialize(this,sceneId)
        val runtime=StudioRuntime.state()
        sceneId=runtime.id;playing=runtime.playing
        loadDesign();volume=prefs.getInt("sound-volume",90).coerceIn(0,100);StudioRuntime.setVolume(volume/100f)
        haptics=prefs.getBoolean("haptics",true);soundEnabled=prefs.getBoolean("sound",true);StudioRuntime.setSound(soundEnabled)
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL; background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(0xff0b1220.toInt(),0xff111e35.toInt()));setPadding(dp(16),dp(10),dp(16),dp(10))}
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener{v,i->val b=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout());val hide=collapsed||pipMode;if(hide)v.setPadding(0,0,0,0) else v.setPadding(b.left+dp(12),b.top+dp(6),b.right+dp(12),b.bottom+dp(6));i}
        setContentView(root)
        val header=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
        header.addView(ImageView(this).apply{setImageResource(R.drawable.studio_icon);contentDescription="TechWadh Studio"},LinearLayout.LayoutParams(dp(44),dp(44)))
        val heading=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(10),0,0,0)}
        heading.addView(label("TECHWADH  /  STUDIO",13f,accent,true));val sceneTitle=label(sceneNames[sceneIndex()],21f,ink,true);heading.addView(sceneTitle)
        header.addView(heading,LinearLayout.LayoutParams(0,-2,1f));header.addView(label("B"+packageManager.getPackageInfo(packageName,0).versionCode,12f,muted,true));root.addView(header)
        val info=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(8),0,dp(5))}
        state=label("1 tile  ·  Level 0",17f,ink,true);info.addView(state,LinearLayout.LayoutParams(0,-2,1f))
        val category=label(sceneCategories[sceneIndex()],10f,accent,true);info.addView(category);root.addView(info)
        val library=label("CONCEPT LIBRARY  ·  "+sceneNames.size+" available  ›",13f,accent,true).apply{gravity=Gravity.CENTER_VERTICAL;minHeight=dp(44);setPadding(dp(12),0,dp(12),0);background=rounded(panel,12);isClickable=true;isFocusable=true};root.addView(library)
        val am=getSystemService(ActivityManager::class.java)
        gpu=label("Initializing GPU…",10f,muted).apply{maxLines=3}
        val preview=FrameLayout(this).apply{clipChildren=false;clipToPadding=false;background=rounded(0xff0a1020.toInt(),16,0xff31425c.toInt());setPadding(dp(1),dp(1),dp(1),dp(1))}
        root.addView(preview,LinearLayout.LayoutParams(-1,0,1.1f))
        var liveLayers:TextLayers?=null
        if(am.deviceConfigurationInfo.reqGlEsVersion>=0x30000){
            val view=GLSurfaceView(this)
            val engine=SquaresRenderer(sceneId){id,metric,report->runOnUiThread{if(!isDestroyed&&id==sceneId){state.text=metric;gpu.text=report;liveLayers?.setCounter(metric)}}}
            renderer=engine;surface=view
            view.setEGLContextClientVersion(3);view.setEGLConfigChooser(8,8,8,8,16,0);view.setPreserveEGLContextOnPause(false);view.setRenderer(engine)
            preview.addView(view,FrameLayout.LayoutParams(-1,-1));val initialVariant=selectedVariant();send{it.setLook(look);it.setVariant(initialVariant)}
        }else preview.addView(label("OpenGL ES 3.0 unavailable. Diagnostics remain available.",16f))
        frozenView=ImageView(this).apply{scaleType=ImageView.ScaleType.CENTER_CROP;visibility=View.GONE;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
        preview.addView(frozenView,FrameLayout.LayoutParams(-1,-1))
        terraOverlayEnabled=prefs.getBoolean("terra-overlay-v1",true)
        val terraHud=FrameLayout(this);terraOverlay=terraHud
        fun terraPad(title:String,w:Int,h:Int,g:Int,x:Int):TextView=label(title,13f,Color.WHITE,true).apply{
            gravity=Gravity.CENTER;background=rounded(0xc51b3043.toInt(),24,0x889de8dc.toInt())
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
            terraHud.addView(this,FrameLayout.LayoutParams(dp(w),dp(h),g).apply{bottomMargin=dp(78);leftMargin=dp(x);rightMargin=dp(x)})
        }
        terraPad("DRAG\nSTEER",76,76,Gravity.BOTTOM or Gravity.LEFT,12)
        terraJumpView=terraPad("JUMP",70,55,Gravity.BOTTOM or Gravity.RIGHT,12)
        terraBoostView=terraPad("BOOST",70,55,Gravity.BOTTOM or Gravity.RIGHT,88)
        preview.addView(terraHud,FrameLayout.LayoutParams(-1,-1));updateTerraOverlay()
        val textLayers=TextLayers(this,preview,prefs,::haptic)
        liveLayers=textLayers;gestureLayers=textLayers;textLayers.load(sceneId);textLayers.setClean(false)
        root.addView(gpu)
        val handle=label("━━━━  Settings  ·  Swipe down to hide",13f,accent,true).apply{gravity=Gravity.CENTER;minHeight=dp(44);background=rounded(panel,12);isClickable=true;isFocusable=true}
        root.addView(handle)
        val tabs=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL};root.addView(tabs)
        val scroll=ScrollView(this).apply{isFillViewport=false;isVerticalScrollBarEnabled=false}
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val controls=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(0,dp(6),0,dp(4))}
        scroll.addView(controls)
        fun updatePanel(hide:Boolean){
            updateTerraOverlay()
            textLayers.setClean(hide&&!pipMode)
            tabs.visibility=if(hide)View.GONE else View.VISIBLE
            preview.layoutParams=if(hide)LinearLayout.LayoutParams(-1,-1) else LinearLayout.LayoutParams(-1,0,1.35f)
            scroll.visibility=if(hide)View.GONE else View.VISIBLE
            header.visibility=if(hide)View.GONE else View.VISIBLE
            info.visibility=if(hide)View.GONE else View.VISIBLE
            library.visibility=if(hide)View.GONE else View.VISIBLE
            gpu.visibility=if(hide)View.GONE else View.VISIBLE
            handle.visibility=if(hide)View.GONE else View.VISIBLE
            handle.text="━━━━  Settings  ·  Swipe down to hide"
            preview.setPadding(if(hide)0 else dp(1),if(hide)0 else dp(1),if(hide)0 else dp(1),if(hide)0 else dp(1))
            root.setPadding(if(hide)0 else dp(16),if(hide)0 else dp(10),if(hide)0 else dp(16),if(hide)0 else dp(10))
            if(Build.VERSION.SDK_INT>=30&&!pipMode){
                window.insetsController?.let{c->c.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE;if(hide)c.hide(WindowInsets.Type.systemBars()) else c.show(WindowInsets.Type.systemBars())}
            }
            if(Build.VERSION.SDK_INT<30){window.decorView.systemUiVisibility=if(hide)5894 else 0}
            root.requestLayout();preview.requestLayout();root.requestApplyInsets()
        }
        panelUpdate={hide->updatePanel(hide)}
        var swipeStart=0f
        handle.setOnClickListener{collapsed=!collapsed;haptic(handle);updatePanel(collapsed)}
        handle.setOnTouchListener{v,event->
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->{swipeStart=event.rawY;true}
                MotionEvent.ACTION_UP->{val delta=event.rawY-swipeStart;if(kotlin.math.abs(delta)>dp(20)){collapsed=delta>0;haptic(v);updatePanel(collapsed)}else v.performClick();true}
                MotionEvent.ACTION_MOVE,MotionEvent.ACTION_CANCEL->true
                else->false
            }
        }
        val groups=linkedMapOf<String,LinearLayout>()
        var current=controls
        fun section(title:String){
            current=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
            groups[title]=current;controls.addView(current,LinearLayout.LayoutParams(-1,-2))
        }
        fun row():LinearLayout=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;current.addView(this,LinearLayout.LayoutParams(-1,-2))}
        fun action(row:LinearLayout,title:String,primary:Boolean=false,click:()->Unit):TextView=label(title,13f,if(primary)0xff09201c.toInt() else ink,true).apply{
            gravity=Gravity.CENTER;minHeight=dp(44);background=rounded(if(primary)accent else panel,12);isClickable=true;isFocusable=true;setPadding(dp(5),dp(5),dp(5),dp(5));setOnClickListener{haptic(this);click()}
            row.addView(this,LinearLayout.LayoutParams(0,-2,1f).apply{setMargins(dp(2),dp(3),dp(2),dp(3))})
        }
        section("Play")
        val playRow=row()
        playButton=action(playRow,if(playing)"Pause" else "Play",true){togglePlayback()}
        action(playRow,"Restart"){send{it.reset()}}
        action(playRow,"Diagnostics"){startActivity(Intent(this,DiagnosticsActivity::class.java))}
        fun slider(title:String,maxValue:Int,initial:Int,parameter:Boolean,changed:(Int)->String){
            val text=label(title,13f,muted);current.addView(text)
            val bar=SeekBar(this).apply{max=maxValue;progress=initial;contentDescription=title;progressTintList=ColorStateList.valueOf(accent);thumbTintList=ColorStateList.valueOf(accent)
                setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                    override fun onProgressChanged(s:SeekBar?,p:Int,fromUser:Boolean){if(fromUser)text.text=changed(p)}
                    override fun onStartTrackingTouch(s:SeekBar?)=Unit
                    override fun onStopTrackingTouch(s:SeekBar?)=Unit
                })
            }
            current.addView(bar)
            if(parameter){parameterBar=bar;parameterText=text}else{speedBar=bar;speedText=text}
        }
        fun parameterLabel(p:Int):String=capLabel(p)
        val initial=runtime.parameter
        slider(parameterLabel(initial),parameterMax(),initial,true){p->
            if(sceneId=="recursive-squares"){playing=false;playButton.text="Play"}
            send{it.setDepth(p)};parameterLabel(p)
        }
        slider(speedCaption(if(fantasyClock())minOf(1.0,runtime.speed)else runtime.speed),if(fantasyClock())3 else 7,(runtime.speed*4).toInt()-1,false){p->val speed=(p+1)*0.25;send{it.setSpeed(speed)};speedCaption(speed)}
        designSummary=label("",13f,muted);current.addView(checkNotNull(designSummary))
        val variantRow=row()
        action(variantRow,"Choose design"){choose("Concept designs",variants(),variant){i->setDesign(i)}}
        val studioRow=row();shapeStudioRow=studioRow
        action(studioRow,"Shape Studio · Customize"){shapeStudio()}
        val worlds=row();worldRow=worlds
        action(worlds,"Cinematic Worlds · 6 journeys"){chooseRailWorld()}
        action(worlds,"Filament · Journey Lab"){if(!ExportJobs.status.active&&!preparingExport){StudioRuntime.play(false);playing=false;playButton.text="Play";StudioRuntime.setLabAudio(true);startActivity(Intent(this,FlagshipActivity::class.java))}}
        val railwayRow=row();railStudioRow=railwayRow
        action(railwayRow,"Railway Studio · Route / Camera / Train"){railSettings()}
        val gameRow=row();stackRow=gameRow
        stackMode=action(gameRow,"Manual · Hold to smash"){if(sceneId=="stack-smash"){val auto=!StudioRuntime.stackAutomatic();StudioRuntime.stackAuto(auto);stackMode?.text=if(auto)"Auto run · ON" else "Manual · Hold to smash"}}
        action(gameRow,"Fullscreen play"){collapsed=true;updatePanel(true)}
        action(gameRow,"Scenery"){chooseStackScenery()}
        val dominoControls=row();dominoRow=dominoControls
        action(dominoControls,"Domino Studio · Customize"){dominoStudio()}
        action(dominoControls,"Fullscreen"){collapsed=true;updatePanel(true)}
        val compressionControls=row();compressionRow=compressionControls
        action(compressionControls,"Compression Studio · Customize"){compressionStudio()}
        action(compressionControls,"Fullscreen"){collapsed=true;updatePanel(true)}
        val odysseyControls=row();odysseyRow=odysseyControls
        action(odysseyControls,"Scale Odyssey · Customize"){odysseyStudio()}
        action(odysseyControls,"Fullscreen"){collapsed=true;updatePanel(true)}
        val odysseySteps=row();odysseyStepRow=odysseySteps
        action(odysseySteps,"Previous cut"){if(!ExportJobs.status.active&&!preparingExport){playing=true;playButton.text="Pause";send{it.odysseyCut(-1)}}}
        action(odysseySteps,"Next cut"){if(!ExportJobs.status.active&&!preparingExport){playing=true;playButton.text="Pause";send{it.odysseyCut(1)}}}
        action(odysseySteps,"Go to cut"){odysseySeek()}
        val terraControls=row();terraRow=terraControls
        action(terraControls,"TerraRoll · Customize"){terraStudio()}
        action(terraControls,"Auto experience"){choose("Auto experience",TerraDesign.choices[13],terraDesign.chaos){i->applyTerra(terraDesign.copy(chaos=i,course=2,mode=1,camera=4,studio=if(i>0)maxOf(1,terraDesign.studio) else terraDesign.studio))}}
        action(terraControls,"Ultimate course"){applyTerra(terraDesign.copy(chaos=maxOf(1,terraDesign.chaos),course=2,mode=1,studio=maxOf(1,terraDesign.studio),ultimate=!terraDesign.ultimate))}
        action(terraControls,"Studio HUD"){choose("Studio presentation",TerraDesign.choices[14],terraDesign.studio){i->applyTerra(terraDesign.copy(studio=i))}}
        action(terraControls,"Fullscreen"){collapsed=true;updatePanel(true)}
        val terraPlay=row();terraPlayRow=terraPlay
        terraModeLabel=action(terraPlay,"Switch to Manual"){applyTerra(terraDesign.copy(mode=if(terraDesign.mode==0)1 else 0))}
        action(terraPlay,"Retry checkpoint"){if(!ExportJobs.status.active&&!preparingExport){playing=true;playButton.text="Pause";StudioRuntime.terraRetry()}}
        action(terraPlay,"Controls"){AlertDialog.Builder(this).setTitle("TerraRoll controls").setMessage("Drag: up forward, down reverse, left/right steer. Hold still to brake. JUMP uses a grounded physics impulse; hold BOOST to spend energy. Drag and jump can be used together. In Auto, release returns control to the pilot. Tilt is optional in Customize. Hide control overlays for clean recording.").setPositiveButton("OK",null).show()}
        val terraArcade=row();terraArcadeRow=terraArcade
        action(terraArcade,"Endless"){applyTerra(terraDesign.copy(course=2))}
        action(terraArcade,"Stunt course"){applyTerra(terraDesign.copy(course=1))}
        action(terraArcade,"Show / hide HUD controls"){terraOverlayEnabled=!terraOverlayEnabled;prefs.edit().putBoolean("terra-overlay-v1",terraOverlayEnabled).apply();updateTerraOverlay()}
        refreshDesign()
        library.setOnClickListener{
            choose("Concept library",listOf("09 · Recursive Squares","07 · Multiplication Reactor","16 · Cube Continuum","08 · Helix Railway","17 · Infinite Fractal Studio","18 · Stack Smash","19 · Infinite Domino Cascade","20 · Chromatic Compression","21 · Scale Odyssey","22 · TerraRoll"),sceneIndex()){i->
                val id=sceneIds[i]
                if(id!=sceneId){
                    releaseTerraTouch();sceneId=id;prefs.edit().putString("scene",id).apply()
                    applyLook(look.copy(backdrop=if(id=="stack-smash")prefs.getInt("stack-backdrop-v2",prefs.getInt("backdrop",1)).coerceIn(StackScenery.names.indices)else if(id=="domino-cascade")prefs.getInt("domino-backdrop-v1",1).coerceIn(0,3)else prefs.getInt("backdrop",1).coerceIn(StudioLook.backdrops.indices)))
                    sceneTitle.text=sceneNames[i]
                    category.text=sceneCategories[i]
                    state.text="Loading scene…";playing=true;playButton.text="Pause"
                    val p=defaultParameter()
                    parameterBar?.max=parameterMax();parameterBar?.progress=p;parameterText?.text=parameterLabel(p)
                    parameterBar?.contentDescription=when(i){0->"Maximum subdivision depth";1->"Particle limit";2->"Fit hold duration";3->"Train length";4->"Zoom rate";5->"Tower length";7->"Layer count";8->"Cut rate";9->"Course modules";else->"Object count"}
                    speedBar?.progress=3;speedText?.text="Speed 1.0×"
                    loadDesign();val v=selectedVariant()
                    send{it.select(id);it.setVariant(v)}
                    textLayers.load(id)
                }
            }
        }
        section("Look")
        lookSummary=label("",13f,muted);current.addView(lookSummary)
        val r1=row()
        action(r1,"Style"){choose("Scene material",StudioLook.styles,look.style){applyLook(look.copy(style=it))}}
        action(r1,"Background"){choose("Background preset",StudioLook.backgrounds.map{it.first},-1){applyLook(look.copy(background=StudioLook.backgrounds[it].second))}}
        action(r1,"Backdrop"){choose(if(sceneId=="stack-smash")"Scenic environment" else "Background style",if(sceneId=="stack-smash")StackScenery.names else if(sceneId=="domino-cascade")listOf("Custom floor","Pearl studio","Midnight studio","Ivory studio") else StudioLook.backdrops,look.backdrop){applyLook(look.copy(backdrop=it))}}
        val r2=row()
        action(r2,"Palette"){choose("Scene palette",listOf("Aurora","Sunset","Lagoon","Gold","Silver","Amethyst"),-1){val p=StudioLook.palettes[it];applyLook(look.copy(first=p.first,second=p.second))}}
        action(r2,"Color A"){colorDialog("First scene color",look.first){applyLook(look.copy(first=it))}}
        action(r2,"Color B"){colorDialog("Second scene color",look.second){applyLook(look.copy(second=it))}}
        val presetRow=row()
        action(presetRow,"Quick looks"){choose("Complete look presets",StudioLook.quickLooks.map{it.first},StudioLook.quickLooks.indexOfFirst{it.second==look}){applyGameLook(StudioLook.quickLooks[it].second)}}
        action(presetRow,"Custom BG"){colorDialog("Custom background",look.background){applyLook(look.copy(background=it))}}
        val r3=row()
        action(r3,"Background color"){colorDialog("Custom background",look.background){applyLook(look.copy(background=it))}}
        action(r3,"Reset look"){applyGameLook(StudioLook())}
        section("Text")
        fun editText(add:Boolean){
            if(add&&textLayers.all.count{!it.id.startsWith("live-")}>=textLayers.capacity){Toast.makeText(this,"Maximum 12 text layers",Toast.LENGTH_SHORT).show();return}
            if(!add&&(textLayers.selected==null||textLayers.selectedId?.startsWith("live-")==true)){Toast.makeText(this,"Add or select a text layer first",Toast.LENGTH_SHORT).show();return}
            val input=EditText(this).apply{setText(if(add)"" else textLayers.selected?.text.orEmpty());hint="Type in any supported language";maxLines=5;filters=arrayOf(android.text.InputFilter.LengthFilter(240))}
            AlertDialog.Builder(this).setTitle(if(add)"Add text layer" else "Edit selected text").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Apply"){_,_->if(add)textLayers.add(input.text.toString())else textLayers.update(text=input.text.toString())}.show()
        }
        val creator=row()
        action(creator,"Add text"){editText(true)}
        action(creator,"Layers"){
            val all=textLayers.all
            if(all.isEmpty())Toast.makeText(this,"No text layers yet",Toast.LENGTH_SHORT).show()
            else choose("Select text layer",all.map{it.text.take(45)},all.indexOfFirst{it.id==textLayers.selectedId}){textLayers.select(all[it].id)}
        }
        action(creator,"Edit text"){editText(false)}
        val textRow=row()
        action(textRow,"Text color"){textLayers.selected?.let{l->colorDialog("Text color",l.color){textLayers.update(color=it)}}}
        action(textRow,"Text size"){if(textLayers.selected!=null)choose("Text size",listOf("Small","Medium","Large","Extra large"),-1){textLayers.update(size=floatArrayOf(16f,22f,30f,40f)[it])}}
        action(textRow,"Delete text"){if(textLayers.selected!=null)AlertDialog.Builder(this).setMessage("Delete selected text layer?").setNegativeButton("Cancel",null).setPositiveButton("Delete"){_,_->textLayers.remove()}.show()}
        val heads=row()
        action(heads,"Live title"){textLayers.toggleLive("live-title")}
        action(heads,"Live count"){textLayers.toggleLive("live-counter")}
        section("Audio")
        val volumeText=label("Sound volume · "+volume+"%",13f,muted);volumeLabel=volumeText;current.addView(volumeText)
        val volumeSlider=SeekBar(this).apply{max=100;progress=volume;contentDescription="Sound volume";progressTintList=ColorStateList.valueOf(accent);thumbTintList=ColorStateList.valueOf(accent)
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(s:SeekBar?,p:Int,fromUser:Boolean){if(fromUser)setGestureVolume(p)}
                override fun onStartTrackingTouch(s:SeekBar?)=Unit
                override fun onStopTrackingTouch(s:SeekBar?)=Unit
            })
        }
        volumeBar=volumeSlider;current.addView(volumeSlider)
        val audioRow=row()
        lateinit var audioButton:TextView
        audioButton=action(audioRow,if(soundEnabled)"Sound ON" else "Sound OFF"){soundEnabled=!soundEnabled;prefs.edit().putBoolean("sound",soundEnabled).apply();StudioRuntime.setSound(soundEnabled);audioButton.text=if(soundEnabled)"Sound ON" else "Sound OFF"}
        lateinit var hapButton:TextView
        hapButton=action(audioRow,if(haptics)"Haptic ON" else "Haptic OFF"){haptics=!haptics;prefs.edit().putBoolean("haptics",haptics).apply();hapButton.text=if(haptics)"Haptic ON" else "Haptic OFF"}
        section("System")
        val exportRow=row()
        action(exportRow,"Quick export"){exportScene(textLayers)}
        action(exportRow,"Export status"){showExportStatus()}
        exportStatusLabel=label("No export running",12f,muted);current.addView(exportStatusLabel)
        val captureRow=row()
        action(captureRow,"Record live"){startTake()}
        action(captureRow,"Stop & save"){LiveCapture.stop()}
        captureLabel=label("Live session idle",12f,muted);current.addView(captureLabel)
        val takeRow=row()
        action(takeRow,"Export saved take"){
            if(LiveCapture.state.active||LiveCapture.state.saving)Toast.makeText(this,"Stop and save first",Toast.LENGTH_SHORT).show()
            else{
                 val takes=LiveCapture.library(this,sceneId)
                 if(takes.isEmpty())Toast.makeText(this,"No saved take for this concept",Toast.LENGTH_SHORT).show()
                 else choose("Recorded take library",takes.map{java.text.SimpleDateFormat("dd MMM HH:mm",java.util.Locale.getDefault()).format(java.util.Date(it.file.lastModified()))+" · "+it.seconds+" s"},-1){i->exportScene(textLayers,takes[i])}
             }
        }
        val gestureRow=row()
        lateinit var gestureToggle:TextView
        gestureToggle=action(gestureRow,if(gestureSettings.enabled)"Gestures ON" else "Gestures OFF"){
            gestureSettings.enabled=!gestureSettings.enabled
            gestureToggle.text=if(gestureSettings.enabled)"Gestures ON" else "Gestures OFF"
        }
        action(gestureRow,"Customize gestures"){
            fun editMapping(){
                val zones=listOf(GestureZone.LEFT,GestureZone.RIGHT,GestureZone.TOP,GestureZone.CENTER)
                val entries=zones.map{it.title+" · "+gestureSettings.action(it).title}+listOf("Tap · "+if(gestureSettings.tapEnabled)"Play / Pause" else "Disabled","Bottom swipe up · Open settings (fixed)")
                AlertDialog.Builder(this).setTitle("Invisible fullscreen controls")
                    .setItems(entries.toTypedArray()){_,index->
                        when{
                            index<zones.size->{val zone=zones[index];val options=GestureAction.entries;choose(zone.title,options.map{it.title},options.indexOf(gestureSettings.action(zone))){gestureSettings.set(zone,options[it]);editMapping()}}
                            index==zones.size->choose("Tap empty scene",listOf("Disabled","Play / Pause"),if(gestureSettings.tapEnabled)1 else 0){gestureSettings.tapEnabled=it==1;editMapping()}
                            else->editMapping()
                        }
                    }.setNeutralButton("Reset defaults"){_,_->gestureSettings.reset();gestureToggle.text="Gestures ON";editMapping()}
                    .setNegativeButton("Done",null).show()
            }
            editMapping()
        }
        val guide=row()
        action(guide,"Gesture guide"){
            val mapping=listOf(GestureZone.LEFT,GestureZone.RIGHT,GestureZone.TOP,GestureZone.CENTER).joinToString("\n"){z->z.title+" · "+gestureSettings.action(z).title}
            AlertDialog.Builder(this).setTitle("Clean preview gestures").setMessage(mapping+"\n\nLeft/right zones: swipe up/down. Top/middle: swipe left/right. Tap empty scene for play/pause if enabled. Bottom swipe up always opens settings. Text drag and pinch take priority. No visible gesture controls in clean preview.").setPositiveButton("OK",null).show()
        }
        val bgRow=row()
        backgroundLabel=action(bgRow,if(StudioRuntime.isBackground())"Background ON" else "Background OFF"){
            if(StudioRuntime.isBackground()){stopService(Intent(this,SimulationService::class.java));backgroundLabel?.text="Background OFF"}
            else{
                if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),51)}
                runCatching{startForegroundService(Intent(this,SimulationService::class.java))}.onSuccess{backgroundLabel?.text="Background ON"}.onFailure{Toast.makeText(this,"Background start failed: "+it.message,Toast.LENGTH_LONG).show()}
            }
        }
        action(bgRow,"Mini window"){
            if(packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)){
                runCatching{enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(9,16)).build())}.onFailure{Toast.makeText(this,"Mini window unavailable",Toast.LENGTH_SHORT).show()}
            }else Toast.makeText(this,"Mini window unsupported",Toast.LENGTH_SHORT).show()
        }
        val tabViews=linkedMapOf<String,TextView>()
        fun showTab(name:String){
            groups.forEach{(key,view)->view.visibility=if(key==name)View.VISIBLE else View.GONE}
            tabViews.forEach{(key,view)->view.background=rounded(if(key==name)accent else panel,10);view.setTextColor(if(key==name)0xff09201c.toInt() else ink)}
            scroll.scrollTo(0,0)
        }
        for(name in groups.keys){val t=action(tabs,name){showTab(name)};tabViews[name]=t}
        showTab("Play")
        applyLook(look)
    }
    override fun onStart(){super.onStart();activityStarted=true;updateTerraOverlay();if(ExportJobs.status.active)showFrozen() else resumePreview();monitor.removeCallbacks(refreshJobs);monitor.post(refreshJobs);backgroundLabel?.text=if(StudioRuntime.isBackground())"Background ON" else "Background OFF"}
    override fun onStop(){releaseStackTouch();releaseTerraTouch();activityStarted=false;updateTerraTilt();cancelPreparation();monitor.removeCallbacks(refreshJobs);LiveCapture.stop();surface?.onPause();StudioRuntime.setVisible(false);super.onStop()}
    override fun onDestroy(){cancelPreparation();monitor.removeCallbacks(refreshJobs);frozenView?.setImageDrawable(null);if(!ExportJobs.status.active)FrozenPreview.bitmap=null;super.onDestroy()}
}
