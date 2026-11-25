package com.mkasberg.nightstand.night

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class LuxNightDetectorTest {
    private val t0 = Instant.parse("2026-11-24T04:00:00Z")
    private fun s(n: Long) = t0.plusSeconds(n)

    @Test fun startsDay() { assertThat(LuxNightDetector().state).isEqualTo(NightMode.DAY) }

    @Test fun goesNightOnlyAfterHold() {
        val d = LuxNightDetector()
        assertThat(d.onReading(s(0), 10f)).isEqualTo(NightMode.DAY)
        assertThat(d.evaluate(s(29))).isEqualTo(NightMode.DAY)
        assertThat(d.evaluate(s(30))).isEqualTo(NightMode.NIGHT)
        assertThat(d.lastNightStartAt).isEqualTo(s(30))
    }

    @Test fun repeatedReadingsBelowThresholdCountFromFirst() {
        val d = LuxNightDetector()
        d.onReading(s(0), 10f); d.onReading(s(10), 12f)
        assertThat(d.onReading(s(30), 11f)).isEqualTo(NightMode.NIGHT)
    }

    @Test fun deadBandReadingCancelsPending() {
        val d = LuxNightDetector()
        d.onReading(s(0), 10f)
        d.onReading(s(20), 50f) // between thresholds
        assertThat(d.evaluate(s(31))).isEqualTo(NightMode.DAY)
        d.onReading(s(40), 10f)
        assertThat(d.evaluate(s(69))).isEqualTo(NightMode.DAY)
        assertThat(d.evaluate(s(70))).isEqualTo(NightMode.NIGHT)
    }

    @Test fun quickLightFlashDoesNotFlipWhenAlreadyNight() {
        val d = LuxNightDetector(initial = NightMode.NIGHT)
        d.onReading(s(0), 200f)
        d.onReading(s(10), 15f) // back to dark before hold
        assertThat(d.evaluate(s(60))).isEqualTo(NightMode.NIGHT)
        assertThat(d.lastDayStartAt).isNull()
    }

    @Test fun goesDayAfterHoldAboveDayThreshold() {
        val d = LuxNightDetector(initial = NightMode.NIGHT)
        d.onReading(s(0), 200f)
        assertThat(d.evaluate(s(29))).isEqualTo(NightMode.NIGHT)
        assertThat(d.evaluate(s(30))).isEqualTo(NightMode.DAY)
        assertThat(d.lastDayStartAt).isEqualTo(s(30))
    }

    @Test fun nightToDayNeedsStrictlyAboveDayLuxAndDeadBandDoesNotCount() {
        val d = LuxNightDetector(initial = NightMode.NIGHT)
        d.onReading(s(0), 80f) // exactly dayLux: not above
        assertThat(d.evaluate(s(100))).isEqualTo(NightMode.NIGHT)
        d.onReading(s(100), 60f)
        assertThat(d.evaluate(s(200))).isEqualTo(NightMode.NIGHT)
    }

    @Test fun exactlyAtNightThresholdIsNotBelow() {
        val d = LuxNightDetector()
        d.onReading(s(0), 30f)
        assertThat(d.evaluate(s(100))).isEqualTo(NightMode.DAY)
    }

    @Test fun onChangeSensorTransitionCompletesViaTimerTick() {
        val d = LuxNightDetector()
        d.onReading(s(0), 10f) // sensor never reports again
        assertThat(d.evaluate(s(15))).isEqualTo(NightMode.DAY)
        assertThat(d.evaluate(s(31))).isEqualTo(NightMode.NIGHT)
    }

    @Test fun customThresholdsAndHold() {
        val d = LuxNightDetector(nightLux = 5f, dayLux = 20f, holdSeconds = 5)
        d.onReading(s(0), 10f)
        assertThat(d.evaluate(s(100))).isEqualTo(NightMode.DAY)
        d.onReading(s(100), 3f)
        assertThat(d.evaluate(s(105))).isEqualTo(NightMode.NIGHT)
    }

    @Test fun noReadingsNeverTransitions() {
        val d = LuxNightDetector()
        assertThat(d.evaluate(s(1000))).isEqualTo(NightMode.DAY)
    }

    @Test fun pendingResetsAfterTransition() {
        val d = LuxNightDetector()
        d.onReading(s(0), 10f); d.evaluate(s(30))
        assertThat(d.state).isEqualTo(NightMode.NIGHT)
        d.onReading(s(31), 10f)
        assertThat(d.evaluate(s(500))).isEqualTo(NightMode.NIGHT)
        assertThat(d.lastDayStartAt).isNull()
    }

    @Test fun snapshotReflectsState() {
        val d = LuxNightDetector()
        d.onReading(s(0), 1f); d.evaluate(s(30))
        assertThat(d.snapshot()).isEqualTo(DetectorSnapshot(NightMode.NIGHT, s(30), null))
        assertThat(d.lastLux).isEqualTo(1f)
    }
}
