package com.mkasberg.nightstand.system

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import com.mkasberg.nightstand.model.Settings
import com.mkasberg.nightstand.night.DetectorSnapshot
import com.mkasberg.nightstand.night.LuxNightDetector
import java.time.Clock

/**
 * Feeds ambient light readings into a [LuxNightDetector] and reports its snapshot. [snapshot] is null when
 * the device has no light sensor (the clock then follows the schedule). The sensor only reports on change,
 * so the owner must also call [tick] every few seconds to complete a transition whose hold time elapsed.
 *
 * Caveat from the spec: the screen's own glow can keep the reading above the night threshold. Night mode
 * dims the backlight to the minimum, which should remove most of it; tune the thresholds on the device.
 * Main thread only.
 */
class LightSensorMonitor(
    context: Context,
    private val clock: Clock,
    private val onSnapshot: (DetectorSnapshot?) -> Unit,
) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = manager.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val detector = LuxNightDetector()

    val available: Boolean get() = sensor != null

    /** Applies the thresholds and hold time from the settings. */
    fun configure(s: Settings) {
        detector.nightLux = s.nightLux
        detector.dayLux = s.dayLux
        detector.holdSeconds = s.nightHoldSeconds
    }

    fun start() {
        if (sensor == null) {
            onSnapshot(null)
            return
        }
        manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onSnapshot(detector.snapshot())
    }

    fun stop() {
        manager.unregisterListener(this)
    }

    /** Re-evaluates the hold timer without a new reading. */
    fun tick() {
        if (sensor == null) return
        detector.evaluate(clock.instant())
        onSnapshot(detector.snapshot())
    }

    override fun onSensorChanged(event: SensorEvent) {
        val lux = event.values.firstOrNull() ?: return
        val before = detector.state
        detector.onReading(clock.instant(), lux)
        Log.d(TAG, "lux=$lux state=${detector.state}")
        if (before != detector.state) Log.i(TAG, "night detector -> ${detector.state} at lux=$lux")
        onSnapshot(detector.snapshot())
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /** Last lux reading, for the sunrise ramp's auto-brightness estimate. */
    val lastLux: Float? get() = detector.lastLux

    private companion object {
        const val TAG = "LightSensor"
    }
}
