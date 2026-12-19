package com.lucien.keyboard
import android.content.Context
object Prefs {
 private const val FILE="keyboard_settings"
 fun get(c:Context,k:String,d:Int)=c.getSharedPreferences(FILE,0).getInt(k,d)
 fun set(c:Context,k:String,v:Int){c.getSharedPreferences(FILE,0).edit().putInt(k,v).apply()}
 fun mode(c:Context)=c.getSharedPreferences(FILE,0).getString("mode","full")?:"full"
 fun setMode(c:Context,v:String){c.getSharedPreferences(FILE,0).edit().putString("mode",v).apply()}
}