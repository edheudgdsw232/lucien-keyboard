package com.lucien.keyboard

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object Haptics {
    fun perform(context: Context) {
        if (!Prefs.hapticsEnabled(context)) return

        val intensity = Prefs.hapticIntensity(context).coerceIn(0, 100)
        if (intensity <= 0) return

        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE)
                ?.let { (it as VibratorManager).defaultVibrator }
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        if (!vibrator.hasVibrator()) return

        val baseDuration = Prefs.hapticDuration(context).coerceIn(5, 60)
        val style = Prefs.hapticStyle(context)
        val duration = when (style) {
            "standard" -> (baseDuration * 1.15f).toLong()
            "crisp" -> (baseDuration * 0.75f).toLong()
            else -> (baseDuration * 0.85f).toLong()
        }.coerceIn(5L, 70L)

        val styleMultiplier = when (style) {
            "soft" -> 0.62f
            "crisp" -> 1.0f
            else -> 0.82f
        }
        val amplitude = (intensity * 2.55f * styleMultiplier).toInt().coerceIn(1, 255)
        vibrator.vibrate(VibrationEffect.createOneShot(duration, amplitude))
    }
}
