package com.lucien.keyboard
import android.app.Activity
import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.view.inputmethod.InputMethodManager
import android.widget.*

class SettingsActivity:Activity(){
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(28,30,28,24)}
  root.addView(TextView(this).apply{text="Lucien Keyboard";textSize=28f})
  root.addView(TextView(this).apply{text="Glass · OnePlus Ace 6T";textSize=14f})
  root.addView(Button(this).apply{text="启用输入法";setOnClickListener{startActivity(Intent("android.settings.INPUT_METHOD_SETTINGS"))}})
  root.addView(Button(this).apply{text="选择输入法";setOnClickListener{(getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()}})
  slider(root,"透明度","opacity",10,100,80)
  slider(root,"键盘宽度","width",60,100,100)
  slider(root,"键盘高度","height",70,150,100)
  root.addView(TextView(this).apply{text="布局模式";textSize=18f})
  val modes=RadioGroup(this).apply{orientation=RadioGroup.HORIZONTAL}
  listOf("full" to "完整","left" to "左手","right" to "右手").forEach{pair->
   val rb=RadioButton(this).apply{text=pair.second;isChecked=Prefs.mode(this@SettingsActivity)==pair.first}
   modes.addView(rb);rb.setOnClickListener{Prefs.setMode(this@SettingsActivity,pair.first)}
  }
  root.addView(modes)
  root.addView(TextView(this).apply{text="首版提供基础英文 QWERTY 输入。中文拼音、候选词、完整符号层和自由拖动将在后续版本加入。";textSize=13f})
  setContentView(ScrollView(this).apply{addView(root)})
 }
 private fun slider(root:LinearLayout,title:String,key:String,min:Int,max:Int,def:Int){
  root.addView(TextView(this).apply{text=title;textSize=17f})
  val seek=SeekBar(this).apply{this.max=max-min;progress=Prefs.get(this@SettingsActivity,key,def).coerceIn(min,max)-min}
  root.addView(seek)
  val value=TextView(this).apply{text=(seek.progress+min).toString()}
  root.addView(value)
  seek.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
   override fun onProgressChanged(s:SeekBar?,p:Int,user:Boolean){val v=p+min;value.text=v.toString();Prefs.set(this@SettingsActivity,key,v)}
   override fun onStartTrackingTouch(s:SeekBar?){}
   override fun onStopTrackingTouch(s:SeekBar?){}
  })
 }
}