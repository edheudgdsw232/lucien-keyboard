package com.lucien.keyboard

import android.content.Context

object Prefs {
    private const val FILE = "keyboard_settings"

    fun get(c: Context, k: String, d: Int) =
        c.getSharedPreferences(FILE, 0).getInt(k, d)

    fun set(c: Context, k: String, v: Int) {
        c.getSharedPreferences(FILE, 0).edit().putInt(k, v).apply()
    }

    fun mode(c: Context) =
        c.getSharedPreferences(FILE, 0).getString("mode", "full") ?: "full"

    fun setMode(c: Context, v: String) {
        c.getSharedPreferences(FILE, 0).edit().putString("mode", v).apply()
    }

    fun isFloating(c: Context) =
        c.getSharedPreferences(FILE, 0).getBoolean("floating_mode_v14", true)

    fun setFloating(c: Context, enabled: Boolean) {
        c.getSharedPreferences(FILE, 0).edit().putBoolean("floating_mode_v14", enabled).apply()
    }

    fun language(c: Context) =
        c.getSharedPreferences(FILE, 0).getString("language", "en") ?: "en"

    fun setLanguage(c: Context, value: String) {
        c.getSharedPreferences(FILE, 0).edit().putString("language", value).apply()
    }

    fun predictionsEnabled(c: Context) =
        c.getSharedPreferences(FILE, 0).getBoolean("predictions_enabled", true)

    fun setPredictionsEnabled(c: Context, enabled: Boolean) {
        c.getSharedPreferences(FILE, 0).edit().putBoolean("predictions_enabled", enabled).apply()
    }

    fun hapticsEnabled(c: Context) =
        c.getSharedPreferences(FILE, 0).getBoolean("haptics_enabled", true)

    fun setHapticsEnabled(c: Context, enabled: Boolean) {
        c.getSharedPreferences(FILE, 0).edit().putBoolean("haptics_enabled", enabled).apply()
    }

    fun hapticIntensity(c: Context) = get(c, "haptic_intensity", 55)
    fun hapticDuration(c: Context) = get(c, "haptic_duration", 18)
    fun hapticStyle(c: Context) =
        c.getSharedPreferences(FILE, 0).getString("haptic_style", "soft") ?: "soft"

    fun setHapticStyle(c: Context, style: String) {
        c.getSharedPreferences(FILE, 0).edit().putString("haptic_style", style).apply()
    }
}
