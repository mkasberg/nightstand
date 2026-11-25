package com.mkasberg.nightstand.background

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.BackgroundRotation
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.model.Settings
import org.junit.Test
import java.time.LocalDate

class BackgroundResolverTest {
    private val resolver = DefaultBackgroundResolver()
    private val d = LocalDate.of(2026, 11, 24)

    @Test fun elevenBundledNamesMatchSpec() {
        assertThat(BUNDLED_BACKGROUNDS).hasSize(11)
        assertThat(BUNDLED_BACKGROUNDS).containsNoDuplicates()
    }

    @Test fun bundledNeverReturnsChosen() {
        val s = Settings(background = BackgroundSource.Bundled("ocean-sunrise"))
        assertThat(resolver.resolve(d, s)).isEqualTo(BackgroundChoice.Bundled("ocean-sunrise"))
        assertThat(resolver.resolve(d.plusDays(5), s)).isEqualTo(BackgroundChoice.Bundled("ocean-sunrise"))
    }

    @Test fun unknownBundledFallsBack() {
        val s = Settings(background = BackgroundSource.Bundled("nope"))
        assertThat(resolver.resolve(d, s)).isEqualTo(BackgroundChoice.Bundled(BUNDLED_BACKGROUNDS.first()))
    }

    @Test fun bundledDailyCyclesThroughBundled() {
        val s = Settings(background = BackgroundSource.Bundled("ocean-sunrise"), rotation = BackgroundRotation.DAILY)
        val names = (0 until 11).map { (resolver.resolve(d.plusDays(it.toLong()), s) as BackgroundChoice.Bundled).name }
        assertThat(names.toSet()).hasSize(11)
    }

    @Test fun deviceFolderCarriesRotation() {
        val s = Settings(background = BackgroundSource.DeviceFolder("content://tree/x"), rotation = BackgroundRotation.DAILY)
        assertThat(resolver.resolve(d, s)).isEqualTo(BackgroundChoice.DeviceFolder("content://tree/x", BackgroundRotation.DAILY))
        assertThat(resolver.resolve(d, s.copy(rotation = BackgroundRotation.NEVER)))
            .isEqualTo(BackgroundChoice.DeviceFolder("content://tree/x", BackgroundRotation.NEVER))
    }

    @Test fun pickDailyStableWithinDay() {
        val names = listOf("c.jpg", "a.jpg", "b.jpg")
        assertThat(pickDailyImage(names, d)).isEqualTo(pickDailyImage(names, d))
    }

    @Test fun pickDailyIndependentOfListOrder() {
        assertThat(pickDailyImage(listOf("c", "a", "b"), d)).isEqualTo(pickDailyImage(listOf("a", "b", "c"), d))
    }

    @Test fun pickDailyAdvancesEachDayAndCycles() {
        val names = listOf("a", "b", "c")
        val seq = (0 until 6).map { pickDailyImage(names, d.plusDays(it.toLong())) }
        assertThat(seq.take(3).toSet()).hasSize(3)
        assertThat(seq.take(3)).isEqualTo(seq.drop(3))
        // consecutive days are consecutive in sorted order
        val i0 = names.indexOf(seq[0]); assertThat(seq[1]).isEqualTo(names[(i0 + 1) % 3])
    }

    @Test fun pickDailyEmptyAndSingle() {
        assertThat(pickDailyImage(emptyList(), d)).isNull()
        assertThat(pickDailyImage(listOf("only"), d)).isEqualTo("only")
    }

    @Test fun pickDailyBeforeEpochDoesNotCrash() {
        assertThat(pickDailyImage(listOf("a", "b", "c"), LocalDate.of(1960, 1, 1))).isNotNull()
    }
}
