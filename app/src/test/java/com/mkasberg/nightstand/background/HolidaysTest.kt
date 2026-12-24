package com.mkasberg.nightstand.background

import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.model.BackgroundRotation
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.model.Settings
import org.junit.Test
import java.io.File
import java.time.LocalDate

class HolidaysTest {
    private fun date(year: Int, holiday: Holiday): String =
        HolidayCalendar.forYear(year).entries.single { it.value == holiday }.key.toString()

    @Test fun easterSundays() {
        listOf("2008-03-23", "2024-03-31", "2025-04-20", "2026-04-05", "2027-03-28", "2038-04-25").forEach {
            assertThat(HolidayCalendar.easterSunday(it.take(4).toInt()).toString()).isEqualTo(it)
        }
    }

    @Test fun allOf2026() {
        assertThat(HolidayCalendar.forYear(2026).map { "${it.key} ${it.value}" }).containsExactly(
            "2026-01-01 MARY_MOTHER_OF_GOD", "2026-01-04 EPIPHANY", "2026-03-19 SAINT_JOSEPH", "2026-03-25 ANNUNCIATION",
            "2026-04-05 EASTER", "2026-05-17 ASCENSION", "2026-05-24 PENTECOST", "2026-05-31 TRINITY",
            "2026-06-07 CORPUS_CHRISTI", "2026-06-12 SACRED_HEART", "2026-06-24 JOHN_THE_BAPTIST",
            "2026-06-29 PETER_AND_PAUL", "2026-08-15 ASSUMPTION", "2026-11-01 ALL_SAINTS", "2026-11-22 CHRIST_THE_KING",
            "2026-12-08 IMMACULATE_CONCEPTION", "2026-12-25 CHRISTMAS",
        )
    }

    /** Two holidays on one date would lose one of them. */
    @Test fun everyYearHasEveryHoliday() {
        (1950..2200).forEach { assertThat(HolidayCalendar.forYear(it).values).containsExactlyElementsIn(Holiday.entries) }
    }

    @Test fun saintJosephMovesOffLentSundaysAndHolyWeek() {
        assertThat(date(2023, Holiday.SAINT_JOSEPH)).isEqualTo("2023-03-20")
        assertThat(date(2008, Holiday.SAINT_JOSEPH)).isEqualTo("2008-03-15")
    }

    @Test fun annunciationMovesOffSundaysHolyWeekAndTheEasterOctave() {
        assertThat(date(2012, Holiday.ANNUNCIATION)).isEqualTo("2012-03-26") // a Sunday of Lent
        assertThat(date(2018, Holiday.ANNUNCIATION)).isEqualTo("2018-04-09") // Palm Sunday
        assertThat(date(2027, Holiday.ANNUNCIATION)).isEqualTo("2027-04-05") // Holy Thursday
        assertThat(date(2008, Holiday.ANNUNCIATION)).isEqualTo("2008-03-31") // Easter Tuesday
    }

    @Test fun juneAndDecemberMoves() {
        assertThat(date(2022, Holiday.SACRED_HEART)).isEqualTo("2022-06-24")
        assertThat(date(2022, Holiday.JOHN_THE_BAPTIST)).isEqualTo("2022-06-23")
        assertThat(date(2024, Holiday.IMMACULATE_CONCEPTION)).isEqualTo("2024-12-09")
    }

    @Test fun offByDefault() {
        assertThat(Settings().holidayImages).isFalse()
        assertThat(DefaultBackgroundResolver().resolve(LocalDate.of(2026, 12, 25).atTime(9, 0), Settings()))
            .isInstanceOf(BackgroundChoice.Bundled::class.java)
    }

    @Test fun replacesAnyBackgroundAllDayWhenOn() {
        val christmas = LocalDate.of(2026, 12, 25)
        listOf(
            Settings(holidayImages = true, rotation = BackgroundRotation.HOURLY),
            Settings(holidayImages = true, background = BackgroundSource.DeviceFolder("content://tree/x")),
        ).forEach { s ->
            val resolver = DefaultBackgroundResolver()
            listOf(christmas.atStartOfDay(), christmas.atTime(23, 59)).forEach {
                assertThat(resolver.resolve(it, s)).isEqualTo(BackgroundChoice.ForHoliday(Holiday.CHRISTMAS))
            }
            val usual = s.copy(holidayImages = false)
            listOf(christmas.minusDays(1), christmas.plusDays(1)).map { it.atTime(12, 0) }.forEach {
                assertThat(resolver.resolve(it, s)).isEqualTo(resolver.resolve(it, usual))
            }
        }
    }

    @Test fun everyHolidayHasAnAssetAndACredit() {
        val images = Holiday.entries.map { it.image }
        assertThat(File("src/main/assets/holidays").list()!!.map { it.removeSuffix(".jpg") }).containsExactlyElementsIn(images)
        assertThat(HOLIDAY_IMAGE_CREDITS.map { it.name }).containsExactlyElementsIn(images).inOrder()
        val creditsFile = File("../backgrounds/CREDITS.md").readText()
        images.forEach { assertThat(creditsFile).contains("`$it.jpg`") }
    }
}
