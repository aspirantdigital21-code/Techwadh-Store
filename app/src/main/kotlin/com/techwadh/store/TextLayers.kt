package com.techwadh.store

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.FrameLayout
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.hypot

/** A single full-preview canvas: no per-TextView translation, clipping or relayout races. */
class TextLayers(private val context:Context,private val preview:FrameLayout,private val prefs:SharedPreferences,private val haptic:(View)->Unit) {
    data class Layer(val id:String,val text:String,val color:Int=Color.WHITE,val size:Float=22f,val x:Float=0.5f,val y:Float=0.12f)
    data class ExportLayers(val items:List<OverlayComposition.Item>,val pixelsPerSpAt720:Float)
    private var scene="";private var clean=false;private var counter=""
    private val layers=mutableListOf<Layer>()
    private var measured=emptyList<OverlayComposition.Measured>()
    private var dirty=true
    var selectedId:String?=null
        private set
    val selected:Layer? get()=layers.find{it.id==selectedId}
    val all:List<Layer> get()=layers.toList()
    val capacity=12
    private fun live(id:String)=id.startsWith("live-")
    private fun title()=when(scene){"recursive-squares"->"Recursive Squares";"cube-continuum"->"Cube Continuum";"helix-railway"->"Helix Railway";"marble-fountain"->"Marble Fountain";"fractal-studio"->"Infinite Fractal Studio";"stack-smash"->"Stack Smash";"domino-cascade"->"Infinite Domino Cascade";"chromatic-compression"->"Chromatic Compression";"scale-odyssey"->"Scale Odyssey";"terra-roll"->"TerraRoll";"slice-forge"->"SliceForge Infinity";else->"Multiplication Reactor"}
    private fun display(l:Layer)=when(l.id){"live-title"->title();"live-counter"->counter.ifBlank{when(scene){"recursive-squares"->"1 tile";"cube-continuum"->"0 rolls · 0 fits";"helix-railway"->"24 wagons · 0.0 km/h · 0 turns";"terra-roll"->"Score 0 · Auto";"slice-forge"->"0 cuts · Auto";"stack-smash","domino-cascade","chromatic-compression","scale-odyssey","fractal-studio","marble-fountain"->"Ready";else->"6 particles"}};else->l.text}
    private fun liveEnabled(id:String)=prefs.getBoolean("visible-"+scene+"-"+id,true)
    private fun visible(l:Layer)=!live(l.id)||(clean&&liveEnabled(l.id))
    private fun item(l:Layer)=OverlayComposition.Item(l.id,display(l),l.color,l.size,l.x,l.y)
    private val density=context.resources.displayMetrics.density
    private val scaled=context.resources.displayMetrics.scaledDensity
    private val canvasView=object:View(context){
        override fun onDraw(canvas:Canvas){super.onDraw(canvas);measureAll();measured.forEach{OverlayComposition.draw(canvas,it)}}
        override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){super.onSizeChanged(w,h,oldw,oldh);dirty=true}
        override fun performClick():Boolean{super.performClick();return true}
        override fun onTouchEvent(event:MotionEvent)=touch(event)
    }
    init{preview.addView(canvasView,FrameLayout.LayoutParams(-1,-1))}
    private fun refresh(){dirty=true;canvasView.invalidate();if(scene.isNotEmpty())LiveCapture.setLayers(scene,exportSnapshot(context.resources.displayMetrics.widthPixels).let{it.copy(items=it.items.map{l->if(l.id=="live-counter")l.copy(text="Live count")else l})})}
    private fun measureAll(){
        if(!dirty||canvasView.width<=0||canvasView.height<=0)return
        measured=layers.filter(::visible).map{OverlayComposition.measure(item(it),canvasView.width,canvasView.height,scaled)}
        dirty=false
    }
    private fun candidates(x:Float,y:Float):List<OverlayComposition.Measured>{
        measureAll()
        return measured.asReversed().filter{val b=RectF(it.bounds);b.inset(-12*density,-12*density);b.contains(x,y)}
    }
    fun hitTest(rawX:Float,rawY:Float):Boolean{
        val xy=IntArray(2);canvasView.getLocationOnScreen(xy)
        return candidates(rawX-xy[0],rawY-xy[1]).isNotEmpty()
    }
    fun setClean(value:Boolean){clean=value;refresh()}
    fun toggleLive(id:String){if(live(id)){prefs.edit().putBoolean("visible-"+scene+"-"+id,!liveEnabled(id)).apply();refresh()}}
    fun setCounter(value:String){if(counter!=value){counter=value;refresh()}}
    fun exportSnapshot(fullWidth:Int):ExportLayers=ExportLayers(layers.filter{!live(it.id)||liveEnabled(it.id)}.map(::item),scaled*720f/fullWidth.coerceAtLeast(1))
    fun load(id:String){
        scene=id;counter="";layers.clear();selectedId=null
        val raw=prefs.getString("layers-v1-"+id,null)
        if(raw!=null)runCatching{
            val a=JSONArray(raw);for(i in 0 until minOf(a.length(),capacity+2)){
                val j=a.getJSONObject(i);val key=j.getString("id")
                if(layers.none{it.id==key})layers.add(Layer(key,j.getString("text").take(240),j.optInt("color",Color.WHITE),j.optDouble("size",22.0).toFloat().coerceIn(12f,72f),j.optDouble("x",0.5).toFloat().coerceIn(0f,1f),j.optDouble("y",0.12).toFloat().coerceIn(0f,1f)))
            }
        }else{
            val legacy=prefs.getString("overlay-"+id,"").orEmpty()
            if(legacy.isNotBlank())layers.add(Layer(UUID.randomUUID().toString(),legacy,prefs.getInt("overlay-color",Color.WHITE),prefs.getFloat("overlay-size",22f).coerceIn(12f,72f),prefs.getFloat("overlay-x-"+id,0.5f),prefs.getFloat("overlay-y-"+id,0.12f)))
        }
        if(layers.none{it.id=="live-title"})layers.add(Layer("live-title",title(),size=20f,y=0.045f))
        if(layers.none{it.id=="live-counter"})layers.add(Layer("live-counter","Live count",size=18f,y=0.11f))
        selectedId=layers.firstOrNull{!live(it.id)}?.id?:layers.firstOrNull()?.id;refresh();save()
    }
    fun select(id:String){if(layers.any{it.id==id})selectedId=id}
    fun add(text:String):Boolean{
        val n=layers.count{!live(it.id)};if(n>=capacity||text.isBlank())return false
        val l=Layer(UUID.randomUUID().toString(),text.take(240),y=(0.20f+n*0.07f).coerceAtMost(0.9f))
        layers.add(l);selectedId=l.id;refresh();save();return true
    }
    fun update(text:String?=null,color:Int?=null,size:Float?=null){
        val l=selected?:return
        if(text!=null&&!live(l.id)&&text.isBlank()){remove();return}
        replace(l.copy(text=if(live(l.id))l.text else text?.take(240)?:l.text,color=color?:l.color,size=size?.coerceIn(12f,72f)?:l.size));refresh();save()
    }
    fun remove(){val l=selected?:return;if(live(l.id)){toggleLive(l.id);return};layers.removeAll{it.id==l.id};selectedId=layers.lastOrNull()?.id;refresh();save()}
    private fun replace(l:Layer){val i=layers.indexOfFirst{it.id==l.id};if(i>=0)layers[i]=l}
    private var active:String?=null;private var downX=0f;private var downY=0f;private var offsetX=0f;private var offsetY=0f
    private var moved=false;private var multi=false
    private val detector=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
        override fun onScale(d:ScaleGestureDetector):Boolean{
            val cur=layers.find{it.id==active}?:return false
            replace(cur.copy(size=(cur.size*d.scaleFactor).coerceIn(12f,72f)));refresh();return true
        }
    }).apply{isQuickScaleEnabled=false}
    private fun touch(e:MotionEvent):Boolean{
        if(e.actionMasked==MotionEvent.ACTION_DOWN){
            val hits=candidates(e.x,e.y)
            if(hits.isEmpty())return false
            // Prefer selected layer when overlapping; a stationary tap cycles overlap choices.
            val m=hits.find{it.item.id==selectedId}?:hits.first()
            active=m.item.id;select(m.item.id);downX=e.x;downY=e.y
            offsetX=e.x-m.bounds.left;offsetY=e.y-m.bounds.top;moved=false;multi=false;haptic(canvasView)
        }
        if(active==null)return false
        detector.onTouchEvent(e)
        when(e.actionMasked){
            MotionEvent.ACTION_POINTER_DOWN->multi=true
            MotionEvent.ACTION_MOVE->{
                if(!multi&&!detector.isInProgress){
                    if(hypot(e.x-downX,e.y-downY)>5*density)moved=true
                    if(moved){
                        measureAll();val m=measured.find{it.item.id==active};val l=layers.find{it.id==active}
                        if(m!=null&&l!=null){
                            val rx=(canvasView.width-m.bounds.width()).coerceAtLeast(0f);val ry=(canvasView.height-m.bounds.height()).coerceAtLeast(0f)
                            val x=if(rx>0)(e.x-offsetX).coerceIn(0f,rx)/rx else 0f
                            val y=if(ry>0)(e.y-offsetY).coerceIn(0f,ry)/ry else 0f
                            replace(l.copy(x=x,y=y));refresh()
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{
                if(!moved&&!multi&&e.actionMasked==MotionEvent.ACTION_UP){
                    val hits=candidates(e.x,e.y)
                    if(hits.size>1){val i=hits.indexOfFirst{it.item.id==active};select(hits[(i+1).coerceAtLeast(0)%hits.size].item.id);haptic(canvasView)}
                    canvasView.performClick()
                }
                active=null;save();refresh()
            }
        }
        return true
    }
    private fun save(){val a=JSONArray();layers.forEach{l->a.put(JSONObject().put("id",l.id).put("text",l.text).put("color",l.color).put("size",l.size.toDouble()).put("x",l.x.toDouble()).put("y",l.y.toDouble()))};prefs.edit().putString("layers-v1-"+scene,a.toString()).apply()}
}
