package com.techwadh.store

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Per-scene text layers including non-destructive dynamic title and count. */
class TextLayers(private val context:Context,private val preview:FrameLayout,private val prefs:SharedPreferences,private val haptic:(View)->Unit) {
    data class Layer(val id:String,val text:String,val color:Int=Color.WHITE,val size:Float=22f,val x:Float=0.5f,val y:Float=0.12f)
    private var scene=""
    private var clean=false
    private var counter=""
    private val layers=mutableListOf<Layer>()
    private val views=linkedMapOf<String,TextView>()
    var selectedId:String?=null
        private set
    val selected:Layer? get()=layers.find{it.id==selectedId}
    val all:List<Layer> get()=layers.toList()
    val capacity=12
    private fun live(id:String)=id.startsWith("live-")
    private fun dp(n:Int)=(n*context.resources.displayMetrics.density+0.5f).toInt()
    private fun title()=if(scene=="recursive-squares")"Recursive Squares" else "Multiplication Reactor"
    private fun display(l:Layer)=when(l.id){"live-title"->title();"live-counter"->counter.ifBlank{if(scene=="recursive-squares")"1 tile" else "6 particles"};else->l.text}
    private fun visible(id:String)=!live(id)||(clean&&prefs.getBoolean("visible-"+scene+"-"+id,true))
    init{preview.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->views.values.forEach{v->v.post{fit(v);place(v)}}}}
    fun hitTest(rawX:Float,rawY:Float):Boolean {
        val rect=android.graphics.Rect()
        return views.values.any{v->v.isShown&&v.getGlobalVisibleRect(rect)&&rect.contains(rawX.toInt(),rawY.toInt())}
    }
    fun setClean(value:Boolean){clean=value;views.forEach{(id,v)->v.visibility=if(visible(id))View.VISIBLE else View.GONE}}
    fun toggleLive(id:String){if(!live(id))return;prefs.edit().putBoolean("visible-"+scene+"-"+id,!prefs.getBoolean("visible-"+scene+"-"+id,true)).apply();setClean(clean)}
    fun setCounter(value:String){counter=value;views["live-counter"]?.let{if(it.text.toString()!=value)it.text=value}}
    fun load(id:String){
        scene=id;counter="";views.values.forEach{preview.removeView(it)};views.clear();layers.clear();selectedId=null
        val raw=prefs.getString("layers-v1-"+id,null)
        if(raw!=null)runCatching{
            val a=JSONArray(raw);for(i in 0 until minOf(a.length(),capacity+2)){
                val j=a.getJSONObject(i);val key=j.getString("id")
                if(layers.none{it.id==key})layers.add(Layer(key,j.getString("text").take(240),j.optInt("color",Color.WHITE),j.optDouble("size",22.0).toFloat().coerceIn(12f,72f),j.optDouble("x",0.5).toFloat().coerceIn(0f,1f),j.optDouble("y",0.12).toFloat().coerceIn(0f,1f)))
            }
        }else{
            val legacy=prefs.getString("overlay-"+id,"").orEmpty()
            if(legacy.isNotBlank())layers.add(Layer(UUID.randomUUID().toString(),legacy,prefs.getInt("overlay-color",Color.WHITE),prefs.getFloat("overlay-size",22f),prefs.getFloat("overlay-x-"+id,0.5f),prefs.getFloat("overlay-y-"+id,0.12f)))
        }
        if(layers.none{it.id=="live-title"})layers.add(Layer("live-title",title(),size=20f,y=0.045f))
        if(layers.none{it.id=="live-counter"})layers.add(Layer("live-counter","Live count",size=18f,y=0.11f))
        selectedId=layers.firstOrNull{!live(it.id)}?.id?:layers.firstOrNull()?.id
        layers.forEach{attach(it)};save()
    }
    fun select(id:String){if(layers.any{it.id==id})selectedId=id}
    fun add(text:String):Boolean{
        val n=layers.count{!live(it.id)}
        if(n>=capacity||text.isBlank())return false
        val l=Layer(UUID.randomUUID().toString(),text.take(240),y=(0.20f+n*0.07f).coerceAtMost(0.9f))
        layers.add(l);selectedId=l.id;attach(l);save();return true
    }
    fun update(text:String?=null,color:Int?=null,size:Float?=null){
        val l=selected?:return
        if(text!=null&&!live(l.id)&&text.isBlank()){remove();return}
        val n=l.copy(text=if(live(l.id))l.text else text?.take(240)?:l.text,color=color?:l.color,size=size?.coerceIn(12f,72f)?:l.size)
        replace(n);views[n.id]?.let{v->v.text=display(n);v.setTextColor(n.color);v.textSize=n.size;v.post{fit(v);place(v)}};save()
    }
    fun remove(){val l=selected?:return;if(live(l.id)){toggleLive(l.id);return};views.remove(l.id)?.let{preview.removeView(it)};layers.removeAll{it.id==l.id};selectedId=layers.lastOrNull()?.id;save()}
    private fun replace(l:Layer){val i=layers.indexOfFirst{it.id==l.id};if(i>=0)layers[i]=l}
    private fun fit(v:TextView){
        val w=(preview.width-dp(16)).coerceAtLeast(dp(32))
        if(v.maxWidth!=w)v.maxWidth=w
    }
    private fun roomX(v:View)=(preview.width-v.width).coerceAtLeast(0)
    private fun roomY(v:View)=(preview.height-v.height).coerceAtLeast(0)
    private fun place(v:TextView){val l=layers.find{it.id==v.tag}?:return;v.x=l.x.coerceIn(0f,1f)*roomX(v);v.y=l.y.coerceIn(0f,1f)*roomY(v)}
    private fun attach(l:Layer){
        val v=TextView(context).apply{
            tag=l.id;text=display(l);textSize=l.size;setTextColor(l.color);gravity=Gravity.CENTER
            setTypeface(typeface,Typeface.BOLD);setShadowLayer(dp(3).toFloat(),1f,2f,Color.BLACK)
            includeFontPadding=true;if(Build.VERSION.SDK_INT>=28)isFallbackLineSpacing=true
            setLineSpacing(dp(4).toFloat(),1.15f)
            // Keep extra vertical room for color emoji glyphs and shadows.
            setPadding(dp(8),dp(10),dp(8),dp(12));minHeight=dp(48);isClickable=true
            maxWidth=(context.resources.displayMetrics.widthPixels*0.9f).toInt()
            visibility=if(visible(l.id))View.VISIBLE else View.GONE
        }
        views[l.id]=v;preview.addView(v,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.LEFT))
        v.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->place(v)}
        var dx=0f;var dy=0f;var ox=0f;var oy=0f;var multi=false
        val detector=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
            override fun onScale(d:ScaleGestureDetector):Boolean{
                val cur=layers.find{it.id==l.id}?:return false
                val n=cur.copy(size=(cur.size*d.scaleFactor).coerceIn(12f,72f))
                replace(n);v.textSize=n.size;return true
            }
        }).apply{isQuickScaleEnabled=false}
        v.setOnTouchListener{view,e->
            detector.onTouchEvent(e)
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{select(l.id);multi=false;dx=e.rawX;dy=e.rawY;ox=view.x;oy=view.y;haptic(view);true}
                MotionEvent.ACTION_POINTER_DOWN->{multi=true;true}
                MotionEvent.ACTION_MOVE->{if(!multi&&!detector.isInProgress){view.x=(ox+e.rawX-dx).coerceIn(0f,roomX(view).toFloat());view.y=(oy+e.rawY-dy).coerceIn(0f,roomY(view).toFloat())};true}
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{
                    val current=layers.find{it.id==l.id}
                    if(current!=null){if(!multi)replace(current.copy(x=(view.x/roomX(view).coerceAtLeast(1)).coerceIn(0f,1f),y=(view.y/roomY(view).coerceAtLeast(1)).coerceIn(0f,1f)));save()}
                    if(!multi)view.performClick();true
                }
                else->true
            }
        }
    }
    private fun save(){val a=JSONArray();layers.forEach{l->a.put(JSONObject().put("id",l.id).put("text",l.text).put("color",l.color).put("size",l.size.toDouble()).put("x",l.x.toDouble()).put("y",l.y.toDouble()))};prefs.edit().putString("layers-v1-"+scene,a.toString()).apply()}
}
