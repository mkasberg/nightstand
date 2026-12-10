package com.mkasberg.nightstand.night

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class LightSwitchTest {
    private val t0 = Instant.parse("2026-12-10T05:00:00Z")
    private fun s(seconds: Long): Instant = t0.plusSeconds(seconds)

    @Test fun twelveOrMoreIsDayAtOnce() {
        val sw = LightSwitch()
        assertThat(sw.onReading(11f, t0)).isNull()
        assertThat(sw.onReading(12f, t0)).isEqualTo(NightMode.DAY)
        assertThat(sw.onReading(150f, t0)).isEqualTo(NightMode.DAY)
    }

    @Test fun threeOrLessIsNightAfterTenSeconds() {
        val sw = LightSwitch()
        assertThat(sw.onReading(3f, t0)).isNull()
        assertThat(sw.nightDueAt()).isEqualTo(s(10))
        // Flicker inside the dark range keeps the original start.
        sw.onReading(0f, s(4))
        sw.onReading(2f, s(8))
        assertThat(sw.nightDue(s(9))).isFalse()
        assertThat(sw.nightDue(s(10))).isTrue()
    }

    @Test fun aReadingAboveThreeRestartsTheHold() {
        val sw = LightSwitch()
        sw.onReading(2f, t0)
        sw.onReading(4f, s(5)) // dead band: the dip is over
        assertThat(sw.nightDueAt()).isNull()
        assertThat(sw.nightDue(s(20))).isFalse()
        sw.onReading(1f, s(20))
        assertThat(sw.nightDueAt()).isEqualTo(s(30))
    }

    @Test fun brightReadingCancelsTheHold() {
        val sw = LightSwitch()
        sw.onReading(0f, t0)
        assertThat(sw.onReading(20f, s(3))).isEqualTo(NightMode.DAY)
        assertThat(sw.nightDueAt()).isNull()
    }

    @Test fun deadBandNeverSwitches() {
        val sw = LightSwitch()
        listOf(4f, 8f, 11f).forEach { assertThat(sw.onReading(it, t0)).isNull() }
        assertThat(sw.nightDueAt()).isNull()
    }
}
