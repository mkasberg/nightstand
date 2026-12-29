package com.mkasberg.nightstand.system

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import java.util.Locale

/**
 * Listens to the ambient light sensor while started, for the event log only: night mode does not follow
 * it (yet). The sensor reports on change; each reading goes to [onLux], and [sample] summarizes the
 * readings since the previous sample. Main thread only.
 */
class LightSensorMonitor(context: Context, private val onLux: (Float) -> Unit = {}) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = manager.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val window = LuxWindow()

    val available: Boolean get() = sensor != null

    fun start() {
        sensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() {
        manager.unregisterListener(this)
    }

    /** Readings since the previous call (or start), then starts a new window. */
    fun sample(): LuxSample = window.sample()

    override fun onSensorChanged(event: SensorEvent) {
        val lux = event.values.firstOrNull() ?: return
        window.add(lux)
        onLux(lux)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

/** Summary of the light readings over one logging window; [last] carries over from earlier windows. */
data class LuxSample(val last: Float?, val min: Float?, val max: Float?, val readings: Int) {
    override fun toString(): String =
        "lux=${last.fmt()} min=${min.fmt()} max=${max.fmt()} readings=$readings"

    private fun Float?.fmt() = this?.let { String.format(Locale.ROOT, "%.0f", it) } ?: "-"
}

/** Accumulates readings for [LuxSample]. Not thread-safe. */
class LuxWindow {
    var last: Float? = null
        private set
    private var min: Float? = null
    private var max: Float? = null
    private var count = 0

    fun add(lux: Float) {
        last = lux
        min = min?.coerceAtMost(lux) ?: lux
        max = max?.coerceAtLeast(lux) ?: lux
        count++
    }

    /** The window so far; an on-change sensor with no new readings still reports [last]. */
    fun sample(): LuxSample {
        val s = LuxSample(last, min ?: last, max ?: last, count)
        min = null
        max = null
        count = 0
        return s
    }
}
