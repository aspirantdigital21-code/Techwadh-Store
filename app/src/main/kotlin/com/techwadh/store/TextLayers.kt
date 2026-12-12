package com.techwadh.store

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Per-scene Unicode text layers, stored as normalized positions within preview. */
class TextLayers(private val context:Context,private val preview:FrameLayout,private val prefs:SharedPreferences,private val haptic:(View)->Unit) {
    data class Layer(val id:String,val text:String,val color:Int=Color.WHITE,val size:Float=22f,val x:Float=0.5f,val y:Float=0.12f)
    private var scene=""
    private val layers=mutableListOf<Layer>()
    private val views=linkedMapOf<String,TextView>()
    var selectedId:String?=null
        private set
    val selected:Layer? get()=layers.find{it.id==selectedId}
    val all:List<Layer> get()=layers.toList()
    val capacity=12
    init{preview.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->views.values.forEach{v->v.post{place(v)}}}}
    fun load(id:String){
        scene=id;views.values.forEach{preview.removeView(it)};views.clear();layers.clear();selectedId=null
        val raw=prefs.getString("layers-v1-"+id,null)
        if(raw!=null)runCatching{
            val a=JSONArray(raw);for(i in 0 until minOf(a.length(),capacity)){
                val j=a.getJSONObject(i);layers.add(Layer(j.getString("id"),j.getString("text").take(240),j.optInt("color",Color.WHITE),j.optDouble("size",22.0).toFloat().coerceIn(12f,48f),j.optDouble("x",0.5).toFloat().coerceIn(0f,1f),j.optDouble("y",0.12).toFloat().coerceIn(0f,1f)))
            }
        }else{
            val legacy=prefs.getString("overlay-"+id,"").orEmpty()
            if(legacy.isNotBlank())layers.add(Layer(UUID.randomUUID().toString(),legacy,prefs.getInt("overlay-color",Color.WHITE),prefs.getFloat("overlay-size",22f),prefs.getFloat("overlay-x-"+id,0.5f),prefs.getFloat("overlay-y-"+id,0.12f)))
        }
        selectedId=layers.firstOrNull()?.id;layers.forEach{attach(it)};save()
    }
    fun select(id:String){if(layers.any{it.id==id}){selectedId=id}}
    fun add(text:String):Boolean{
        if(layers.size>=capacity||text.isBlank())return false
        val l=Layer(UUID.randomUUID().toString(),text.take(240),y=(0.12f+layers.size*0.07f).coerceAtMost(0.9f))
        layers.add(l);selectedId=l.id;attach(l);save();return true
    }
    fun update(text:String?=null,color:Int?=null,size:Float?=null){
        val l=selected?:return
        if(text!=null&&text.isBlank()){remove();return}
        val n=l.copy(text=text?.take(240)?:l.text,color=color?:l.color,size=size?.coerceIn(12f,48f)?:l.size)
        replace(n);views[n.id]?.let{v->v.text=n.text;v.setTextColor(n.color);v.textSize=n.size;v.post{place(v)}};save()
    }
    fun remove(){val l=selected?:return;views.remove(l.id)?.let{preview.removeView(it)};layers.removeAll{it.id==l.id};selectedId=layers.lastOrNull()?.id;save()}
    private fun replace(l:Layer){val i=layers.indexOfFirst{it.id==l.id};if(i>=0)layers[i]=l}
    private fun place(v:TextView){val l=layers.find{it.id==v.tag}?:return;v.x=l.x*(preview.width-v.width).coerceAtLeast(0);v.y=l.y*(preview.height-v.height).coerceAtLeast(0)}
    private fun attach(l:Layer){
        val v=TextView(context).apply{
            tag=l.id;text=l.text;textSize=l.size;setTextColor(l.color);gravity=Gravity.CENTER
            setTypeface(typeface,Typeface.BOLD);setShadowLayer(3f,1f,2f,Color.BLACK)
            maxWidth=(context.resources.displayMetrics.widthPixels*0.88f).toInt();setPadding(6,4,6,4);isClickable=true
        }
        views[l.id]=v;preview.addView(v,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.LEFT))
        v.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->place(v)}
        var dx=0f;var dy=0f;var ox=0f;var oy=0f
        v.setOnTouchListener{view,e->
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{select(l.id);dx=e.rawX;dy=e.rawY;ox=view.x;oy=view.y;haptic(view);true}
                MotionEvent.ACTION_MOVE->{view.x=(ox+e.rawX-dx).coerceIn(0f,(preview.width-view.width).coerceAtLeast(0).toFloat());view.y=(oy+e.rawY-dy).coerceIn(0f,(preview.height-view.height).coerceAtLeast(0).toFloat());true}
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{val current=layers.find{it.id==l.id};if(current!=null){replace(current.copy(x=view.x/(preview.width-view.width).coerceAtLeast(1),y=view.y/(preview.height-view.height).coerceAtLeast(1)));save()};view.performClick();true}
                else->true
            }
        }
    }
    private fun save(){val a=JSONArray();layers.forEach{l->a.put(JSONObject().put("id",l.id).put("text",l.text).put("color",l.color).put("size",l.size.toDouble()).put("x",l.x.toDouble()).put("y",l.y.toDouble()))};prefs.edit().putString("layers-v1-"+scene,a.toString()).apply()}
}
