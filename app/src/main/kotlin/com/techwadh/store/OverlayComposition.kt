package com.techwadh.store

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.os.Build
import kotlin.math.ceil

/** Same glyph measurement, normalized placement and painting for screen and exported frames. */
object OverlayComposition {
    data class Item(val id:String,val text:String,val color:Int,val size:Float,val x:Float,val y:Float)
    data class Measured(val item:Item,val layout:StaticLayout,val bounds:RectF,val padding:Float)
    fun measure(item:Item,w:Int,h:Int,pixelsPerSp:Float):Measured{
        val pad=(pixelsPerSp*7f).coerceAtLeast(2f)
        val available=(w-pad*2).toInt().coerceAtLeast(1)
        var size=(item.size*pixelsPerSp).coerceAtLeast(1f)
        lateinit var layout:StaticLayout
        for(attempt in 0..8){
            val p=TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{textSize=size;color=item.color;typeface=Typeface.DEFAULT_BOLD;setShadowLayer(pixelsPerSp*1.6f,pixelsPerSp*0.6f,pixelsPerSp,Color.BLACK)}
            val maxWidth=ceil(Layout.getDesiredWidth(item.text,p).toDouble()).toInt().coerceIn(1,available)
            val builder=StaticLayout.Builder.obtain(item.text,0,item.text.length,p,maxWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(true).setLineSpacing(pixelsPerSp*2f,1.12f)
            if(Build.VERSION.SDK_INT>=28)builder.setUseLineSpacingFromFallbacks(true)
            layout=builder.build()
            if(layout.height+pad*2<=h||size<=2f)break
            size*=0.78f
        }
        val bw=(layout.width+pad*2).coerceAtMost(w.toFloat());val bh=(layout.height+pad*2).coerceAtMost(h.toFloat())
        val x=item.x.coerceIn(0f,1f)*(w-bw).coerceAtLeast(0f);val y=item.y.coerceIn(0f,1f)*(h-bh).coerceAtLeast(0f)
        return Measured(item,layout,RectF(x,y,x+bw,y+bh),pad)
    }
    fun draw(canvas:Canvas,m:Measured){
        canvas.save();canvas.translate(m.bounds.left+m.padding,m.bounds.top+m.padding);m.layout.draw(canvas);canvas.restore()
    }
}
