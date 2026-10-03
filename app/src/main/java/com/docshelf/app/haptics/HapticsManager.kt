package com.docshelf.app.haptics

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi

/**
 * Crisp, linear-motor style haptics only.
 *
 * Apps cannot pick a physical motor, so we use the capability check instead: haptics are
 * enabled only on API 30+ when the vibrator supports the CLICK, TICK and LOW_TICK
 * composition primitives (in practice this means a high-quality LRA / X-axis actuator).
 * If they are not supported we play NOTHING — there is deliberately no fallback to
 * one-shot / waveform / legacy vibration or Compose's LocalHapticFeedback.
 */
class HapticsManager(context: Context) {

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }

    /** True when this device can play crisp primitive haptics. */
    val isSupported: Boolean = checkSupport()

    /** Mirrors the in-app "Haptic feedback" switch. */
    @Volatile
    var enabled: Boolean = true

    fun tabSwitch() = play(PRIMITIVE_TICK, 0.5f)
    fun sortToggle() = play(PRIMITIVE_TICK, 0.6f)
    fun cardOpen() = play(PRIMITIVE_CLICK, 0.7f)
    fun refreshThreshold() = play(PRIMITIVE_LOW_TICK, 0.6f)
    fun themeSelect() = play(PRIMITIVE_CLICK, 0.6f)

    private fun checkSupport(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val v = vibrator ?: return false
        return v.hasVibrator() &&
            v.areAllPrimitivesSupported(PRIMITIVE_CLICK, PRIMITIVE_TICK, PRIMITIVE_LOW_TICK)
    }

    private fun play(primitive: Int, scale: Float) {
        if (!enabled || !isSupported || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        playComposition(primitive, scale)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun playComposition(primitive: Int, scale: Float) {
        val v = vibrator ?: return
        val effect = VibrationEffect.startComposition()
            .addPrimitive(primitive, scale)
            .compose()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Touch usage respects the system "touch feedback" setting.
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            v.vibrate(effect)
        }
    }

    private companion object {
        // Compile-time constants; only ever used after the API 30 check above.
        @SuppressLint("InlinedApi")
        const val PRIMITIVE_CLICK = VibrationEffect.Composition.PRIMITIVE_CLICK
        @SuppressLint("InlinedApi")
        const val PRIMITIVE_TICK = VibrationEffect.Composition.PRIMITIVE_TICK
        @SuppressLint("InlinedApi")
        const val PRIMITIVE_LOW_TICK = VibrationEffect.Composition.PRIMITIVE_LOW_TICK
    }
}
