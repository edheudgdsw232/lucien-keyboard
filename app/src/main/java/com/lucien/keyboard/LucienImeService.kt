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
import android.view.ScaleGestureDetector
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
import kotlin.math.min

class LucienImeService : InputMethodService() {
    private val deleteHandler = Handler(Looper.getMainLooper())
    private var deleting = false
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
    private var symbolsPage = 0
    private var spaceLongPressed = false
    private val spaceHandler = Handler(Looper.getMainLooper())
    private var spaceLongPressTask: Runnable? = null

    private val repeatDelete = object : Runnable {
        override fun run() {
            if (!deleting) return
            deleteOnce()
            deleteHandler.postDelayed(this, 42L)
        }
    }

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
            imeWindow.setBackgroundDrawable(ColorDrawable(Color.argb(2, 224, 233, 247)))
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
        symbolsPage = 0
        Prefs.setLanguage(this, language)
        return true
    }

    override fun onCurrentInputMethodSubtypeChanged(newSubtype: InputMethodSubtype) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype)
        if (syncLanguageFromSubtype(newSubtype) && isInputViewShown && rootFrame != null) {
            setInputView(buildKeyboard())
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

    override fun onCreateInputView(): View {
        syncLanguageFromSubtype(inputMethodManager.currentInputMethodSubtype)
        applyGlassWindow()
        return buildKeyboard()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        syncLanguageFromSubtype(inputMethodManager.currentInputMethodSubtype)
        pinyinBuffer = ""
        symbolsPage = 0
        applyGlassWindow()
        setInputView(buildKeyboard())
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        stopContinuousDelete()
        spaceLongPressTask?.let { spaceHandler.removeCallbacks(it) }
        spaceLongPressTask = null
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        serviceDestroyed = true
        candidateScroller = null
        candidateRow = null
        stopContinuousDelete()
        deleteHandler.removeCallbacksAndMessages(null)
        spaceLongPressTask?.let { spaceHandler.removeCallbacks(it) }
        spaceHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildKeyboard(): View {
        floating = Prefs.isFloating(this)
        panelScale = 1f
        val savedPanelOpacity = Prefs.get(this, "panel_opacity", 48).coerceIn(25, 95)
        val panelOpacity = if (floating) maxOf(savedPanelOpacity, 76) else savedPanelOpacity
        val keyOpacity = Prefs.get(this, "key_opacity", 62).coerceIn(35, 100)
        val keyRadius = Prefs.get(this, "key_radius", 13).coerceIn(8, 24)
        val widthPercent = Prefs.get(this, "width", 100).coerceIn(60, 100)
        val heightPercent = Prefs.get(this, "height", 95).coerceIn(75, 125)
        val mode = Prefs.mode(this)
        val language = Prefs.language(this)

        val keyHeight = dp((36f * heightPercent / 100f).toInt().coerceIn(29, 47))
        val modeWidthFactor = when (mode) { "left", "right" -> 0.82f; else -> 1f }
        val floatWidthFactor = if (floating) 0.88f else 1f
        val panelWidth = (resources.displayMetrics.widthPixels * widthPercent / 100f *
            modeWidthFactor * floatWidthFactor).toInt()

        val estimatedPanelHeight = dp(34 + 27 + 22) + (keyHeight + dp(4)) * 4
        val extraHeight = if (floating) dp(78) else 0
        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
            minimumHeight = estimatedPanelHeight + extraHeight
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                estimatedPanelHeight + extraHeight
            )
        }
        rootFrame = frame

        val panelGravity = when (mode) {
            "left" -> Gravity.BOTTOM or Gravity.START
            "right" -> Gravity.BOTTOM or Gravity.END
            else -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(5), dp(5), dp(6))
            // A single rounded glass panel; keycaps remain translucent above it.
            background = panelBackground(panelOpacity)
            elevation = dp(5).toFloat()
            layoutParams = FrameLayout.LayoutParams(
                panelWidth,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                panelGravity
            )
        }
        keyboardPanel = panel

        val suggestions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setPadding(dp(3), 0, dp(3), dp(2))
        }
        candidateRow = suggestions
        val candidateScroll = HorizontalScrollView(this).apply {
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

        if (floating) {
            val handle = TextView(this).apply {
                text = "⠿   Lucien Keyboard"
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(92, 108, 130))
                background = ColorDrawable(Color.TRANSPARENT)
                setOnTouchListener { view, event ->
                    handleFloatingTouch(view, event)
                }
            }
            panel.addView(handle, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(27)
            ))
        }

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
                        label in listOf("English", "Français", "拼音") -> 12f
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
                        "⌫" -> "Delete"; "↵" -> "Enter"; "⇧" -> "Shift"; else -> label
                    }
                    setOnTouchListener { view, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                view.animate().cancel()
                                view.animate().scaleX(0.97f).scaleY(0.95f).alpha(0.82f)
                                    .setDuration(35L).start()
                                Haptics.perform(this@LucienImeService)
                                if (isSpaceLabel(label)) {
                                    spaceLongPressed = false
                                    spaceLongPressTask?.let { spaceHandler.removeCallbacks(it) }
                                    val task = Runnable {
                                        spaceLongPressed = true
                                        showLanguagePicker()
                                    }
                                    spaceLongPressTask = task
                                    spaceHandler.postDelayed(task, 450L)
                                } else if (label == "⌫") {
                                    deleting = true
                                    deleteOnce()
                                    deleteHandler.removeCallbacks(repeatDelete)
                                    deleteHandler.postDelayed(repeatDelete, 280L)
                                } else {
                                    press(label)
                                }
                                true
                            }
                            MotionEvent.ACTION_UP -> {
                                if (isSpaceLabel(label)) {
                                    spaceLongPressTask?.let { spaceHandler.removeCallbacks(it) }
                                    if (!spaceLongPressed) press("SPACE")
                                }
                                if (label == "⌫") stopContinuousDelete()
                                view.animate().cancel()
                                view.animate().scaleX(1f).scaleY(1f).alpha(1f)
                                    .setDuration(55L).start()
                                true
                            }
                            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                                if (isSpaceLabel(label)) spaceLongPressTask?.let { spaceHandler.removeCallbacks(it) }
                                if (label == "⌫") stopContinuousDelete()
                                view.animate().cancel()
                                view.animate().scaleX(1f).scaleY(1f).alpha(1f)
                                    .setDuration(45L).start()
                                true
                            }
                            else -> true
                        }
                    }
                }
                val weight = when (label) {
                    "English", "Français", "拼音" -> 3.8f
                    "?123", "↵", "⇧", "⌫" -> 1.35f
                    "☺" -> 1.15f
                    "ABC" -> 1.2f
                    else -> 1f
                }
                val params = LinearLayout.LayoutParams(0, keyHeight, weight)
                params.setMargins(dp(2), dp(2), dp(2), dp(2))
                line.addView(key, params)
            }
            panel.addView(line, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, keyHeight + dp(4)
            ))
        }

        frame.addView(panel)
        if (floating) {
            panel.translationY = -dp(42).toFloat()
            panel.scaleX = panelScale
            panel.scaleY = panelScale
        }
        return frame
    }

    private fun handleFloatingTouch(view: View, event: MotionEvent): Boolean {
        val detector = getScaleDetector()
        detector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragX = event.rawX
                dragY = event.rawY
                startTranslationX = keyboardPanel?.translationX ?: 0f
                startTranslationY = keyboardPanel?.translationY ?: 0f
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount == 1) {
                    val panel = keyboardPanel ?: return true
                    val root = rootFrame ?: return true
                    panel.translationX = startTranslationX + event.rawX - dragX
                    panel.translationY = (startTranslationY + event.rawY - dragY)
                        .coerceIn(-dp(115).toFloat(), dp(8).toFloat())
                    val maxX = max(0f, (root.width - panel.width * panel.scaleX) / 2f)
                    panel.translationX = panel.translationX.coerceIn(-maxX, maxX)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
        }
        return true
    }

    private var scaleDetector: ScaleGestureDetector? = null
    private fun getScaleDetector(): ScaleGestureDetector {
        if (scaleDetector == null) {
            scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val panel = keyboardPanel ?: return false
                    panelScale = (panelScale * detector.scaleFactor).coerceIn(0.78f, 1.18f)
                    panel.scaleX = panelScale
                    panel.scaleY = panelScale
                    return true
                }
            })
        }
        return scaleDetector!!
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
        val prefix = if (language == "zh") pinyinBuffer else {
            val before = currentInputConnection?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
            before.takeLastWhile { it.isLetter() }
        }
        if (prefix.isEmpty()) return
        if (language == "zh" && !PinyinEngine.isReady) {
            row.addView(TextView(this).apply {
                text = if (dictionaryLoadFailed) "拼音词库加载失败" else "正在加载拼音词库…"
                textSize = 13f
                setPadding(dp(10), 0, dp(10), 0)
                gravity = Gravity.CENTER_VERTICAL
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)))
            return
        }
        candidateWords = if (language == "zh") PinyinEngine.suggest(prefix, Int.MAX_VALUE)
            else LocalPredictor.suggest(this, prefix, 3, language)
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
                setTextColor(Color.rgb(48, 65, 87))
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
        setColor(Color.argb(alpha, 224, 233, 247))
        cornerRadius = 27 * resources.displayMetrics.density
        setStroke(dp(1), Color.argb(190, 255, 255, 255))
    }

    private fun keyBackground(opacity: Int, radius: Int) = GradientDrawable().apply {
        val alpha = (opacity * 255 / 100).coerceIn(0, 255)
        setColor(Color.argb(alpha, 242, 247, 255))
        cornerRadius = radius * resources.displayMetrics.density
        setStroke(dp(1), Color.argb(155, 255, 255, 255))
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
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

    private fun stopContinuousDelete() {
        deleting = false
        deleteHandler.removeCallbacks(repeatDelete)
    }

    private fun press(key: String) {
        val connection = currentInputConnection ?: return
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
            "?123" -> { symbolsPage = 1; setInputView(buildKeyboard()) }
            "☺" -> { symbolsPage = if (symbolsPage == 2) 0 else 2; setInputView(buildKeyboard()) }
            "ABC" -> { symbolsPage = 0; setInputView(buildKeyboard()) }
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
