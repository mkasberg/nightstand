package com.mkasberg.nightstand.ui

import com.mkasberg.nightstand.testing.echoShow5Paparazzi
import com.mkasberg.nightstand.ui.clock.ClockPlaceholderScreen
import com.mkasberg.nightstand.ui.theme.NightstandTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ClockPlaceholderScreenshotTest {
    @get:Rule
    val paparazzi = echoShow5Paparazzi()

    @Test
    fun placeholder() {
        val clock = Clock.fixed(Instant.parse("2026-11-24T06:45:00Z"), ZoneOffset.UTC)
        paparazzi.snapshot {
            NightstandTheme { ClockPlaceholderScreen(clock = clock) }
        }
    }

    @Test
    fun deviceIsEchoShow5() {
        val m = paparazzi.context.resources.displayMetrics
        assertThat(m.widthPixels).isEqualTo(960)
        assertThat(m.heightPixels).isEqualTo(480)
        assertThat(m.densityDpi).isEqualTo(195)
    }
}
