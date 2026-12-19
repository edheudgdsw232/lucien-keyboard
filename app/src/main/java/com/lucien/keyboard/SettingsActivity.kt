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
            textSize = 28f
            setTextColor(Color.rgb(25, 42, 65))
        })
        content.addView(TextView(this).apply {
            text = "LIQUID GLASS · OnePlus Ace 6T · Version 0.7.0"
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
        slider(content, "玻璃背景透明度", "panel_opacity", 45, 95, 62, "%")
        slider(content, "按键不透明度", "key_opacity", 78, 100, 94, "%")
        slider(content, "按键圆角", "key_radius", 8, 20, 13, " dp")
        slider(content, "键盘宽度", "width", 60, 100, 100, "%")
        slider(content, "键盘高度", "height", 75, 125, 95, "%")

        slider(content, "背景模糊强度", "blur_radius", 0, 60, 38, " dp")\n\n        section(content, "键盘布局")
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

        section(content, "触觉反馈")
        val hapticsSwitch = Switch(this).apply {
            text = "开启按键震动"
            textSize = 16f
            isChecked = Prefs.hapticsEnabled(this@SettingsActivity)
            setOnCheckedChangeListener { _, checked ->
                Prefs.setHapticsEnabled(this@SettingsActivity, checked)
            }
        }
        content.addView(hapticsSwitch)

        slider(content, "震动强度", "haptic_intensity", 0, 100, 55, "%")
        slider(content, "震动时长", "haptic_duration", 5, 60, 18, " ms")

        val styleLabel = TextView(this).apply {
            text = "反馈手感"
            textSize = 15f
            setTextColor(Color.rgb(50, 68, 88))
            setPadding(0, dp(10), 0, dp(4))
        }
        content.addView(styleLabel)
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
            text = "提示：震动效果受手机马达和系统设置影响。部分设备不支持精细的振幅控制，但仍可提供基础震动。设置会自动保存。调整后返回聊天页面，重新调出键盘即可应用最新尺寸；高度调节范围已扩大。\n\n当前版本仍提供基础英文 QWERTY 输入；中文拼音、候选词和完整符号层尚未实现。"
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
