package com.mkasberg.nightstand.alarm

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SoundFadeTest {
    @Test fun startsVeryQuiet() {
        assertThat(SoundFade.volumeAt(0, 0.8f, 90)).isWithin(1e-5f).of(0.8f * 0.01f)
    }

    @Test fun evenInDecibels() {
        // Halfway through, the gain is halfway in dB: -20 dB = 0.1 of the target.
        assertThat(SoundFade.volumeAt(45_000, 1f, 90)).isWithin(1e-4f).of(0.1f)
        // A quarter of the way: -30 dB.
        assertThat(SoundFade.volumeAt(22_500, 0.5f, 90)).isWithin(1e-4f).of(0.5f * 0.031623f)
    }

    @Test fun stillQuietAfterTenSeconds() {
        // A linear ramp would already be at ~12% here; the dB ramp stays near 1.7%.
        assertThat(SoundFade.volumeAt(10_000, 1f, 90)).isLessThan(0.02f)
    }

    @Test fun reachesTargetAt90SecondsAndStays() {
        assertThat(SoundFade.volumeAt(90_000, 0.7f, 90)).isWithin(1e-5f).of(0.7f)
        assertThat(SoundFade.volumeAt(600_000, 0.7f, 90)).isWithin(1e-5f).of(0.7f)
    }

    @Test fun monotonic() {
        var prev = -1f
        for (t in 0..100_000 step 1000) {
            val v = SoundFade.volumeAt(t.toLong(), 1f, 90)
            assertThat(v).isAtLeast(prev); prev = v
        }
    }

    @Test fun zeroFadeIsImmediate() {
        assertThat(SoundFade.volumeAt(0, 0.5f, 0)).isEqualTo(0.5f)
    }

    @Test fun clampsInputs() {
        assertThat(SoundFade.volumeAt(-5, 2f, 60)).isAtMost(1f)
        assertThat(SoundFade.volumeAt(1000, -1f, 60)).isEqualTo(0f)
    }
}
