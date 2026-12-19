package com.lucien.keyboard

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.os.Handler
import android.os.Looper

class LucienImeService : InputMethodService() {
    private val deleteHandler = Handler(Looper.getMainLooper())
    private var deleting = false

    private val repeatDelete = object : Runnable {
        override fun run() {
            if (!deleting) return
            deleteOnce()
            deleteHandler.postDelayed(this, 55L)
        }
    }

    override fun onCreateInputView(): View = buildKeyboard()

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        setInputView(buildKeyboard())
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        stopContinuousDelete()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        stopContinuousDelete()
        deleteHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildKeyboard(): View {
        val panelOpacity = Prefs.get(this, "panel_opacity", 95).coerceIn(85, 100)
        val keyOpacity = Prefs.get(this, "key_opacity", 92).coerceIn(80, 100)
        val keyRadius = Prefs.get(this, "key_radius", 15).coerceIn(10, 22)
        val widthPercent = Prefs.get(this, "width", 100).coerceIn(60, 100)
        val heightPercent = Prefs.get(this, "height", 100).coerceIn(85, 120)
        val mode = Prefs.mode(this)
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val rowHeight = dp((42 * heightPercent / 100f).toInt().coerceIn(38, 50))
        val panelWidth = (resources.displayMetrics.widthPixels * widthPercent / 100f).toInt()

        val frame = FrameLayout(this).apply {
            background = panelBackground(panelOpacity)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val panelGravity = when (mode) {
            "left" -> Gravity.BOTTOM or Gravity.START
            "right" -> Gravity.BOTTOM or Gravity.END
            else -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(7), dp(5), dp(7))
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = FrameLayout.LayoutParams(
                panelWidth,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                panelGravity
            )
        }

        val rows = listOf(
            listOf("q","w","e","r","t","y","u","i","o","p"),
            listOf("a","s","d","f","g","h","j","k","l"),
            listOf("⇧","z","x","c","v","b","n","m","⌫"),
            listOf("?123",",","☺","English",".","↵")
        )

        rows.forEach { row ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            row.forEach { label ->
                val special = label.length > 1 || label in listOf("⇧", "⌫", ",", "↵", ".")
                val key = TextView(this).apply {
                    text = label
                    textSize = when {
                        label == "English" -> 12f
                        special -> 13f
                        else -> 19f
                    }
                    setTextColor(Color.rgb(29, 34, 43))
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    background = keyBackground(keyOpacity, keyRadius)
                    elevation = dp(1).toFloat()
                    isClickable = true
                    if (label == "⌫") {
                        setOnTouchListener { view, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    Haptics.perform(this@LucienImeService)
                                    deleting = true
                                    deleteOnce()
                                    deleteHandler.postDelayed(repeatDelete, 380L)
                                    true
                                }
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL,
                                MotionEvent.ACTION_OUTSIDE -> {
                                    stopContinuousDelete()
                                    true
                                }
                                else -> true
                            }
                        }
                    } else {
                        setOnClickListener {
                            Haptics.perform(this@LucienImeService)
                            press(label)
                        }
                    }
                }
                val weight = when (label) {
                    "English" -> 3.8f
                    "?123", "↵", "⇧", "⌫" -> 1.35f
                    "☺" -> 1.15f
                    else -> 1f
                }
                val keyParams = LinearLayout.LayoutParams(0, rowHeight, weight)
                keyParams.setMargins(dp(2), dp(3), dp(2), dp(3))
                line.addView(key, keyParams)
            }
            panel.addView(line, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                rowHeight + dp(6)
            ))
        }
        frame.addView(panel)
        return frame
    }

    private fun panelBackground(opacity: Int) = GradientDrawable().apply {
        val alpha = (opacity * 255 / 100).coerceIn(217, 255)
        setColor(Color.argb(alpha, 235, 241, 250))
        cornerRadius = 27 * resources.displayMetrics.density
        setStroke(
            (1 * resources.displayMetrics.density).toInt().coerceAtLeast(1),
            Color.argb(210, 255, 255, 255)
        )
    }

    private fun keyBackground(opacity: Int, radius: Int) = GradientDrawable().apply {
        val alpha = (opacity * 255 / 100).coerceIn(204, 255)
        setColor(Color.argb(alpha, 252, 253, 255))
        cornerRadius = radius * resources.displayMetrics.density
        setStroke(
            (1 * resources.displayMetrics.density).toInt().coerceAtLeast(1),
            Color.argb(175, 255, 255, 255)
        )
    }

    private fun deleteOnce() {
        currentInputConnection?.deleteSurroundingText(1, 0)
    }

    private fun stopContinuousDelete() {
        deleting = false
        deleteHandler.removeCallbacks(repeatDelete)
    }

    private fun press(key: String) {
        val connection = currentInputConnection ?: return
        when (key) {
            "↵" -> connection.commitText("\n", 1)
            "English" -> connection.commitText(" ", 1)
            "⇧", "?123" -> { }
            "☺" -> connection.commitText("😊", 1)
            "." -> connection.commitText(".", 1)
            "," -> connection.commitText(",", 1)
            else -> connection.commitText(key, 1)
        }
    }
}
