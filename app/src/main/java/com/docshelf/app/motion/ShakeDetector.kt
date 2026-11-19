package com.docshelf.app.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.sqrt

/**
 * Detects a deliberate shake: two strong jolts (> 2.5 g) within 0.6 s, then a 1.5 s pause
 * before the next shake can count. Uses the accelerometer at the low "UI" rate and is only
 * registered while needed (see [ShakeEffect]), so it costs almost no battery.
 */
class ShakeDetector(context: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val accelerometer: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var firstJolt = 0L
    private var lastJolt = 0L
    private var lastShake = 0L

    val isAvailable: Boolean get() = accelerometer != null

    fun start() {
        accelerometer?.let { sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stop() {
        sensors?.unregisterListener(this)
        firstJolt = 0L
    }

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
        if (g < THRESHOLD_G) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastShake < COOLDOWN_MS || now - lastJolt < MIN_GAP_MS) return
        lastJolt = now
        if (firstJolt == 0L || now - firstJolt > WINDOW_MS) {
            firstJolt = now
        } else {
            firstJolt = 0L
            lastShake = now
            onShake()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val THRESHOLD_G = 2.5f
        const val MIN_GAP_MS = 120L
        const val WINDOW_MS = 600L
        const val COOLDOWN_MS = 1_500L
    }
}

/** Listens for shakes only while [enabled] and the screen is resumed (in front). */
@Composable
fun ShakeEffect(enabled: Boolean, onShake: () -> Unit) {
    val context = LocalContext.current
    val currentOnShake by rememberUpdatedState(onShake)
    val detector = remember { ShakeDetector(context.applicationContext) { currentOnShake() } }
    LifecycleResumeEffect(enabled) {
        if (enabled) detector.start()
        onPauseOrDispose { detector.stop() }
    }
}
