package com.mkasberg.nightstand.system

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class EventLogTest {
    @get:Rule val tmp = TemporaryFolder()
    private val clock = Clock.fixed(Instant.parse("2026-11-26T04:05:06Z"), ZoneId.of("America/Denver"))

    @Test fun appendsTimestampedLines() {
        val log = FileEventLog(tmp.root, clock, echo = {})
        log.log("mode", "DAY -> NIGHT (schedule)")
        log.log("light", "lux=12")
        log.flush()
        assertThat(log.file.readLines()).containsExactly(
            "2026-11-25 21:05:06-07:00 mode DAY -> NIGHT (schedule)",
            "2026-11-25 21:05:06-07:00 light lux=12",
        ).inOrder()
    }

    @Test fun rotatesToOneOlderFile() {
        val log = FileEventLog(tmp.root, clock, maxBytes = 100, echo = {})
        repeat(4) { log.log("light", "reading $it with some padding to grow the file") }
        log.flush()
        val older = File(tmp.root, "${FileEventLog.FILE_NAME}.1")
        assertThat(older.exists()).isTrue()
        assertThat(log.file.readText()).contains("reading 3")
        assertThat((older.readLines() + log.file.readLines()).size).isLessThan(5)
    }

    @Test fun luxWindowSummarizesAndKeepsTheLastReading() {
        val w = LuxWindow()
        assertThat(w.sample().toString()).isEqualTo("lux=- min=- max=- readings=0")
        w.add(20f)
        w.add(10f)
        w.add(15f)
        assertThat(w.sample()).isEqualTo(LuxSample(15f, 10f, 20f, 3))
        assertThat(w.sample()).isEqualTo(LuxSample(15f, 15f, 15f, 0))
    }
}
