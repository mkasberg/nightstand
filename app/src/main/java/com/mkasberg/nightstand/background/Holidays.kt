package com.mkasberg.nightstand.background

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * A day with its own picture: the 17 solemnities of the Catholic calendar as kept in the United States.
 * [image] is the file name in `assets/holidays` (`<image>.jpg`); [displayName] is shown under the date.
 */
enum class Holiday(val displayName: String, val image: String) {
    MARY_MOTHER_OF_GOD("Mary, Mother of God", "mary-mother-of-god"),
    EPIPHANY("The Epiphany", "epiphany"),
    SAINT_JOSEPH("Saint Joseph", "joseph"),
    ANNUNCIATION("The Annunciation", "annunciation"),
    EASTER("Easter Sunday", "easter"),
    ASCENSION("The Ascension", "ascension"),
    PENTECOST("Pentecost", "pentecost"),
    TRINITY("The Most Holy Trinity", "trinity"),
    CORPUS_CHRISTI("Corpus Christi", "corpus-christi"),
    SACRED_HEART("The Sacred Heart of Jesus", "sacred-heart"),
    JOHN_THE_BAPTIST("The Birth of John the Baptist", "john-the-baptist"),
    PETER_AND_PAUL("Saints Peter and Paul", "peter-and-paul"),
    ASSUMPTION("The Assumption", "assumption"),
    ALL_SAINTS("All Saints", "all-saints"),
    CHRIST_THE_KING("Christ the King", "christ-the-king"),
    IMMACULATE_CONCEPTION("The Immaculate Conception", "immaculate-conception"),
    CHRISTMAS("Christmas", "christmas"),
}

/** Dates of the [Holiday]s, including the moves the calendar makes when two fall together. */
object HolidayCalendar {
    /** The holiday on [date], or null on an ordinary day. */
    fun on(date: LocalDate): Holiday? = forYear(date.year)[date]

    /** Every holiday of [year] by date. */
    fun forYear(year: Int): Map<LocalDate, Holiday> {
        val easter = easterSunday(year)
        val trinity = easter.plusDays(56)
        // In the US the Epiphany, the Ascension (in most dioceses) and Corpus Christi are kept on Sundays.
        val corpusChristi = easter.plusDays(63)
        val sacredHeart = easter.plusDays(68)
        val firstAdvent = LocalDate.of(year, 11, 27).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        return mapOf(
            LocalDate.of(year, 1, 1) to Holiday.MARY_MOTHER_OF_GOD,
            LocalDate.of(year, 1, 2).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)) to Holiday.EPIPHANY,
            saintJoseph(year, easter) to Holiday.SAINT_JOSEPH,
            annunciation(year, easter) to Holiday.ANNUNCIATION,
            easter to Holiday.EASTER,
            easter.plusDays(42) to Holiday.ASCENSION,
            easter.plusDays(49) to Holiday.PENTECOST,
            trinity to Holiday.TRINITY,
            corpusChristi to Holiday.CORPUS_CHRISTI,
            sacredHeart to Holiday.SACRED_HEART,
            johnTheBaptist(year, corpusChristi, sacredHeart) to Holiday.JOHN_THE_BAPTIST,
            LocalDate.of(year, 6, 29).let { if (it == sacredHeart) it.plusDays(1) else it } to Holiday.PETER_AND_PAUL,
            LocalDate.of(year, 8, 15) to Holiday.ASSUMPTION,
            LocalDate.of(year, 11, 1) to Holiday.ALL_SAINTS,
            firstAdvent.minusDays(7) to Holiday.CHRIST_THE_KING,
            LocalDate.of(year, 12, 8).let { if (it.dayOfWeek == DayOfWeek.SUNDAY) it.plusDays(1) else it } to Holiday.IMMACULATE_CONCEPTION,
            LocalDate.of(year, 12, 25) to Holiday.CHRISTMAS,
        )
    }

    /** March 19; the Saturday before Palm Sunday when it falls in Holy Week, else Monday when on a Sunday of Lent. */
    private fun saintJoseph(year: Int, easter: LocalDate): LocalDate {
        val day = LocalDate.of(year, 3, 19)
        val palmSunday = easter.minusDays(7)
        return when {
            !day.isBefore(palmSunday) -> palmSunday.minusDays(1)
            day.dayOfWeek == DayOfWeek.SUNDAY -> day.plusDays(1)
            else -> day
        }
    }

    /** March 25; after the Easter octave when it falls in Holy Week or the octave, else Monday when on a Sunday. */
    private fun annunciation(year: Int, easter: LocalDate): LocalDate {
        val day = LocalDate.of(year, 3, 25)
        return when {
            day in easter.minusDays(7)..easter.plusDays(7) -> easter.plusDays(8)
            day.dayOfWeek == DayOfWeek.SUNDAY -> day.plusDays(1)
            else -> day
        }
    }

    /** June 24; the day before when the Sacred Heart takes it (as in 2022), the day after when Corpus Christi does. */
    private fun johnTheBaptist(year: Int, corpusChristi: LocalDate, sacredHeart: LocalDate): LocalDate {
        val day = LocalDate.of(year, 6, 24)
        return when (day) {
            sacredHeart -> day.minusDays(1)
            corpusChristi -> day.plusDays(1)
            else -> day
        }
    }

    /** Easter Sunday in the Gregorian calendar (the "anonymous" computus). */
    fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val g = (8 * b + 13) / 25
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val n = h + l - 7 * m + 114
        return LocalDate.of(year, n / 31, n % 31 + 1)
    }
}
