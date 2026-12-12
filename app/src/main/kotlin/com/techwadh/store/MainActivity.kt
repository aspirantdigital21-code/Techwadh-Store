package com.techwadh.store

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.opengl.GLSurfaceView
import android.view.Gravity
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

/** Native studio preview; scene and controls stay separate from GL thread. */
class MainActivity : Activity() {
    private var surface: GLSurfaceView? = null
    private var renderer: SquaresRenderer? = null
    private var playing = true
    private lateinit var playButton: Button
    private lateinit var state: TextView
    private lateinit var gpu: TextView
    private val bg = Color.rgb(10,15,26)
    private fun dp(n: Int) = (n * resources.displayMetrics.density + 0.5f).toInt()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; setBackgroundColor(bg)
            setPadding(dp(16),dp(12),dp(16),dp(12))
        }
        if (Build.VERSION.SDK_INT >= 30) root.setOnApplyWindowInsetsListener { v,i ->
            val b=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(b.left+dp(16),b.top+dp(12),b.right+dp(16),b.bottom+dp(12)); i
        }
        setContentView(root)
        fun label(s:String, size:Float, color:Int=Color.WHITE):TextView = TextView(this).apply {
            text=s; textSize=size; setTextColor(color)
        }
        val muted=0xffa6b3cc.toInt()
        root.addView(label("TECHWADH / STUDIO",13f,0xff65e8d4.toInt()))
        root.addView(label("Recursive Squares",27f))
        root.addView(label("GEOMETRY LAB  /  01",12f,muted))
        state=label("1 tile  •  Level 0",17f); root.addView(state)
        gpu=label("Initializing GPU…",11f,muted).apply { maxLines=3 }
        val am=getSystemService(ActivityManager::class.java)
        if(am.deviceConfigurationInfo.reqGlEsVersion >= 0x30000) {
            val view=GLSurfaceView(this)
            val engine=SquaresRenderer { frame, info ->
                runOnUiThread {
                    if (!isDestroyed) {
                        state.text=java.text.NumberFormat.getIntegerInstance().format(frame.count)+" tiles  •  Level "+frame.depth
                        gpu.text=info
                    }
                }
            }
            renderer=engine; surface=view
            view.setEGLContextClientVersion(3); view.setEGLConfigChooser(8,8,8,8,0,0)
            view.setPreserveEGLContextOnPause(false); view.setRenderer(engine)
            root.addView(view,LinearLayout.LayoutParams(-1,0,1f).apply { topMargin=dp(8); bottomMargin=dp(8) })
        } else {
            root.addView(label("OpenGL ES 3.0 is not reported on this device. Diagnostics remain available.",16f),LinearLayout.LayoutParams(-1,0,1f))
            gpu.text="GPU preview unavailable"
        }
        root.addView(gpu)
        fun send(action:(SquaresRenderer)->Unit) { val e=renderer ?: return; surface?.queueEvent { action(e) } }
        val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER }
        fun button(title:String, click:()->Unit):Button=Button(this).apply {
            text=title; isAllCaps=false; setOnClickListener { click() }
            row.addView(this,LinearLayout.LayoutParams(0,dp(48),1f))
        }
        playButton=button("Pause") { playing=!playing; playButton.text=if(playing)"Pause" else "Play"; send { it.setPlaying(playing) } }
        button("Restart") { send { it.reset() } }
        button("Palette") { send { it.nextPalette() } }
        root.addView(row)
        val depthLabel=label("Max level: 4  •  6,561 tiles",14f,muted)
        root.addView(depthLabel)
        root.addView(SeekBar(this).apply {
            max=4; progress=4; contentDescription="Maximum subdivision level"
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s:SeekBar?,p:Int,fromUser:Boolean) {
                    if(fromUser) {
                        val n=com.techwadh.engine.RecursiveSquares.side(p)
                        depthLabel.text="Max level: "+p+"  •  "+java.text.NumberFormat.getIntegerInstance().format(n*n)+" tiles"
                        playing=false; playButton.text="Play"; send { it.setDepth(p) }
                    }
                }
                override fun onStartTrackingTouch(s:SeekBar?)=Unit
                override fun onStopTrackingTouch(s:SeekBar?)=Unit
            })
        })
        val speedLabel=label("Speed: 1.0×",14f,muted); root.addView(speedLabel)
        root.addView(SeekBar(this).apply {
            max=7; progress=3; contentDescription="Animation speed"
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s:SeekBar?,p:Int,fromUser:Boolean) {
                    if(fromUser) { val speed=(p+1)*0.25; speedLabel.text="Speed: "+speed+"×"; send { it.setSpeed(speed) } }
                }
                override fun onStartTrackingTouch(s:SeekBar?)=Unit
                override fun onStopTrackingTouch(s:SeekBar?)=Unit
            })
        })
        root.addView(Button(this).apply {
            text="Device diagnostics"; isAllCaps=false
            setOnClickListener { startActivity(Intent(this@MainActivity,DiagnosticsActivity::class.java)) }
        },LinearLayout.LayoutParams(-1,dp(48)))
        if(surface==null) { for(i in 0 until row.childCount) row.getChildAt(i).isEnabled=false }
    }
    override fun onStart() { super.onStart(); surface?.onResume(); val e=renderer; if(e!=null)surface?.queueEvent { e.resumeClock() } }
    override fun onStop() { surface?.onPause(); super.onStop() }
}
