package com.lucien.keyboard

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

class LucienImeService : InputMethodService() {
    private var candidateRow: LinearLayout? = null
    private var candidateScroller: HorizontalScrollView? = null
    private var candidateWords: List<String> = emptyList()
    private var renderedCandidateCount = 0
    private var serviceDestroyed = false
    private var dictionaryLoadFailed = false
    private var keyboardPanel: LinearLayout? = null
    private var rootFrame: FrameLayout? = null
    private var floating = false
    private var dragX = 0f
    private var dragY = 0f
    private var startTranslationX = 0f
    private var startTranslationY = 0f
    private var panelScale = 1f
    private var pinyinBuffer = ""
    private var latinTyping = false
    private var symbolsPage = 0
    private val spaceHandler = Handler(Looper.getMainLooper())
    private data class KeyTarget(val label: String, val view: TextView)
    private data class KeyPress(
        var target: KeyTarget?, var held: Boolean = false, var timer: Runnable? = null,
        val initialX: Float = 0f, val initialY: Float = 0f, val beganOnSpace: Boolean = false
    )
    private val keyTargets = mutableListOf<KeyTarget>()
    private val keyPresses = HashMap<Int, KeyPress>()
    private var shifted = false
    private var renderedNight = false
    private val nightMode: Boolean
        get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val keyText: Int get() = if (nightMode) Color.rgb(239, 244, 251) else Color.rgb(29, 34, 43)
    private val candidateText: Int get() = if (nightMode) Color.rgb(220, 230, 244) else Color.rgb(48, 65, 87)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun applyGlassWindow() {
        val imeWindow = window?.window ?: return
        val blurRadius = Prefs.get(this, "blur_radius", 48).coerceIn(0, 80)

        // Android applies BLUR_BEHIND to the entire IME window, not an individual
        // child view. Keep it for the docked keyboard only; in floating mode use
        // a stronger frosted tint so a full-width blur slab cannot appear behind
        // the smaller floating panel.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurRadius > 0 && !Prefs.isFloating(this)) {
            imeWindow.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            imeWindow.setBackgroundBlurRadius(dp(blurRadius))
            imeWindow.setDimAmount(0f)
            imeWindow.setBackgroundDrawable(ColorDrawable(if (nightMode) Color.argb(2, 20, 25, 35) else Color.argb(2, 224, 233, 247)))
        } else {
            imeWindow.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                imeWindow.setBackgroundBlurRadius(0)
            }
            imeWindow.setDimAmount(0f)
            imeWindow.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
    }

    private val inputMethodManager: InputMethodManager
        get() = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager

    // Android's selected subtype is the source of truth. A saved preference
    // must never override a language chosen through the system IME picker.
    @Suppress("DEPRECATION")
    private fun syncLanguageFromSubtype(subtype: InputMethodSubtype?): Boolean {
        if (subtype == null) return false
        val locale = subtype.languageTag.ifBlank { subtype.locale }
        val language = when (locale.substringBefore('-').substringBefore('_').lowercase()) {
            "zh" -> "zh"
            "fr" -> "fr"
            "en" -> "en"
            else -> return false
        }
        if (Prefs.language(this) == language) return false
        if (pinyinBuffer.isNotEmpty()) currentInputConnection?.finishComposingText()
        pinyinBuffer = ""
        latinTyping = false
        symbolsPage = 0
        Prefs.setLanguage(this, language)
        return true
    }

    override fun onCurrentInputMethodSubtypeChanged(newSubtype: InputMethodSubtype) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype)
        if (syncLanguageFromSubtype(newSubtype) && isInputViewShown && rootFrame != null) {
            replaceKeyboard()
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Parse and index the bundled dictionary once, off the UI thread.
        if (!PinyinEngine.isReady) {
            Thread({
                val result = runCatching {
                    PinyinEngine.load(assets.open("pinyin_simp.dict.yaml").bufferedReader(Charsets.UTF_8))
                }
                spaceHandler.post {
                    if (!serviceDestroyed) {
                        dictionaryLoadFailed = result.isFailure
                        result.exceptionOrNull()?.let { android.util.Log.e("LucienKeyboard", "Pinyin dictionary load failed", it) }
                        if (Prefs.language(this) == "zh" && candidateRow != null) refreshCandidates()
                    }
                }
            }, "Lucien-Pinyin-Dictionary").start()
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        syncLanguageFromSubtype(inputMethodManager.currentInputMethodSubtype)
        applyGlassWindow()
        return buildKeyboard()
    }

    private fun updateWindowSize() {
        val imeWindow = window?.window ?: return
        imeWindow.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
            if (floating) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (isInputViewShown && renderedNight != nightMode) {
            applyGlassWindow()
            replaceKeyboard()
        }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        updateWindowSize()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        syncLanguageFromSubtype(inputMethodManager.currentInputMethodSubtype)
        pinyinBuffer = ""
        latinTyping = false
        symbolsPage = 0
        shifted = false
        applyGlassWindow()
        replaceKeyboard()
    }

    private fun replaceKeyboard() {
        setInputView(buildKeyboard())
        updateWindowSize()
    }

    // Make the full floating surface transparent to touches outside the
    // actual panel. It does not reserve the height of the screen in the app.
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        if (!floating) return
        val panel = keyboardPanel
        val decor = window?.window?.decorView ?: return
        outInsets.contentTopInsets = decor.height
        outInsets.visibleTopInsets = decor.height
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.setEmpty()
        if (panel != null && panel.width > 0 && panel.height > 0 && panel.isShown) {
            val xy = IntArray(2)
            panel.getLocationInWindow(xy)
            outInsets.touchableRegion.set(xy[0], xy[1],
                xy[0] + (panel.width * panel.scaleX).toInt(),
                xy[1] + (panel.height * panel.scaleY).toInt())
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        if (dragging) saveFloatingPosition()
        dragging = false
        pinching = false
        cancelAllKeyPresses()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        serviceDestroyed = true
        candidateScroller = null
        candidateRow = null
        cancelAllKeyPresses()
        spaceHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildKeyboard(): View {
        cancelAllKeyPresses()
        keyTargets.clear()
        dragging = false
        pinching = false
        renderedNight = nightMode
        floating = Prefs.isFloating(this)
        panelScale = if (floating) Prefs.get(this, "float_scale", 100).coerceIn(85, 115) / 100f else 1f
        val savedPanelOpacity = Prefs.get(this, "panel_opacity", 48).coerceIn(25, 95)
        val panelOpacity = if (floating) maxOf(savedPanelOpacity, 76) else savedPanelOpacity
        val keyOpacity = Prefs.get(this, "key_opacity", 62).coerceIn(35, 100)
        val keyRadius = Prefs.get(this, "key_radius", 13).coerceIn(8, 24)
        val widthPercent = Prefs.get(this, "width", 100).coerceIn(60, 100)
        val heightPercent = Prefs.get(this, "height", 95).coerceIn(75, 125)
        val mode = Prefs.mode(this)
        val language = Prefs.language(this)

        // Increase target height and keep the gap inside each target, not
        // between hitboxes. One-hand settings apply only to the docked mode.
        val keyHeight = dp((46f * heightPercent / 100f).toInt().coerceIn(37, 57))
        val modeWidthFactor = if (floating) 1f else when (mode) { "left", "right" -> 0.84f; else -> 1f }
        val floatWidthFactor = if (floating) 0.94f else 1f
        val panelWidth = (resources.displayMetrics.widthPixels * widthPercent / 100f *
            modeWidthFactor * floatWidthFactor).toInt()

        // The idle panel has only the four key rows and its normal padding.
        val estimatedPanelHeight = dp(9) + keyHeight * 4
        val screenHeight = dp(resources.configuration.screenHeightDp).coerceAtLeast(estimatedPanelHeight)
        val frameHeight = if (floating) screenHeight else estimatedPanelHeight
        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
            minimumHeight = frameHeight
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                if (floating) frameHeight else FrameLayout.LayoutParams.WRAP_CONTENT)
        }
        rootFrame = frame

        val panelGravity = if (floating) Gravity.TOP or Gravity.LEFT else when (mode) {
            "left" -> Gravity.BOTTOM or Gravity.START
            "right" -> Gravity.BOTTOM or Gravity.END
            else -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(4), dp(3), dp(5))
            // A single rounded glass panel; keycaps remain translucent above it.
            background = panelBackground(panelOpacity)
            elevation = dp(5).toFloat()
            pivotX = 0f
            pivotY = 0f
            layoutParams = FrameLayout.LayoutParams(
                panelWidth,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                panelGravity
            )
        }
        keyboardPanel = panel

        // No permanent toolbar. Move the floating panel using a spacebar drag.
        val suggestions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setPadding(dp(3), 0, dp(3), dp(2))
        }
        candidateRow = suggestions
        val candidateScroll = HorizontalScrollView(this).apply {
            visibility = View.GONE
            isHorizontalScrollBarEnabled = false
            isFillViewport = false
            clipToPadding = false
            clipChildren = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(suggestions, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }
        candidateScroller = candidateScroll
        candidateScroll.setOnScrollChangeListener { view, x, _, _, _ ->
            if (view === candidateScroller && renderedCandidateCount < candidateWords.size &&
                suggestions.width - candidateScroll.width - x <= dp(120)) {
                appendCandidatePage()
            }
        }
        panel.addView(candidateScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(34)
        ))
        refreshCandidates()

        val rows = if (symbolsPage == 1) listOf(
            listOf("1","2","3","4","5","6","7","8","9","0"),
            listOf("@","#","$","%","&","-","+","(",")","/"),
            listOf("=","*","\"","'",":",";","!","?","⌫"),
            listOf("ABC","☺",",",when(language) { "fr" -> "Français"; "zh" -> "拼音"; else -> "English" },".","↵")
        ) else if (symbolsPage == 2) listOf(
            listOf("😀","😂","🥰","😍","😊","😭","👍","❤️","🎉","🙏"),
            listOf("😎","🤔","😅","😘","👏","🔥","✨","💯","🥳","🙌"),
            listOf("😉","😴","🤝","💡","📚","✈️","🌍","💬","⌫"),
            listOf("ABC","?123","☺",when(language) { "fr" -> "Français"; "zh" -> "拼音"; else -> "English" },".","↵")
        ) else listOf(
            listOf("q","w","e","r","t","y","u","i","o","p"),
            listOf("a","s","d","f","g","h","j","k","l"),
            listOf("⇧","z","x","c","v","b","n","m","⌫"),
            listOf("?123",",","☺", when(language) { "fr" -> "Français"; "zh" -> "拼音"; else -> "English" },".","↵")
        )

        // Handle the whole key grid (not individual key hitboxes). Every
        // finger has its own state, and moving before release retargets it.
        val keyArea = object : LinearLayout(this) {
            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true
            override fun onTouchEvent(event: MotionEvent): Boolean = handleKeyTouch(this, event)
        }.apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
        }
        rows.forEach { row ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            row.forEach { label ->
                val special = label.length > 1 || label in listOf("⇧", "⌫", ",", "↵", ".")
                val key = TextView(this).apply {
                    text = if (shifted && label.length == 1 && label[0] in 'a'..'z') label.uppercase() else label
                    textSize = when {
                        isSpaceLabel(label) -> 12f
                        special -> 15f
                        else -> 20f
                    }
                    setTextColor(keyText)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    background = keyBackground(keyOpacity, keyRadius)
                    isClickable = true
                    isFocusable = true
                    contentDescription = when (label) {
                        "⌫" -> "Delete"; "↵" -> "Enter"; "⇧" -> "Shift"; else -> label
                    }
                    // Accessibility click path; normal multitouch is routed at the grid.
                    setOnClickListener { performKey(label) }
                }
                val weight = when (label) {
                    "English", "Français", "拼音" -> 3.8f
                    "?123", "↵", "⇧", "⌫" -> 1.35f
                    "☺" -> 1.15f
                    "ABC" -> 1.2f
                    else -> 1f
                }
                line.addView(key, LinearLayout.LayoutParams(0, keyHeight, weight))
                keyTargets.add(KeyTarget(label, key))
            }
            keyArea.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, keyHeight))
        }
        panel.addView(keyArea, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT))
        frame.addView(panel)
        if (floating) {
            // A visible candidate strip grows upward; the bottom edge and all
            // four key rows stay where the user's thumbs expect them.
            panel.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                val oldHeight = oldBottom - oldTop
                val newHeight = bottom - top
                if (frame === rootFrame && oldHeight > 0 && newHeight != oldHeight) {
                    val (maxX, maxY) = floatBounds(frame, panel)
                    panel.translationX = panel.translationX.coerceIn(0f, maxX)
                    panel.translationY = (panel.translationY + (oldHeight - newHeight) * panel.scaleY).coerceIn(floatingMinY(maxY, panel), maxY)
                    frame.invalidate()
                }
            }
            frame.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                if (frame === rootFrame && !dragging && panel.width > 0 && panel.height > 0 &&
                    (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)) {
                    restoreFloatingPosition()
                }
            }
        }
        return frame
    }

    private fun floatBounds(root: FrameLayout, panel: View): Pair<Float, Float> {
        return Pair(max(0f, root.width - panel.width * panel.scaleX),
            max(0f, root.height - panel.height * panel.scaleY))
    }

    // Reserve only movement room (not a visible panel or touch area) above
    // the idle keyboard, so the candidate row can always expand upward.
    private fun floatingMinY(maxY: Float, panel: View): Float =
        if (candidateScroller?.visibility == View.VISIBLE) 0f else minOf(maxY, dp(34) * panel.scaleY)

    private fun restoreFloatingPosition() {
        val panel = keyboardPanel ?: return
        val root = rootFrame ?: return
        val maxScale = minOf(1.15f, root.width.toFloat() / panel.width.coerceAtLeast(1), root.height.toFloat() / panel.height.coerceAtLeast(1)).coerceAtLeast(0.85f)
        panelScale = panelScale.coerceIn(0.85f, maxScale)
        panel.scaleX = panelScale
        panel.scaleY = panelScale
        val (maxX, maxY) = floatBounds(root, panel)
        val rowHeight = if (candidateScroller?.visibility == View.VISIBLE) dp(34) * panelScale else 0f
        val compactMaxY = maxY + rowHeight
        panel.translationX = maxX * Prefs.get(this, "float_x", 500).coerceIn(0, 1000) / 1000f
        panel.translationY = (compactMaxY * Prefs.get(this, "float_y", 950).coerceIn(0, 1000) / 1000f - rowHeight).coerceIn(floatingMinY(maxY, panel), maxY)
    }

    private fun moveFloating(x: Float, y: Float) {
        val panel = keyboardPanel ?: return
        val root = rootFrame ?: return
        val (maxX, maxY) = floatBounds(root, panel)
        panel.translationX = x.coerceIn(0f, maxX)
        panel.translationY = y.coerceIn(floatingMinY(maxY, panel), maxY)
        // Recompute the input region after each move. Do not reset the drag
        // position when Android traverses the transparent root.
        root.invalidate()
        root.requestLayout()
    }

    private fun saveFloatingPosition() {
        val panel = keyboardPanel ?: return
        val root = rootFrame ?: return
        val (maxX, maxY) = floatBounds(root, panel)
        if (maxX > 0f) Prefs.set(this, "float_x", (1000f * panel.translationX / maxX).toInt())
        val rowHeight = if (candidateScroller?.visibility == View.VISIBLE) dp(34) * panelScale else 0f
        if (maxY + rowHeight > 0f) Prefs.set(this, "float_y",
            (1000f * (panel.translationY + rowHeight) / (maxY + rowHeight)).toInt().coerceIn(0, 1000))
        Prefs.set(this, "float_scale", (panelScale * 100).toInt())
    }

    private var dragging = false
    private var pinching = false
    private var dragPointer = -1
    private var pinchSpan = 1f
    private var pinchScale = 1f

    private fun rawX(event: MotionEvent, index: Int): Float =
        if (Build.VERSION.SDK_INT >= 29) event.getRawX(index)
        else event.rawX + (event.getX(index) - event.x) * panelScale
    private fun rawY(event: MotionEvent, index: Int): Float =
        if (Build.VERSION.SDK_INT >= 29) event.getRawY(index)
        else event.rawY + (event.getY(index) - event.y) * panelScale

    private fun beginDrag(event: MotionEvent, index: Int, x: Float, y: Float) {
        cancelAllKeyPresses()
        dragging = true
        pinching = false
        dragPointer = event.getPointerId(index)
        dragX = x
        dragY = y
        startTranslationX = keyboardPanel?.translationX ?: 0f
        startTranslationY = keyboardPanel?.translationY ?: 0f
    }

    private fun span(event: MotionEvent): Float =
        hypot(rawX(event, 0) - rawX(event, 1), rawY(event, 0) - rawY(event, 1)).coerceAtLeast(1f)

    private fun beginPinch(event: MotionEvent) {
        cancelAllKeyPresses()
        dragging = true
        pinching = true
        pinchSpan = span(event)
        pinchScale = panelScale
    }

    private fun handleFloatingGesture(event: MotionEvent): Boolean {
        if (!dragging) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount == 2) beginPinch(event)
            }
            MotionEvent.ACTION_MOVE -> {
                if (pinching && event.pointerCount >= 2) {
                    val panel = keyboardPanel ?: return true
                    val root = rootFrame ?: return true
                    val maxScale = minOf(1.15f,
                        root.width.toFloat() / panel.width.coerceAtLeast(1),
                        root.height.toFloat() / panel.height.coerceAtLeast(1)).coerceAtLeast(0.85f)
                    panelScale = (pinchScale * span(event) / pinchSpan).coerceIn(0.85f, maxScale)
                    panel.scaleX = panelScale
                    panel.scaleY = panelScale
                    moveFloating(panel.translationX, panel.translationY)
                } else {
                    val i = event.findPointerIndex(dragPointer)
                    if (i >= 0) moveFloating(startTranslationX + rawX(event, i) - dragX,
                        startTranslationY + rawY(event, i) - dragY)
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (event.pointerCount == 2) {
                    val remaining = if (event.actionIndex == 0) 1 else 0
                    beginDrag(event, remaining, rawX(event, remaining), rawY(event, remaining))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                pinching = false
                saveFloatingPosition()
            }
        }
        return true
    }

    private fun keyAt(area: LinearLayout, x: Float, y: Float): KeyTarget? {
        if (x < 0f || y < 0f || x >= area.width || y >= area.height) return null
        for (target in keyTargets) {
            val key = target.view
            val row = key.parent as? View ?: continue
            val left = row.left + key.left
            val top = row.top + key.top
            if (x >= left && x < left + key.width && y >= top && y < top + key.height) return target
        }
        return null
    }

    private fun updatePressedVisual(target: KeyTarget?) {
        if (target != null) target.view.isPressed = keyPresses.values.any { it.target === target }
    }

    private fun setPressTarget(state: KeyPress, target: KeyTarget?) {
        if (state.target === target || state.held) return
        state.timer?.let { spaceHandler.removeCallbacks(it) }
        state.timer = null
        val previous = state.target
        state.target = target
        updatePressedVisual(previous)
        updatePressedVisual(target)
        if (target == null) return
        if (isSpaceLabel(target.label)) {
            val task = Runnable {
                if (state.target === target && keyPresses.values.any { it === state }) {
                    state.held = true
                    showLanguagePicker()
                }
            }
            state.timer = task
            spaceHandler.postDelayed(task, 450L)
        } else if (target.label == "⌫") {
            val task = object : Runnable {
                override fun run() {
                    if (state.target !== target || keyPresses.values.none { it === state }) return
                    state.held = true
                    deleteOnce()
                    spaceHandler.postDelayed(this, 48L)
                }
            }
            state.timer = task
            spaceHandler.postDelayed(task, 320L)
        }
    }

    private fun cancelAllKeyPresses() {
        keyPresses.values.forEach {
            it.timer?.let { task -> spaceHandler.removeCallbacks(task) }
            it.target?.view?.isPressed = false
        }
        keyPresses.clear()
    }

    private fun handleKeyTouch(area: LinearLayout, event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            dragging = false
            pinching = false
        }
        if (handleFloatingGesture(event)) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) cancelAllKeyPresses()
                val i = event.actionIndex
                val target = keyAt(area, event.getX(i), event.getY(i))
                val onSpace = target?.let { isSpaceLabel(it.label) } == true
                // Two fingers beginning on the spacebar pinch. Two-thumb
                // letter typing remains entirely independent.
                if (floating && event.pointerCount == 2 && onSpace &&
                    keyPresses.values.any { it.beganOnSpace && !it.held }) {
                    beginPinch(event)
                    return true
                }
                val state = KeyPress(null, initialX = rawX(event, i), initialY = rawY(event, i), beganOnSpace = onSpace)
                keyPresses[event.getPointerId(i)] = state
                setPressTarget(state, target)
                if (state.target != null) Haptics.perform(this)
            }
            MotionEvent.ACTION_MOVE -> {
                if (floating && event.pointerCount == 1) {
                    val state = keyPresses[event.getPointerId(0)]
                    if (state != null && state.beganOnSpace && !state.held) {
                        val dx = rawX(event, 0) - state.initialX
                        val dy = rawY(event, 0) - state.initialY
                        // Deliberate movement from the spacebar, before the
                        // stationary long-press timeout, moves the keyboard.
                        if (abs(dy) >= dp(15) || abs(dx) >= dp(22)) {
                            beginDrag(event, 0, state.initialX, state.initialY)
                            handleFloatingGesture(event)
                            return true
                        }
                    }
                }
                for (i in 0 until event.pointerCount) {
                    val state = keyPresses[event.getPointerId(i)] ?: continue
                    if (state.held) {
                        // Stop continuous deletion if the finger leaves delete.
                        if (state.target !== keyAt(area, event.getX(i), event.getY(i))) {
                            state.timer?.let { spaceHandler.removeCallbacks(it) }
                            state.timer = null
                        }
                    } else setPressTarget(state, keyAt(area, event.getX(i), event.getY(i)))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = event.actionIndex
                val id = event.getPointerId(i)
                val state = keyPresses[id] ?: return true
                if (!state.held) setPressTarget(state, keyAt(area, event.getX(i), event.getY(i)))
                keyPresses.remove(id)
                state.timer?.let { spaceHandler.removeCallbacks(it) }
                updatePressedVisual(state.target)
                if (!state.held) state.target?.let { performKey(it.label) }
            }
            MotionEvent.ACTION_CANCEL -> cancelAllKeyPresses()
        }
        return true
    }

    private fun performKey(label: String) {
        when {
            label == "⌫" -> deleteOnce()
            isSpaceLabel(label) -> press("SPACE")
            label == "⇧" -> {
                if (Prefs.language(this) != "zh") {
                    shifted = !shifted
                    keyTargets.forEach { target ->
                        if (target.label.length == 1 && target.label[0] in 'a'..'z')
                            target.view.text = if (shifted) target.label.uppercase() else target.label
                    }
                }
            }
            else -> {
                val actual = if (shifted && label.length == 1 && label[0] in 'a'..'z') label.uppercase() else label
                press(actual)
                if (shifted && actual != label) {
                    shifted = false
                    keyTargets.forEach { target -> if (target.label.length == 1 && target.label[0] in 'a'..'z') target.view.text = target.label }
                }
            }
        }
    }

    private fun isSpaceLabel(label: String): Boolean =
        label == "English" || label == "Français" || label == "拼音"

    private fun showLanguagePicker() {
        // Use the system picker rather than an IME-owned activity dialog;
        // selecting a Lucien subtype now drives both UI and text composition.
        inputMethodManager.showInputMethodPicker()
    }

    private fun refreshCandidates() {
        val row = candidateRow ?: return
        row.removeAllViews()
        candidateWords = emptyList()
        renderedCandidateCount = 0
        candidateScroller?.scrollTo(0, 0)
        val language = Prefs.language(this)
        val prefix = if (language == "zh") pinyinBuffer else if (!latinTyping || !Prefs.predictionsEnabled(this)) "" else {
            val before = currentInputConnection?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
            before.takeLastWhile { it.isLetter() }
        }
        if (prefix.isEmpty() || symbolsPage != 0) {
            candidateScroller?.visibility = View.GONE
            return
        }
        if (language == "zh" && !PinyinEngine.isReady) {
            candidateScroller?.visibility = View.VISIBLE
            row.addView(TextView(this).apply {
                text = if (dictionaryLoadFailed) "拼音词库加载失败" else "正在加载拼音词库…"
                textSize = 13f
                setTextColor(candidateText)
                setPadding(dp(10), 0, dp(10), 0)
                gravity = Gravity.CENTER_VERTICAL
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)))
            return
        }
        candidateWords = if (language == "zh") PinyinEngine.suggest(prefix, Int.MAX_VALUE)
            else LocalPredictor.suggest(this, prefix, 3, language)
        candidateScroller?.visibility = if (candidateWords.isEmpty()) View.GONE else View.VISIBLE
        appendCandidatePage()
    }

    private fun appendCandidatePage() {
        val row = candidateRow ?: return
        // Render candidates in batches so long syllable lists remain smooth.
        // Swiping near the right edge loads the next batch automatically.
        val end = minOf(renderedCandidateCount + 36, candidateWords.size)
        while (renderedCandidateCount < end) {
            val word = candidateWords[renderedCandidateCount++]
            val item = TextView(this).apply {
                text = word
                textSize = 14f
                gravity = Gravity.CENTER
                minWidth = dp(48)
                setTextColor(candidateText)
                setPadding(dp(10), 0, dp(10), 0)
                setOnClickListener { applySuggestion(word) }
            }
            row.addView(item, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)
            ))
        }
    }

    private fun applySuggestion(word: String) {
        val connection = currentInputConnection ?: return
        if (Prefs.language(this) == "zh") {
            connection.setComposingText(word, 1)
            connection.finishComposingText()
            pinyinBuffer = ""
        } else {
            val before = connection.getTextBeforeCursor(64, 0)?.toString().orEmpty()
            val prefix = before.takeLastWhile { it.isLetter() }
            if (prefix.isNotEmpty()) connection.deleteSurroundingText(prefix.length, 0)
            connection.commitText(word, 1)
            latinTyping = false
        }
        refreshCandidates()
    }

    private fun learnCurrentWord() {
        val before = currentInputConnection?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        val word = before.trimEnd().takeLastWhile { it.isLetter() }.lowercase()
        if (word.length >= 2) LocalPredictor.learn(this, word, Prefs.language(this))
    }

    private fun panelBackground(opacity: Int) = GradientDrawable().apply {
        val alpha = (opacity * 255 / 100).coerceIn(0, 255)
        setColor(if (nightMode) Color.argb(alpha, 24, 30, 41) else Color.argb(alpha, 224, 233, 247))
        cornerRadius = 24 * resources.displayMetrics.density
        setStroke(dp(1), if (nightMode) Color.argb(160, 116, 130, 150) else Color.argb(190, 255, 255, 255))
    }

    private fun keyBackground(opacity: Int, radius: Int): StateListDrawable {
        fun surface(pressed: Boolean) = InsetDrawable(GradientDrawable().apply {
            val alpha = (opacity * 255 / 100).coerceIn(0, 255)
            setColor(if (nightMode) {
                if (pressed) Color.rgb(80, 105, 142) else Color.argb(alpha.coerceAtLeast(160), 65, 74, 90)
            } else {
                if (pressed) Color.rgb(185, 205, 233) else Color.argb(alpha, 242, 247, 255)
            })
            cornerRadius = radius * resources.displayMetrics.density
            setStroke(dp(1), if (nightMode) Color.argb(115, 120, 143, 173) else Color.argb(155, 255, 255, 255))
        }, dp(1), dp(2), dp(1), dp(2))
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), surface(true))
            addState(intArrayOf(), surface(false))
        }
    }

    private fun deleteOnce() {
        val connection = currentInputConnection
        if (Prefs.language(this) == "zh" && pinyinBuffer.isNotEmpty()) {
            pinyinBuffer = pinyinBuffer.dropLast(1)
            connection?.setComposingText(pinyinBuffer, 1)
            if (pinyinBuffer.isEmpty()) connection?.finishComposingText()
        } else {
            connection?.deleteSurroundingText(1, 0)
        }
        refreshCandidates()
    }

    private fun press(key: String) {
        val connection = currentInputConnection ?: return
        if (Prefs.language(this) != "zh") latinTyping = symbolsPage == 0 && key.length == 1 && key[0].isLetter()
        when (key) {
            "↵" -> {
                if (Prefs.language(this) == "zh" && pinyinBuffer.isNotEmpty()) {
                    val best = PinyinEngine.suggest(pinyinBuffer, 1).firstOrNull()
                    if (best != null) { connection.setComposingText(best, 1); connection.finishComposingText() } else connection.finishComposingText()
                    pinyinBuffer = ""
                }
                val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
                if (action != null && action != EditorInfo.IME_ACTION_NONE &&
                    action != EditorInfo.IME_ACTION_UNSPECIFIED) connection.performEditorAction(action)
                else connection.commitText("\n", 1)
            }
            "SPACE" -> {
                if (Prefs.language(this) == "zh" && pinyinBuffer.isNotEmpty()) {
                    val best = PinyinEngine.suggest(pinyinBuffer, 1).firstOrNull()
                    if (best != null) {
                        connection.setComposingText(best, 1)
                        connection.finishComposingText()
                    } else {
                        connection.finishComposingText()
                    }
                    pinyinBuffer = ""
                } else {
                    learnCurrentWord()
                    connection.commitText(" ", 1)
                }
            }
            "?123" -> { symbolsPage = 1; replaceKeyboard() }
            "☺" -> { symbolsPage = if (symbolsPage == 2) 0 else 2; replaceKeyboard() }
            "ABC" -> { symbolsPage = 0; replaceKeyboard() }
            "⇧" -> { }
            ".", ",", "!", "?", ":", ";", "'", "\" ", "@", "#", "$", "%", "&", "-", "+", "(", ")", "/", "=", "*" -> {
                if (Prefs.language(this) == "zh" && pinyinBuffer.isNotEmpty()) {
                    val best = PinyinEngine.suggest(pinyinBuffer, 1).firstOrNull()
                    if (best != null) { connection.setComposingText(best, 1); connection.finishComposingText(); connection.commitText(key, 1) }
                    else { connection.finishComposingText(); connection.commitText(key, 1) }
                    pinyinBuffer = ""
                } else { learnCurrentWord(); connection.commitText(key, 1) }
            }
            else -> {
                if (Prefs.language(this) == "zh" && key.length == 1 && key[0].isLetter()) {
                    pinyinBuffer += key.lowercase()
                    connection.setComposingText(pinyinBuffer, 1)
                } else connection.commitText(key, 1)
            }
        }
        refreshCandidates()
    }
}
