package com.mkasberg.nightstand.background

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.BackgroundRotation
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.model.Settings
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class BackgroundResolverTest {
    private val resolver = DefaultBackgroundResolver()
    private val d = LocalDate.of(2026, 11, 24)
    private val t = d.atTime(14, 20)

    @Test fun fourteenBundledNamesMatchSpec() {
        assertThat(BUNDLED_BACKGROUNDS).hasSize(14)
        assertThat(BUNDLED_BACKGROUNDS).containsNoDuplicates()
        assertThat(BUNDLED_BACKGROUNDS).isInOrder()
    }

    @Test fun everyBundledPictureHasAnAssetAndACredit() {
        val assets = java.io.File("src/main/assets/backgrounds").list()!!.map { it.removeSuffix(".jpg") }
        assertThat(assets).containsExactlyElementsIn(BUNDLED_BACKGROUNDS)
        BUNDLED_BACKGROUND_CREDITS.forEach {
            assertThat(it.title).isNotEmpty()
            assertThat(it.author).isNotEmpty()
            assertThat(it.source).startsWith("flickr.com/photos/")
        }
        val creditsFile = java.io.File("../backgrounds/CREDITS.md").readText()
        BUNDLED_BACKGROUNDS.forEach { assertThat(creditsFile).contains("`$it.jpg`") }
    }

    @Test fun bundledNeverReturnsChosen() {
        val s = Settings(background = BackgroundSource.Bundled("maldives-beach"), rotation = BackgroundRotation.NEVER)
        assertThat(resolver.resolve(t, s)).isEqualTo(BackgroundChoice.Bundled("maldives-beach"))
        assertThat(resolver.resolve(t.plusDays(5), s)).isEqualTo(BackgroundChoice.Bundled("maldives-beach"))
    }

    @Test fun unknownBundledFallsBack() {
        val s = Settings(background = BackgroundSource.Bundled("nope"), rotation = BackgroundRotation.NEVER)
        assertThat(resolver.resolve(t, s)).isEqualTo(BackgroundChoice.Bundled(BUNDLED_BACKGROUNDS.first()))
    }

    @Test fun bundledDailyCyclesThroughBundled() {
        val s = Settings(background = BackgroundSource.Bundled("maldives-beach"), rotation = BackgroundRotation.DAILY)
        val names = (0 until 14).map { (resolver.resolve(t.plusDays(it.toLong()), s) as BackgroundChoice.Bundled).name }
        assertThat(names.toSet()).hasSize(14)
        // Stable through the day.
        assertThat(resolver.resolve(d.atStartOfDay(), s)).isEqualTo(resolver.resolve(d.atTime(23, 59), s))
    }

    @Test fun bundledHourlyAdvancesEachHourAndIsStableWithinIt() {
        val s = Settings(background = BackgroundSource.Bundled("maldives-beach"), rotation = BackgroundRotation.HOURLY)
        fun at(time: LocalDateTime) = (resolver.resolve(time, s) as BackgroundChoice.Bundled).name
        val start = d.atTime(14, 0)
        assertThat(at(start)).isEqualTo(at(start.plusMinutes(59)))
        val names = (0 until 14).map { at(start.plusHours(it.toLong())) }
        assertThat(names.toSet()).hasSize(14)
        val i = BUNDLED_BACKGROUNDS.indexOf(names[0])
        assertThat(names[1]).isEqualTo(BUNDLED_BACKGROUNDS[(i + 1) % 14])
        // Midnight continues the sequence rather than jumping.
        val i23 = BUNDLED_BACKGROUNDS.indexOf(at(d.atTime(23, 30)))
        assertThat(at(d.plusDays(1).atStartOfDay())).isEqualTo(BUNDLED_BACKGROUNDS[(i23 + 1) % 14])
    }

    @Test fun rotationSlots() {
        assertThat(rotationSlot(BackgroundRotation.NEVER, t)).isNull()
        assertThat(rotationSlot(BackgroundRotation.DAILY, t)).isEqualTo(d.toEpochDay())
        assertThat(rotationSlot(BackgroundRotation.HOURLY, t)).isEqualTo(d.toEpochDay() * 24 + 14)
    }

    @Test fun deviceFolderCarriesRotationSlot() {
        val s = Settings(background = BackgroundSource.DeviceFolder("content://tree/x"), rotation = BackgroundRotation.DAILY)
        assertThat(resolver.resolve(t, s)).isEqualTo(BackgroundChoice.DeviceFolder("content://tree/x", d.toEpochDay()))
        assertThat(resolver.resolve(t, s.copy(rotation = BackgroundRotation.HOURLY)))
            .isEqualTo(BackgroundChoice.DeviceFolder("content://tree/x", d.toEpochDay() * 24 + 14))
        assertThat(resolver.resolve(t, s.copy(rotation = BackgroundRotation.NEVER)))
            .isEqualTo(BackgroundChoice.DeviceFolder("content://tree/x", null))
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

    @Test fun shiftImageWrapsBothWays() {
        val names = listOf("c", "a", "b")
        assertThat(shiftImage(names, "a", 1)).isEqualTo("b")
        assertThat(shiftImage(names, "c", 1)).isEqualTo("a")
        assertThat(shiftImage(names, "a", -1)).isEqualTo("c")
        assertThat(shiftImage(names, "b", 7)).isEqualTo("c")
        assertThat(shiftImage(names, null, 0)).isEqualTo("a")
        assertThat(shiftImage(names, "missing", 1)).isEqualTo("b")
        assertThat(shiftImage(emptyList(), "a", 1)).isNull()
    }

    @Test fun shiftedChoice() {
        assertThat(BackgroundChoice.Bundled(BUNDLED_BACKGROUNDS.last()).shifted(1))
            .isEqualTo(BackgroundChoice.Bundled(BUNDLED_BACKGROUNDS.first()))
        assertThat(BackgroundChoice.DeviceFolder("t", 5L, shift = 2).shifted(-1))
            .isEqualTo(BackgroundChoice.DeviceFolder("t", 5L, shift = 1))
    }
}
