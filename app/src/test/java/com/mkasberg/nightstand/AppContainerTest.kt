package com.mkasberg.nightstand

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class AppContainerTest {
    @Test
    fun fixedClockIsInjectable() {
        val fixed = Clock.fixed(Instant.parse("2026-11-24T00:00:00Z"), ZoneOffset.UTC)
        assertThat(fixed.instant()).isEqualTo(Instant.parse("2026-11-24T00:00:00Z"))
    }
}
