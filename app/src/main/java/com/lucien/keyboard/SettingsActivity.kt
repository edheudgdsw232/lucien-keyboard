package com.lucien.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import android.widget.*

class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(26), dp(22), dp(28))
            setBackgroundColor(Color.rgb(241, 246, 253))
        }
        content.addView(TextView(this).apply {
            text = "Lucien Keyboard"
            textSize = 29f
            setTextColor(Color.rgb(25, 42, 65))
        })
        content.addView(TextView(this).apply {
            text = "LIQUID GLASS · OnePlus Ace 6T · Version 0.11.0"
            textSize = 13f
            setTextColor(Color.rgb(83, 105, 130))
            setPadding(0, dp(4), 0, dp(18))
        })

        actionButton(content, "启用输入法") {
            startActivity(Intent("android.settings.INPUT_METHOD_SETTINGS"))
        }
        actionButton(content, "选择 Lucien Keyboard") {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }

        section(content, "外观与尺寸")
        slider(content, "玻璃背景透明度", "panel_opacity", 25, 95, 48, "%")
        slider(content, "背景模糊强度（固定键盘）", "blur_radius", 0, 80, 48, " dp")
        slider(content, "按键不透明度", "key_opacity", 35, 100, 62, "%")
        slider(content, "按键圆角", "key_radius", 8, 24, 15, " dp")
        slider(content, "键盘宽度", "width", 60, 100, 100, "%")
        slider(content, "键盘高度", "height", 75, 125, 95, "%")

        section(content, "键盘模式")
        val floatingSwitch = Switch(this).apply {
            text = "启用悬浮键盘（键盘顶部也可快速切换）"
            isChecked = Prefs.isFloating(this@SettingsActivity)
            setOnCheckedChangeListener { _, checked ->
                Prefs.setFloating(this@SettingsActivity, checked)
            }
        }
        content.addView(floatingSwitch)

        val modes = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        listOf("full" to "全宽", "left" to "左手", "right" to "右手").forEach { (value, label) ->
            val radio = RadioButton(this).apply {
                text = label
                isChecked = Prefs.mode(this@SettingsActivity) == value
            }
            modes.addView(radio)
            radio.setOnClickListener { Prefs.setMode(this@SettingsActivity, value) }
        }
        content.addView(modes)

        section(content, "输入语言")
        val languageModes = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        listOf("en" to "English · 英语", "fr" to "Français · 法语", "zh" to "简体中文 · 拼音 26 键").forEach { (value, label) ->
            val radio = RadioButton(this).apply {
                text = label
                isChecked = Prefs.language(this@SettingsActivity) == value
            }
            languageModes.addView(radio)
            radio.setOnClickListener {
                Prefs.setLanguage(this@SettingsActivity, value)
                Toast.makeText(this@SettingsActivity, "语言已切换，请重新调出键盘", Toast.LENGTH_SHORT).show()
            }
        }
        content.addView(languageModes)

        section(content, "智能词语预测")
        val predictionSwitch = Switch(this).apply {
            text = "显示智能候选词（英语／法语）"
            isChecked = Prefs.predictionsEnabled(this@SettingsActivity)
            setOnCheckedChangeListener { _, checked ->
                Prefs.setPredictionsEnabled(this@SettingsActivity, checked)
            }
        }
        content.addView(predictionSwitch)
        content.addView(TextView(this).apply {
            text = "个人词频仅保存在本机应用私有存储中。输入英语或法语单词后按空格或标点，键盘会学习该词；输入字母后才显示匹配候选。拼音模式使用本地拼音词库。不会上传你的输入内容。"
            textSize = 13f
            setTextColor(Color.rgb(90, 105, 122))
            setPadding(0, dp(5), 0, dp(8))
        })

        section(content, "触觉反馈")
        val hapticsSwitch = Switch(this).apply {
            text = "开启按键震动"
            isChecked = Prefs.hapticsEnabled(this@SettingsActivity)
            setOnCheckedChangeListener { _, checked ->
                Prefs.setHapticsEnabled(this@SettingsActivity, checked)
            }
        }
        content.addView(hapticsSwitch)
        slider(content, "震动强度", "haptic_intensity", 0, 100, 55, "%")
        slider(content, "震动时长", "haptic_duration", 5, 60, 18, " ms")

        content.addView(TextView(this).apply {
            text = "反馈手感"
            textSize = 15f
            setTextColor(Color.rgb(50, 68, 88))
            setPadding(0, dp(10), 0, dp(4))
        })
        val styles = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        listOf("soft" to "轻柔细腻", "standard" to "标准反馈", "crisp" to "清脆明显").forEach { (value, label) ->
            val radio = RadioButton(this).apply {
                text = label
                isChecked = Prefs.hapticStyle(this@SettingsActivity) == value
            }
            styles.addView(radio)
            radio.setOnClickListener { Prefs.setHapticStyle(this@SettingsActivity, value) }
        }
        content.addView(styles)

        actionButton(content, "测试震动") {
            if (!Prefs.hapticsEnabled(this)) {
                Toast.makeText(this, "请先开启按键震动", Toast.LENGTH_SHORT).show()
            } else if (Prefs.hapticIntensity(this) <= 0) {
                Toast.makeText(this, "请将震动强度调高", Toast.LENGTH_SHORT).show()
            } else {
                Haptics.perform(this)
            }
        }

        content.addView(TextView(this).apply {
            text = "悬浮模式可在此处开启或关闭；悬浮状态下拖动顶部把手移动，双指在把手区域缩放。固定与悬浮模式共用同一玻璃面板。语言切换：短按空格正常输入空格，长按空格选择 English、Français 或简体中文拼音。中文拼音候选支持左右滑动。不同 Android 厂商对输入法窗口的定位和缩放有系统限制，最终以 Ace 6T 真机测试为准。修改尺寸后重新调出键盘即可应用。"
            textSize = 13f
            setTextColor(Color.rgb(90, 105, 122))
            setPadding(0, dp(18), 0, dp(12))
        })
        setContentView(ScrollView(this).apply { addView(content) })
    }

    private fun section(root: LinearLayout, title: String) {
        root.addView(TextView(this).apply {
            text = title
            textSize = 19f
            setTextColor(Color.rgb(25, 55, 88))
            setPadding(0, 22, 0, 6)
        })
    }

    private fun actionButton(root: LinearLayout, label: String, action: () -> Unit) {
        root.addView(Button(this).apply {
            text = label
            setOnClickListener { action() }
        })
    }

    private fun slider(root: LinearLayout, title: String, key: String, min: Int, max: Int, default: Int, suffix: String) {
        val heading = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.rgb(50, 68, 88))
        }
        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = Prefs.get(this@SettingsActivity, key, default).coerceIn(min, max) - min
        }
        fun updateLabel(value: Int) { heading.text = "$title：$value$suffix" }
        updateLabel(seek.progress + min)
        root.addView(heading)
        root.addView(seek)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = progress + min
                updateLabel(value)
                Prefs.set(this@SettingsActivity, key, value)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
    }
}
