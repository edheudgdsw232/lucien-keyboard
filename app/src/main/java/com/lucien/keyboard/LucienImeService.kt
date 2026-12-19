package com.lucien.keyboard

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class LucienImeService : InputMethodService() {
    private val deleteHandler = Handler(Looper.getMainLooper())
    private var deleting = false

    private val repeatDelete = object : Runnable {
        override fun run() {
            if (!deleting) return
            deleteOnce()
            deleteHandler.postDelayed(this, 42L)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun blurAvailable(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val manager = getSystemService(WindowManager::class.java) ?: return false
        return manager.isCrossWindowBlurEnabled
    }

    /**
     * Ask Android to blur the apps behind the IME window.
     * This is real system window blur, not a blurred bitmap or a fake translucent tint.
     * Devices/system builds that disable cross-window blur fall back to a more opaque glass.
     */
    private fun applyGlassWindow() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val imeWindow = window?.window ?: return
        val blurOn = blurAvailable()
        val radius = Prefs.get(this, "blur_radius", 38).coerceIn(0, 60)
        if (blurOn && radius > 0) {
            imeWindow.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            imeWindow.setBackgroundBlurRadius(dp(radius))
            imeWindow.setDimAmount(0f)
            imeWindow.setBackgroundDrawable(ColorDrawable(Color.argb(78, 222, 233, 249)))
        } else {
            imeWindow.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            imeWindow.setBackgroundBlurRadius(0)
            imeWindow.setDimAmount(0f)
            imeWindow.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
    }

    override fun onCreateInputView(): View {
        applyGlassWindow()
        return buildKeyboard()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        applyGlassWindow()
        // Rebuild only when the keyboard is shown, so changes made in Settings are applied.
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
        val blurOn = blurAvailable() &&
            Prefs.get(this, "blur_radius", 38).coerceIn(0, 60) > 0
        val panelOpacity = Prefs.get(this, "panel_opacity", 62).coerceIn(45, 95)
        val keyOpacity = Prefs.get(this, "key_opacity", 94).coerceIn(78, 100)
        val keyRadius = Prefs.get(this, "key_radius", 13).coerceIn(8, 20)
        val widthPercent = Prefs.get(this, "width", 100).coerceIn(60, 100)
        val heightPercent = Prefs.get(this, "height", 95).coerceIn(75, 125)
        val mode = Prefs.mode(this)
        val density = resources.displayMetrics.density

        // Wider, lower keycaps: the shape is a rounded rectangle, not a pill.
        val keyHeight = dp((38f * heightPercent / 100f).toInt().coerceIn(29, 48))
        val modeWidthFactor = if (mode == "full") 1f else 0.82f
        val panelWidth = (resources.displayMetrics.widthPixels *
            widthPercent / 100f * modeWidthFactor).toInt()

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
            setPadding(dp(4), dp(5), dp(4), dp(5))
            // If system blur is unavailable, use a stronger tint rather than exposing
            // crisp app icons through the keyboard.
            background = panelBackground(if (blurOn) panelOpacity else maxOf(panelOpacity, 91))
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
                    isFocusable = true
                    contentDescription = when (label) {
                        "⌫" -> "Delete"
                        "↵" -> "Enter"
                        "⇧" -> "Shift"
                        else -> label
                    }
                    setOnTouchListener { view, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                view.animate().cancel()
                                view.animate().scaleX(0.97f).scaleY(0.95f)
                                    .alpha(0.82f).setDuration(45L).start()
                                Haptics.perform(this@LucienImeService)
                                if (label == "⌫") {
                                    deleting = true
                                    deleteOnce()
                                    deleteHandler.removeCallbacks(repeatDelete)
                                    deleteHandler.postDelayed(repeatDelete, 300L)
                                } else {
                                    press(label)
                                }
                                true
                            }
                            MotionEvent.ACTION_UP -> {
                                if (label == "⌫") stopContinuousDelete()
                                view.animate().cancel()
                                view.animate().scaleX(1f).scaleY(1f)
                                    .alpha(1f).setDuration(65L).start()
                                true
                            }
                            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                                if (label == "⌫") stopContinuousDelete()
                                view.animate().cancel()
                                view.animate().scaleX(1f).scaleY(1f)
                                    .alpha(1f).setDuration(55L).start()
                                true
                            }
                            else -> true
                        }
                    }
                }

                val weight = when (label) {
                    "English" -> 3.8f
                    "?123", "↵", "⇧", "⌫" -> 1.35f
                    "☺" -> 1.15f
                    else -> 1f
                }
                val keyParams = LinearLayout.LayoutParams(0, keyHeight, weight)
                keyParams.setMargins(dp(2), dp(2), dp(2), dp(2))
                line.addView(key, keyParams)
            }
            panel.addView(line, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                keyHeight + dp(4)
            ))
        }

        frame.addView(panel)
        return frame
    }

    private fun panelBackground(opacity: Int) = GradientDrawable().apply {
        val alpha = (opacity * 255 / 100).coerceIn(0, 255)
        setColor(Color.argb(alpha, 224, 233, 247))
        cornerRadius = 25 * resources.displayMetrics.density
        setStroke(
            (1 * resources.displayMetrics.density).toInt().coerceAtLeast(1),
            Color.argb(190, 255, 255, 255)
        )
    }

    private fun keyBackground(opacity: Int, radius: Int) = GradientDrawable().apply {
        val alpha = (opacity * 255 / 100).coerceIn(0, 255)
        setColor(Color.argb(alpha, 252, 253, 255))
        // Keep the radius proportional to key height so the keycaps stay rectangular.
        cornerRadius = radius * resources.displayMetrics.density
        setStroke(
            (1 * resources.displayMetrics.density).toInt().coerceAtLeast(1),
            Color.argb(155, 255, 255, 255)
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
            "↵" -> {
                val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
                if (action != null && action != EditorInfo.IME_ACTION_NONE &&
                    action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                    connection.performEditorAction(action)
                } else {
                    connection.commitText("\n", 1)
                }
            }
            "English" -> connection.commitText(" ", 1)
            "⇧", "?123" -> { }
            "☺" -> connection.commitText("😊", 1)
            "." -> connection.commitText(".", 1)
            "," -> connection.commitText(",", 1)
            else -> connection.commitText(key, 1)
        }
    }
}
