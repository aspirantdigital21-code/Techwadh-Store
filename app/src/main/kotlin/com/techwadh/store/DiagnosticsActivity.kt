package com.techwadh.store

import android.app.Activity
import android.app.ActivityManager
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import android.media.MediaCodecList
import android.os.PowerManager
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.techwadh.engine.FixedStepClock

/** Diagnostic shell only; not the studio UI. No storage/network permissions. */
class DiagnosticsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.rgb(13, 19, 32))
        }
        fun add(value: String, size: Float, color: Int = Color.WHITE) {
            body.addView(TextView(this).apply {
                text = value; textSize = size; setTextColor(color); setPadding(0, 8, 0, 8)
            })
        }
        val scroll = ScrollView(this).apply { addView(body); setBackgroundColor(Color.rgb(13,19,32)) }
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        setContentView(scroll)
        add("TECHWADH / STUDIO", 26f)
        add("Device diagnostics · codec declarations and runtime probe", 15f, 0xff80cbc4.toInt())
        val am = getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val clock = FixedStepClock()
        add("Device: ${Build.MANUFACTURER} ${Build.MODEL}\nSDK: ${Build.VERSION.SDK_INT}\nABI: ${Build.SUPPORTED_ABIS.joinToString()}\nRAM: ${memory.totalMem / 1048576} MiB\nDeclared GLES: ${am.deviceConfigurationInfo.glEsVersion}\nSimulation target: ${clock.hz} Hz", 16f)
        if (Build.VERSION.SDK_INT >= 29) {
            add("Thermal status: ${getSystemService(PowerManager::class.java).currentThermalStatus}", 16f)
        }
        val output = TextView(this).apply { text = "Querying codec declarations…"; textSize = 15f; setTextColor(Color.WHITE) }
        val probeResult=TextView(this).apply { text="Encoder runtime test not run"; textSize=15f; setTextColor(Color.WHITE) }
        val profiles=listOf(Triple(480,854,30),Triple(720,1280,30),Triple(720,1280,60),Triple(720,1600,30),Triple(1080,1920,30),Triple(1080,1920,60),Triple(1920,1080,30),Triple(1440,2560,30),Triple(2160,3840,30))
        val res=android.widget.Spinner(this).apply{adapter=android.widget.ArrayAdapter(this@DiagnosticsActivity,android.R.layout.simple_spinner_dropdown_item,profiles.map{(w,h,f)->"$w × $h @ $f FPS"});setSelection(1)}
        val codec=android.widget.Spinner(this).apply{adapter=android.widget.ArrayAdapter(this@DiagnosticsActivity,android.R.layout.simple_spinner_dropdown_item,listOf("AVC / H.264","HEVC / H.265"))}
        body.addView(res);body.addView(codec)
        val probe=android.widget.Button(this).apply {
            text="Run selected resolution test"
            setOnClickListener {
                val (w,h,f)=profiles[res.selectedItemPosition];val mime=if(codec.selectedItemPosition==0)"video/avc" else "video/hevc"
                isEnabled=false;res.isEnabled=false;codec.isEnabled=false;probeResult.text="Testing $w × $h @ $f · $mime …"
                Thread {
                    val result=runCatching { EncoderProbe.run(cacheDir,w,h,f,mime) }.getOrElse { "FAIL · $w × $h @ $f · $mime: "+it.javaClass.simpleName+" — "+it.message }
                    runOnUiThread { if(!isDestroyed){probeResult.text=result;isEnabled=true;res.isEnabled=true;codec.isEnabled=true} }
                }.start()
            }
        }
        body.addView(probe);body.addView(probeResult)
        body.addView(output)
        Thread {
            val report = runCatching {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { it.isEncoder }.flatMap { info ->
                    info.supportedTypes.filter { it.equals("video/avc", true) || it.equals("video/hevc", true) }.mapNotNull { type ->
                        runCatching {
                            val caps = info.getCapabilitiesForType(type).videoCapabilities
                            "${info.name} / $type\n720x1280@30: ${caps.areSizeAndRateSupported(720,1280,30.0)}\n1080x1920@30: ${caps.areSizeAndRateSupported(1080,1920,30.0)}\n1080x1920@60: ${caps.areSizeAndRateSupported(1080,1920,60.0)}\n1920x1080@30: ${caps.areSizeAndRateSupported(1920,1080,30.0)}"
                        }.getOrNull()
                    }
                }.joinToString("\n\n").ifBlank { "No AVC/HEVC encoder reported" }
            }.getOrElse { "Codec query failed: ${it.javaClass.simpleName}" }
            runOnUiThread { if (!isFinishing && !isDestroyed) output.text = "Advertised encoder capabilities (not encoding tests)\n\n$report" }
        }.start()
    }
}
