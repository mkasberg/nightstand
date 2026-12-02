package com.mkasberg.nightstand.brightness

import com.mkasberg.nightstand.night.NightMode

/** Chooses the window `screenBrightness` value. */
object BacklightPolicy {
    /** `WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE`: follow the system (auto-brightness). */
    const val BRIGHTNESS_OVERRIDE_NONE = -1f

    /**
     * - NIGHT: always [MIN_BACKLIGHT], even if a sunrise ramp value is passed (night mode must never be
     *   brighter than the minimum; a ramp the caller still holds while the clock already shows night, e.g.
     *   just after "Night mode now" cancelled a sunrise, is stale);
     * - [sunriseRampValue] (non-null from a sunrise's start until its fade ends);
     * - DAY: [BRIGHTNESS_OVERRIDE_NONE] when the light sensor is available, else [fixedBrightness].
     */
    fun brightness(
        mode: NightMode,
        sensorAvailable: Boolean,
        fixedBrightness: Float,
        sunriseRampValue: Float? = null,
    ): Float = when {
        mode == NightMode.NIGHT -> MIN_BACKLIGHT
        sunriseRampValue != null -> sunriseRampValue.coerceIn(MIN_BACKLIGHT, 1f)
        sensorAvailable -> BRIGHTNESS_OVERRIDE_NONE
        else -> fixedBrightness.coerceIn(MIN_BACKLIGHT, 1f)
    }
}
