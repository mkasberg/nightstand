package com.mkasberg.nightstand.system

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration

class WeatherRefresherTest {
    @Test fun successWaitsTheRegularInterval() {
        assertThat(WeatherRefresher.delayAfter(0)).isEqualTo(Duration.ofMinutes(30))
    }

    @Test fun failuresBackOffExponentiallyUpToTheInterval() {
        val minutes = (1..8).map { WeatherRefresher.delayAfter(it).toMinutes() }
        assertThat(minutes).containsExactly(1L, 2L, 4L, 8L, 16L, 30L, 30L, 30L).inOrder()
        assertThat(WeatherRefresher.delayAfter(1000)).isEqualTo(Duration.ofMinutes(30))
    }
}
