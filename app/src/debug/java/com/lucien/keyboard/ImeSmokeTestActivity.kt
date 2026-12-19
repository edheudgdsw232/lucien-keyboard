package com.lucien.keyboard

import android.app.Activity
import android.os.Bundle
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Debug-only host screen used by the Android emulator smoke test. */
class ImeSmokeTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.setMode(this, "right")
        Prefs.setFloating(this, false)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(24, 32, 24, 12)
            setBackgroundColor(Color.WHITE)
        }
        root.addView(TextView(this).apply {
            text = "Lucien Keyboard emulator smoke test · Right mode"
            textSize = 18f
            setTextColor(Color.BLACK)
        })
        val floating = Button(this).apply {
            text = "Switch to floating mode"
            setOnClickListener {
                Prefs.setFloating(this@ImeSmokeTestActivity, true)
                edit.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
            }
        }
        root.addView(floating)
        edit = EditText(this).apply {
            hint = "Tap here and type"
            textSize = 18f
            setSingleLine(false)
            minLines = 2
        }
        root.addView(edit, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 180
        ))
        setContentView(root)
        edit.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        window.decorView.postDelayed({
            imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
        }, 700L)
        // After the first capture, switch modes and force the IME to rebuild itself.
        window.decorView.postDelayed({
            Prefs.setFloating(this, true)
            imm.hideSoftInputFromWindow(edit.windowToken, 0)
            window.decorView.postDelayed({
                imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
            }, 500L)
        }, 4500L)
    }

    private lateinit var edit: EditText
}
