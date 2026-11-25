package com.mkasberg.nightstand.alarm

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SoundFadeTest {
    @Test fun startsAtSmallFloor() {
        assertThat(SoundFade.volumeAt(0, 0.8f, 60)).isWithin(1e-4f).of(0.8f * SoundFade.START_FRACTION)
    }

    @Test fun linearInMiddle() {
        val half = SoundFade.volumeAt(30_000, 1f, 60)
        assertThat(half).isWithin(1e-4f).of((SoundFade.START_FRACTION + 1f) / 2)
    }

    @Test fun reachesTargetAndStays() {
        assertThat(SoundFade.volumeAt(60_000, 0.7f, 60)).isWithin(1e-5f).of(0.7f)
        assertThat(SoundFade.volumeAt(600_000, 0.7f, 60)).isWithin(1e-5f).of(0.7f)
    }

    @Test fun monotonic() {
        var prev = -1f
        for (t in 0..70_000 step 1000) {
            val v = SoundFade.volumeAt(t.toLong(), 1f, 60)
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
