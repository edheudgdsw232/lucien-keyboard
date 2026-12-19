package com.lucien.keyboard

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class LucienImeService : InputMethodService() {
    override fun onCreateInputView(): View = buildKeyboard()

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Re-read preferences whenever the keyboard is opened, so changes take effect
        // the next time the input view is shown.
        setInputView(buildKeyboard())
    }

    private fun buildKeyboard(): View {
        val opacity = Prefs.get(this, "opacity", 80).coerceIn(20, 100)
        val widthPercent = Prefs.get(this, "width", 100).coerceIn(60, 100)
        val heightPercent = Prefs.get(this, "height", 115).coerceIn(85, 155)
        val mode = Prefs.mode(this)
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val rowHeight = dp((46 * heightPercent / 100f).toInt().coerceIn(40, 72))
        val panelWidth = (resources.displayMetrics.widthPixels * widthPercent / 100f).toInt()

        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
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
            setGravity(Gravity.CENTER)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = glassBackground(opacity)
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

        rows.forEachIndexed { index, row ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setGravity(Gravity.CENTER)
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
                    setTextColor(Color.WHITE)
                    setGravity(Gravity.CENTER)
                    background = keyBackground(opacity)
                    elevation = dp(2).toFloat()
                    setOnClickListener { press(label) }
                }
                val weight = when (label) {
                    "English" -> 3.4f
                    "?123", "↵", "⇧", "⌫" -> 1.45f
                    "☺" -> 1.25f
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

    private fun glassBackground(opacity: Int) = GradientDrawable().apply {
        val a = (opacity * 2.15f).toInt().coerceIn(45, 220)
        setColor(Color.argb(a, 35, 48, 68))
        cornerRadius = 22 * resources.displayMetrics.density
        setStroke((1 * resources.displayMetrics.density).toInt().coerceAtLeast(1), Color.argb(105, 255, 255, 255))
    }

    private fun keyBackground(opacity: Int) = GradientDrawable().apply {
        val a = (opacity * 1.65f).toInt().coerceIn(55, 190)
        setColor(Color.argb(a, 205, 218, 238))
        cornerRadius = 10 * resources.displayMetrics.density
        setStroke((1 * resources.displayMetrics.density).toInt().coerceAtLeast(1), Color.argb(85, 255, 255, 255))
    }

    private fun press(key: String) {
        val connection = currentInputConnection ?: return
        when (key) {
            "⌫" -> connection.deleteSurroundingText(1, 0)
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
