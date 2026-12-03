package com.docshelf.app.haptics

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi

/** Which crisp mechanism this device gives us. */
enum class HapticsSource {
    /** Composition primitives (e.g. Pixel). */
    Primitives,

    /** Hardware-tuned predefined TICK/CLICK effects (e.g. Xiaomi/HyperOS, realme). */
    TunedEffects,

    /** Some cues use primitives, others tuned effects. */
    Mixed,

    /** No crisp effects on this phone: a very short, light vibration instead. */
    Vibration,

    /** Nothing crisp is available — haptics stay silent. */
    None,
}

/**
 * Crisp, linear-motor style haptics only.
 *
 * Apps cannot pick a physical motor, so each cue uses the best crisp mechanism the vibrator
 * HAL reports, in this order:
 *  1. its composition primitive (API 30+), if the HAL supports that primitive;
 *  2. a close primitive substitute (LOW_TICK → soft TICK);
 *  3. the predefined TICK/CLICK effect (API 30+), but ONLY when the HAL reports it as
 *     explicitly supported (VIBRATION_EFFECT_SUPPORT_YES), i.e. a waveform tuned by the
 *     manufacturer for its motor — never the framework's generic fallback.
 * If none applies, the cue plays NOTHING. There is deliberately no use of one-shot /
 * waveform / amplitude effects, legacy vibrate(), or Compose's LocalHapticFeedback.
 */
class HapticsManager(context: Context) {

    private enum class Cue(
        val primitive: Int,
        val scale: Float,
        val substitute: Int?,
        val substituteScale: Float,
        val predefined: Int,
    ) {
        TabSwitch(PRIMITIVE_TICK, 0.5f, null, 0f, EFFECT_TICK),
        SortToggle(PRIMITIVE_TICK, 0.6f, null, 0f, EFFECT_TICK),
        CardOpen(PRIMITIVE_CLICK, 0.7f, null, 0f, EFFECT_CLICK),
        RefreshThreshold(PRIMITIVE_LOW_TICK, 0.6f, PRIMITIVE_TICK, 0.35f, EFFECT_TICK),
        ThemeSelect(PRIMITIVE_CLICK, 0.6f, null, 0f, EFFECT_CLICK),
        LongPress(PRIMITIVE_CLICK, 0.9f, null, 0f, EFFECT_HEAVY_CLICK),
        MenuAction(PRIMITIVE_TICK, 0.7f, null, 0f, EFFECT_TICK),
        Confirm(PRIMITIVE_CLICK, 1f, null, 0f, EFFECT_HEAVY_CLICK),
        LightTap(PRIMITIVE_TICK, 0.35f, null, 0f, EFFECT_TICK),
    }

    private enum class Kind { Primitive, Predefined, Fallback }

