package com.techwadh.store

import android.content.SharedPreferences
import com.techwadh.engine.GestureAction
import com.techwadh.engine.GesturePolicy
import com.techwadh.engine.GestureZone

class FullscreenGestureSettings(private val prefs:SharedPreferences){
    var enabled:Boolean
        get()=prefs.getBoolean("gesture-enabled",true)
        set(value){prefs.edit().putBoolean("gesture-enabled",value).apply()}
    var tapEnabled:Boolean
        get()=prefs.getBoolean("gesture-tap",true)
        set(value){prefs.edit().putBoolean("gesture-tap",value).apply()}
    fun action(zone:GestureZone):GestureAction {
        if(zone==GestureZone.BOTTOM)return GestureAction.OFF
        return runCatching{GestureAction.valueOf(prefs.getString("gesture-"+zone.name,GesturePolicy.default(zone).name)!!)}.getOrDefault(GesturePolicy.default(zone))
    }
    fun set(zone:GestureZone,action:GestureAction){
        require(zone!=GestureZone.BOTTOM)
        prefs.edit().putString("gesture-"+zone.name,action.name).apply()
    }
    fun reset(){
        val edit=prefs.edit().putBoolean("gesture-enabled",true).putBoolean("gesture-tap",true)
        GestureZone.entries.filter{it!=GestureZone.BOTTOM}.forEach{edit.remove("gesture-"+it.name)}
        edit.apply()
    }
}
