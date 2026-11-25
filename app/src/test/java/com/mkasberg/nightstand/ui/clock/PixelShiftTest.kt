package com.mkasberg.nightstand.ui.clock

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import kotlin.math.abs

class PixelShiftTest {
    private val start = Instant.parse("2026-11-24T23:00:00Z")
    private fun minute(n: Long) = start.plusSeconds(60 * n)

    @Test fun triangleWalksOneStepAtATimeBetweenTheLimits() {
        assertThat((0L..8L).map { PixelShift.triangle(it, 2) }).containsExactly(-2, -1, 0, 1, 2, 1, 0, -1, -2).inOrder()
        assertThat(PixelShift.triangle(-1, 2)).isEqualTo(-1)
        assertThat(PixelShift.triangle(123, 0)).isEqualTo(0)
    }

    @Test fun constantWithinAMinute() {
        val a = PixelShift.offset(start, PixelShift.NIGHT)
        assertThat(PixelShift.offset(start.plusSeconds(59), PixelShift.NIGHT)).isEqualTo(a)
        assertThat(PixelShift.offset(start.plusSeconds(60), PixelShift.NIGHT)).isNotEqualTo(a)
    }

    @Test fun movesAtMostOnePixelPerAxisPerMinuteAndStaysInRange() {
        for (range in listOf(PixelShift.NIGHT, PixelShift.DAY)) {
            var prev = PixelShift.offset(minute(0), range)
            for (n in 1L..2_000L) {
                val d = PixelShift.offset(minute(n), range)
                assertThat(abs(d.x - prev.x)).isAtMost(1)
                assertThat(abs(d.y - prev.y)).isAtMost(1)
                assertThat(abs(d.x)).isAtMost(range.maxX)
                assertThat(abs(d.y)).isAtMost(range.maxY)
                prev = d
            }
        }
    }

    @Test fun overANightTheTextVisitsManyPositions() {
        // Eight hours of night: the colon must not sit on a handful of pixels.
        val seen = (0L until 8 * 60L).map { PixelShift.offset(minute(it), PixelShift.NIGHT) }.toSet()
        assertThat(seen.map { it.x }.toSet()).hasSize(2 * PixelShift.NIGHT.maxX + 1)
        assertThat(seen.map { it.y }.toSet()).hasSize(2 * PixelShift.NIGHT.maxY + 1)
        assertThat(seen.size).isAtLeast(100)
    }
}
