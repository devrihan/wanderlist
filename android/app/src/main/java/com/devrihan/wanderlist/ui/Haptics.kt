package com.devrihan.wanderlist.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** tap / thud / success, like the web app's haptics.ts (Capacitor Haptics). */
object Haptics {
    private var vibrator: Vibrator? = null

    fun init(context: Context) {
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun play(effect: Int, fallbackMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(effect))
            else if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(fallbackMs, amplitude))
            else @Suppress("DEPRECATION") v.vibrate(fallbackMs)
        }
    }

    /** ImpactStyle.Light */
    fun tap() = play(VibrationEffect.EFFECT_TICK, 10, 60)

    /** ImpactStyle.Medium */
    fun thud() = play(VibrationEffect.EFFECT_CLICK, 20, 140)

    /** NotificationType.Success */
    fun success() = play(VibrationEffect.EFFECT_DOUBLE_CLICK, 30, 120)
}
