package com.lucien.keyboard

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.HapticFeedbackConstants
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
        val transparency = Prefs.get(this, "opacity", 80).coerceIn(20, 95)
        val widthPercent = Prefs.get(this, "width", 100).coerceIn(60, 100)
        val heightPercent = Prefs.get(this, "height", 100).coerceIn(85, 120)
        val mode = Prefs.mode(this)
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        // Compact, wider-looking keys: 42dp baseline instead of the previous 46dp
        // and remove the old oversized height scaling.
        val rowHeight = dp((42 * heightPercent / 100f).toInt().coerceIn(38, 50))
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
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(7), dp(5), dp(7))
            background = glassBackground(transparency)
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
                    background = keyBackground()
                    elevation = dp(1).toFloat()
                    isClickable = true
                    if (label == "⌫") {
                        setOnTouchListener { view, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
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
                            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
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

    // A light, translucent glass surface. Actual live wallpaper blur is controlled
    // by Android/OEM window rendering and is not available to every IME window.
    private fun glassBackground(transparency: Int) = GradientDrawable().apply {
        val alpha = ((100 - transparency) * 2.0f + 35).toInt().coerceIn(45, 95)
        setColor(Color.argb(alpha, 238, 243, 252))
        cornerRadius = 24 * resources.displayMetrics.density
        setStroke(
            (1 * resources.displayMetrics.density).toInt().coerceAtLeast(1),
            Color.argb(145, 255, 255, 255)
        )
    }

    private fun keyBackground() = GradientDrawable().apply {
        setColor(Color.argb(178, 250, 252, 255))
        cornerRadius = 11 * resources.displayMetrics.density
        setStroke(
            (1 * resources.displayMetrics.density).toInt().coerceAtLeast(1),
            Color.argb(115, 255, 255, 255)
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
