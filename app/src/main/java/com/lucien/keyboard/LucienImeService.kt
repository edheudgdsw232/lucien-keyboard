package com.lucien.keyboard
import android.inputmethodservice.InputMethodService
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

class LucienImeService:InputMethodService(){
 override fun onCreateInputView():View=buildKeyboard()
 private fun buildKeyboard():View{
  val alpha=Prefs.get(this,"opacity",80).coerceIn(10,100)*255/100
  val width=Prefs.get(this,"width",100).coerceIn(60,100)
  val height=Prefs.get(this,"height",100).coerceIn(70,150)
  val mode=Prefs.mode(this)
  val root=LinearLayout(this).apply{
   orientation=LinearLayout.VERTICAL
   gravity=if(mode=="left") Gravity.START else if(mode=="right") Gravity.END else Gravity.CENTER
   setPadding(6,8,6,8); background=bg(Color.argb(alpha,25,31,43),22)
  }
  val rows=listOf(listOf("q","w","e","r","t","y","u","i","o","p"),listOf("a","s","d","f","g","h","j","k","l"),listOf("⇧","z","x","c","v","b","n","m","⌫"),listOf("?123",",","☺","English"," . ","↵"))
  rows.forEach{row->
   val line=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER}
   row.forEach{label->
    val special=label.length>1||label in listOf("⇧","⌫",",","↵")
    val key=TextView(this).apply{
     text=label;textSize=if(special)12f else 18f;setTextColor(Color.WHITE);gravity=Gravity.CENTER
     background=bg(Color.argb((alpha*0.72f).toInt(),235,240,250),12);elevation=2f
     setOnClickListener{press(label)}
    }
    val weight=when(label){"English"->3f;"?123","↵","⇧","⌫"->1.5f;"☺"->1.3f;else->1f}
    val lp=LinearLayout.LayoutParams(0,(44*height/100f).toInt().coerceAtLeast(34),weight);lp.setMargins(2,3,2,3);line.addView(key,lp)
   }
   root.addView(line,LinearLayout.LayoutParams((resources.displayMetrics.widthPixels*width/100f).toInt(),LinearLayout.LayoutParams.WRAP_CONTENT))
  }
  return root
 }
 private fun bg(color:Int,radius:Int)=GradientDrawable().apply{setColor(color);cornerRadius=radius*resources.displayMetrics.density}
 private fun press(k:String){
  val ic=currentInputConnection?:return
  when(k){"⌫"->ic.deleteSurroundingText(1,0);"↵"->ic.commitText("\n",1);"English"->ic.commitText(" ",1);"⇧","?123"->{};"☺"->ic.commitText("😊",1);" . "->ic.commitText(".",1);else->ic.commitText(if(k==",")"," else k,1)}
 }
}