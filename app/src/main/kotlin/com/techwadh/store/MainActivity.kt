package com.techwadh.store

import android.app.Activity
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
import android.view.WindowInsets
import android.widget.*
import java.util.Locale

class MainActivity : Activity() {
    private var surface: GLSurfaceView? = null
    private var renderer: SquaresRenderer? = null
    private var playing=true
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
    private fun applyLook(value:StudioLook) {
        look=value
        getSharedPreferences("studio",MODE_PRIVATE).edit().putInt("bg",look.background).putInt("a",look.first).putInt("b",look.second).putInt("style",look.style).putInt("backdrop",look.backdrop).apply()
        send { it.setLook(value) }
        if(::lookSummary.isInitialized)lookSummary.text=StudioLook.styles[look.style]+"  ·  "+StudioLook.backdrops[look.backdrop]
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
        val prefs=getSharedPreferences("studio",MODE_PRIVATE)
        look=StudioLook(prefs.getInt("bg",look.background),prefs.getInt("a",look.first),prefs.getInt("b",look.second),prefs.getInt("style",0).coerceIn(0,4),prefs.getInt("backdrop",1).coerceIn(0,3))
        sceneId=prefs.getString("scene","recursive-squares")?.takeIf{it=="recursive-squares"||it=="multiplication-reactor"}?:"recursive-squares"
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL; background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(0xff0b1220.toInt(),0xff111e35.toInt()));setPadding(dp(16),dp(10),dp(16),dp(10))}
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener{v,i->val b=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout());v.setPadding(b.left+dp(16),b.top+dp(10),b.right+dp(16),b.bottom+dp(10));i}
        setContentView(root)
        val header=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
        header.addView(ImageView(this).apply{setImageResource(R.drawable.studio_icon);contentDescription="TechWadh Studio"},LinearLayout.LayoutParams(dp(44),dp(44)))
        val heading=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(10),0,0,0)}
        heading.addView(label("TECHWADH  /  STUDIO",13f,accent,true));val sceneTitle=label(if(sceneId=="recursive-squares")"Recursive Squares" else "Multiplication Reactor",21f,ink,true);heading.addView(sceneTitle)
        header.addView(heading,LinearLayout.LayoutParams(0,-2,1f));header.addView(label("B03",12f,muted,true));root.addView(header)
        val info=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(8),0,dp(5))}
        state=label("1 tile  ·  Level 0",17f,ink,true);info.addView(state,LinearLayout.LayoutParams(0,-2,1f))
        val category=label(if(sceneId=="recursive-squares")"GEOMETRY / 09" else "PARTICLES / 07",10f,accent,true);info.addView(category);root.addView(info)
        val library=label("CONCEPT LIBRARY  ·  2 available  ›",13f,accent,true).apply{gravity=Gravity.CENTER_VERTICAL;minHeight=dp(44);setPadding(dp(12),0,dp(12),0);background=rounded(panel,12);isClickable=true;isFocusable=true};root.addView(library)
        val am=getSystemService(ActivityManager::class.java)
        gpu=label("Initializing GPU…",10f,muted).apply{maxLines=3}
        val preview=FrameLayout(this).apply{background=rounded(0xff0a1020.toInt(),16,0xff31425c.toInt());setPadding(dp(1),dp(1),dp(1),dp(1))}
        root.addView(preview,LinearLayout.LayoutParams(-1,0,1.1f))
        if(am.deviceConfigurationInfo.reqGlEsVersion>=0x30000){
            val view=GLSurfaceView(this)
            val engine=SquaresRenderer(sceneId){id,metric,report->runOnUiThread{if(!isDestroyed&&id==sceneId){state.text=metric;gpu.text=report}}}
            renderer=engine;surface=view
            view.setEGLContextClientVersion(3);view.setEGLConfigChooser(8,8,8,8,0,0);view.setPreserveEGLContextOnPause(false);view.setRenderer(engine)
            preview.addView(view,FrameLayout.LayoutParams(-1,-1));send{it.setLook(look)}
        }else preview.addView(label("OpenGL ES 3.0 unavailable. Diagnostics remain available.",16f))
        root.addView(gpu)
        val scroll=ScrollView(this).apply{isFillViewport=false;isVerticalScrollBarEnabled=false}
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val controls=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(0,dp(6),0,dp(4))}
        scroll.addView(controls)
        fun section(title:String){controls.addView(label(title,12f,accent,true).apply{setPadding(0,dp(10),0,dp(5))})}
        fun row():LinearLayout=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;controls.addView(this,LinearLayout.LayoutParams(-1,-2))}
        fun action(row:LinearLayout,title:String,primary:Boolean=false,click:()->Unit):TextView=label(title,13f,if(primary)0xff09201c.toInt() else ink,true).apply{
            gravity=Gravity.CENTER;minHeight=dp(44);background=rounded(if(primary)accent else panel,12);isClickable=true;isFocusable=true;setPadding(dp(5),dp(5),dp(5),dp(5));setOnClickListener{click()}
            row.addView(this,LinearLayout.LayoutParams(0,-2,1f).apply{setMargins(dp(2),dp(3),dp(2),dp(3))})
        }
        section("PLAYBACK")
        val playRow=row()
        playButton=action(playRow,"Pause",true){playing=!playing;playButton.text=if(playing)"Pause" else "Play";val p=playing;send{it.setPlaying(p)}}
        action(playRow,"Restart"){send{it.reset()}}
        action(playRow,"Diagnostics"){startActivity(Intent(this,DiagnosticsActivity::class.java))}
        fun slider(title:String,maxValue:Int,initial:Int,parameter:Boolean,changed:(Int)->String){
            val text=label(title,13f,muted);controls.addView(text)
            val bar=SeekBar(this).apply{max=maxValue;progress=initial;contentDescription=title;progressTintList=ColorStateList.valueOf(accent);thumbTintList=ColorStateList.valueOf(accent)
                setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                    override fun onProgressChanged(s:SeekBar?,p:Int,fromUser:Boolean){if(fromUser)text.text=changed(p)}
                    override fun onStartTrackingTouch(s:SeekBar?)=Unit
                    override fun onStopTrackingTouch(s:SeekBar?)=Unit
                })
            }
            controls.addView(bar)
            if(parameter){parameterBar=bar;parameterText=text}else{speedBar=bar;speedText=text}
        }
        fun parameterLabel(p:Int):String {
            if(sceneId=="multiplication-reactor")return "Particle cap  ·  "+intArrayOf(64,128,256,512,1024)[p]
            val n=com.techwadh.engine.RecursiveSquares.side(p)
            return "Max depth "+p+"  ·  "+java.text.NumberFormat.getIntegerInstance().format(n*n)+" tiles"
        }
        val initial=if(sceneId=="recursive-squares")4 else 3
        slider(parameterLabel(initial),4,initial,true){p->
            if(sceneId=="recursive-squares"){playing=false;playButton.text="Play"}
            send{it.setDepth(p)};parameterLabel(p)
        }
        slider("Speed 1.0×",7,3,false){p->val speed=(p+1)*0.25;send{it.setSpeed(speed)};"Speed "+speed+"×"}
        library.setOnClickListener{
            choose("Concept library",listOf("09 · Recursive Squares","07 · Multiplication Reactor"),if(sceneId=="recursive-squares")0 else 1){i->
                val id=if(i==0)"recursive-squares" else "multiplication-reactor"
                if(id!=sceneId){
                    sceneId=id;prefs.edit().putString("scene",id).apply()
                    sceneTitle.text=if(i==0)"Recursive Squares" else "Multiplication Reactor"
                    category.text=if(i==0)"GEOMETRY / 09" else "PARTICLES / 07"
                    state.text="Loading scene…";playing=true;playButton.text="Pause"
                    val p=if(i==0)4 else 3
                    parameterBar?.progress=p;parameterText?.text=parameterLabel(p)
                    parameterBar?.contentDescription=if(i==0)"Maximum subdivision depth" else "Particle limit"
                    speedBar?.progress=3;speedText?.text="Speed 1.0×"
                    send{it.select(id)}
                }
            }
        }
        section("LOOK & FEEL")
        lookSummary=label("",13f,muted);controls.addView(lookSummary)
        val r1=row()
        action(r1,"Style"){choose("Scene material",StudioLook.styles,look.style){applyLook(look.copy(style=it))}}
        action(r1,"Background"){choose("Background preset",StudioLook.backgrounds.map{it.first},-1){applyLook(look.copy(background=StudioLook.backgrounds[it].second))}}
        action(r1,"Backdrop"){choose("Background style",StudioLook.backdrops,look.backdrop){applyLook(look.copy(backdrop=it))}}
        val r2=row()
        action(r2,"Palette"){choose("Scene palette",listOf("Aurora","Sunset","Lagoon","Gold","Silver","Amethyst"),-1){val p=StudioLook.palettes[it];applyLook(look.copy(first=p.first,second=p.second))}}
        action(r2,"Color A"){colorDialog("First scene color",look.first){applyLook(look.copy(first=it))}}
        action(r2,"Color B"){colorDialog("Second scene color",look.second){applyLook(look.copy(second=it))}}
        val r3=row()
        action(r3,"Custom BG"){colorDialog("Custom background",look.background){applyLook(look.copy(background=it))}}
        action(r3,"Reset look"){applyLook(StudioLook())}
        applyLook(look)
    }
    override fun onStart(){super.onStart();surface?.onResume();send{it.resumeClock()}}
    override fun onStop(){surface?.onPause();super.onStop()}
}
