package com.mkasberg.nightstand.brightness

import com.mkasberg.nightstand.night.NightMode
import java.time.Instant

/** The window `screenBrightness` for the current screen. */
object WindowBrightness {
    /**
     * @param onClockScreen the clock (with its quick menu) is showing. Night mode and the sunrise ramp only
     *   dim the clock; the settings screens use the normal day brightness.
     * @param ringing the ringing screen is showing. A sound alarm's sunrise keeps it at full brightness.
     * @param autoEstimate what system auto-brightness would pick (0..1), where the sunrise's fade ends; null if unknown.
     */
    fun value(
        onClockScreen: Boolean,
        night: Boolean,
        sensorAvailable: Boolean,
        fixedBrightness: Float,
        ramp: SunriseRamp?,
        now: Instant,
        autoEstimate: Float?,
        ringing: Boolean = false,
    ): Float {
        val rampValue = ramp?.takeIf { (onClockScreen || ringing) && !it.isFinished(now) }
            ?.backlight(now, SunriseRamp.handbackTarget(autoEstimate, fixedBrightness))
        val mode = if (onClockScreen && night) NightMode.NIGHT else NightMode.DAY
        return BacklightPolicy.brightness(mode, sensorAvailable, fixedBrightness, rampValue)
    }
}