    private class Resolved(val effect: VibrationEffect, val kind: Kind)

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Vibrator::class.java)
        }

    /**
     * Compatible haptics (Settings): for phones like realme that answer "unknown" when asked about
     * their tuned tick/click effects, or that mute touch-usage vibrations. Plays the same crisp
     * predefined TICK/CLICK effects anyway, as ordinary vibrations. Still never one-shot/waveform.
     */
    @Volatile
    var compatible: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            effects = Cue.entries.associateWith(::resolve)
        }

    /** The effect to play for each cue, or null when the device has nothing crisp for it. */
    @Volatile
    private var effects: Map<Cue, Resolved?> = Cue.entries.associateWith(::resolve)

    val source: HapticsSource get() = effects.values.filterNotNull().map { it.kind }.toSet().let { kinds ->
        when {
            kinds.isEmpty() -> HapticsSource.None
            kinds == setOf(Kind.Fallback) -> HapticsSource.Vibration
            kinds.size > 1 -> HapticsSource.Mixed
            Kind.Primitive in kinds -> HapticsSource.Primitives
            else -> HapticsSource.TunedEffects
        }
    }

    /** True when this device can play crisp haptics. */
    val isSupported: Boolean get() = source != HapticsSource.None

    /** Mirrors the in-app "Haptic feedback" switch. */
    @Volatile
    var enabled: Boolean = true

    fun tabSwitch() = play(Cue.TabSwitch)
    fun sortToggle() = play(Cue.SortToggle)
    fun cardOpen() = play(Cue.CardOpen)
    fun refreshThreshold() = play(Cue.RefreshThreshold)
    fun themeSelect() = play(Cue.ThemeSelect)

    /** Very light tick (each tap on the name in About). */
    fun lightTap() = play(Cue.LightTap)

    /**
     * Easter-egg "ta-da": three rising ticks, then a strong click.
     * Primitives when the phone has them (one composed effect), otherwise the same rhythm with the
     * phone's own tuned TICK / CLICK / HEAVY_CLICK effects. Still no one-shot or waveform buzz.
     */
    fun celebrate() {
        if (!enabled) return
        val v = vibrator ?: return
        celebration?.let { return vibrate(v, it) }
        celebrationSteps?.forEach { (delayMs, effect) ->
            if (delayMs == 0L) vibrate(v, effect) else mainHandler.postDelayed({ if (enabled) vibrate(v, effect) }, delayMs)
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    private val celebration: VibrationEffect? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) composedCelebration() else null

    private val celebrationSteps: List<Pair<Long, VibrationEffect>>? =
        if (celebration == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) tunedCelebration() else null

    @RequiresApi(Build.VERSION_CODES.R)
    private fun composedCelebration(): VibrationEffect? {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return null
        if (!v.areAllPrimitivesSupported(PRIMITIVE_TICK, PRIMITIVE_CLICK)) return null
        return VibrationEffect.startComposition()
            .addPrimitive(PRIMITIVE_TICK, 0.4f)
            .addPrimitive(PRIMITIVE_TICK, 0.6f, 60)
            .addPrimitive(PRIMITIVE_TICK, 0.8f, 60)
            .addPrimitive(PRIMITIVE_CLICK, 1f, 90)
            .compose()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun tunedCelebration(): List<Pair<Long, VibrationEffect>>? {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return null
        val tick = tunedEffect(v, EFFECT_TICK) ?: return null
        val click = tunedEffect(v, EFFECT_CLICK) ?: tick
        val heavy = tunedEffect(v, EFFECT_HEAVY_CLICK) ?: click
        return listOf(0L to tick, 90L to tick, 180L to click, 330L to heavy)
    }

    /**
     * Shake → action: a crisp double knock (strong click, then a lighter one), clearly different
     * from taps. Primitives when available, else the phone's tuned HEAVY_CLICK + CLICK.
     */
    fun shake() {
        if (!enabled) return
        val v = vibrator ?: return
        shakeComposed?.let { return vibrate(v, it) }
        shakeSteps?.forEach { (delayMs, effect) ->
            if (delayMs == 0L) vibrate(v, effect) else mainHandler.postDelayed({ if (enabled) vibrate(v, effect) }, delayMs)
        }
    }

    private val shakeComposed: VibrationEffect? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) composedShake() else null

    private val shakeSteps: List<Pair<Long, VibrationEffect>>? =
        if (shakeComposed == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) tunedShake() else null

    @RequiresApi(Build.VERSION_CODES.R)
    private fun composedShake(): VibrationEffect? {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return null
        if (!v.areAllPrimitivesSupported(PRIMITIVE_CLICK)) return null
        return VibrationEffect.startComposition()
            .addPrimitive(PRIMITIVE_CLICK, 1f)
            .addPrimitive(PRIMITIVE_CLICK, 0.7f, 70)
            .compose()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun tunedShake(): List<Pair<Long, VibrationEffect>>? {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return null
        val click = tunedEffect(v, EFFECT_CLICK) ?: return null
        val heavy = tunedEffect(v, EFFECT_HEAVY_CLICK) ?: click
        return listOf(0L to heavy, 110L to click)
    }

    /** Press-and-hold opened a menu (document actions, tab drag). */
    fun longPress() = play(Cue.LongPress)

    /** A menu item, dialog button or switch was tapped. */
    fun menuAction() = play(Cue.MenuAction)

    /** A real change was confirmed (rename, delete, create folder). */
    fun confirm() = play(Cue.Confirm)

    private fun resolve(cue: Cue): Resolved? {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            primitiveEffect(v, cue.primitive, cue.scale)?.let { return Resolved(it, Kind.Primitive) }
            cue.substitute?.let { sub ->
                primitiveEffect(v, sub, cue.substituteScale)?.let { return Resolved(it, Kind.Primitive) }
            }
        }
        // areEffectsSupported() is API 30+, so Android 10 stays silent rather than guess.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tunedEffect(v, cue.predefined)?.let { return Resolved(it, Kind.Predefined) }
        }
        // Last resort (user-approved in 3.6): phones with no crisp effects at all (or that don't
        // confirm them, like realme) get a very short, light vibration instead of nothing.
        return Resolved(fallbackEffect(v, cue), Kind.Fallback)

    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun primitiveEffect(v: Vibrator, primitive: Int, scale: Float): VibrationEffect? {
        if (!v.areAllPrimitivesSupported(primitive)) return null
        return VibrationEffect.startComposition().addPrimitive(primitive, scale).compose()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun tunedEffect(v: Vibrator, effectId: Int): VibrationEffect? {
        val support = v.areEffectsSupported(effectId).firstOrNull()
        if (support != Vibrator.VIBRATION_EFFECT_SUPPORT_YES) return null
        return VibrationEffect.createPredefined(effectId)
    }

    /** 12 ms for ticks, 20 ms for clicks; gentle strength where the motor allows it. */
    private fun fallbackEffect(v: Vibrator, cue: Cue): VibrationEffect {
        val strong = cue.predefined == EFFECT_HEAVY_CLICK || cue.predefined == EFFECT_CLICK
        val ms = if (strong) 20L else 12L
        val amplitude = if (v.hasAmplitudeControl()) (if (strong) 140 else 80) else VibrationEffect.DEFAULT_AMPLITUDE
        return VibrationEffect.createOneShot(ms, amplitude)
    }

    private fun play(cue: Cue) {
        if (!enabled) return
        val resolved = effects[cue] ?: return
        val v = vibrator ?: return
        if (resolved.kind == Kind.Fallback) v.vibrate(resolved.effect) else vibrate(v, resolved.effect)
    }

    private fun vibrate(v: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !compatible) {
            // Touch usage respects the system "touch feedback" setting.
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            v.vibrate(effect)
        }
    }

    private companion object {
        // Compile-time constants; only ever used after the matching API checks above.
        @SuppressLint("InlinedApi")
        const val PRIMITIVE_CLICK = VibrationEffect.Composition.PRIMITIVE_CLICK
        @SuppressLint("InlinedApi")
        const val PRIMITIVE_TICK = VibrationEffect.Composition.PRIMITIVE_TICK
        @SuppressLint("InlinedApi")
        const val PRIMITIVE_LOW_TICK = VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        @SuppressLint("InlinedApi")
        const val EFFECT_TICK = VibrationEffect.EFFECT_TICK
        @SuppressLint("InlinedApi")
        const val EFFECT_CLICK = VibrationEffect.EFFECT_CLICK
        @SuppressLint("InlinedApi")
        const val EFFECT_HEAVY_CLICK = VibrationEffect.EFFECT_HEAVY_CLICK
    }
}
