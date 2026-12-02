package com.mkasberg.nightstand.brightness

import com.mkasberg.nightstand.night.NightMode

/** Chooses the window `screenBrightness` value. */
object BacklightPolicy {
    /** `WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE`: follow the system (auto-brightness). */
    const val BRIGHTNESS_OVERRIDE_NONE = -1f

    /**
     * - [sunriseRampValue] (non-null from a sunrise's start until its fade ends) wins;
     * - NIGHT: [MIN_BACKLIGHT];
     * - DAY: [BRIGHTNESS_OVERRIDE_NONE] when the light sensor is available, else [fixedBrightness].
     */
    fun brightness(
        mode: NightMode,
        sensorAvailable: Boolean,
        fixedBrightness: Float,
        sunriseRampValue: Float? = null,
    ): Float = when {
        sunriseRampValue != null -> sunriseRampValue.coerceIn(MIN_BACKLIGHT, 1f)
        mode == NightMode.NIGHT -> MIN_BACKLIGHT
        sensorAvailable -> BRIGHTNESS_OVERRIDE_NONE
        else -> fixedBrightness.coerceIn(MIN_BACKLIGHT, 1f)
    }
}
