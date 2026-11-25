package com.mkasberg.nightstand.night

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Sunrise and sunset of one day in the requested zone. */
data class SunTimes(val sunrise: ZonedDateTime, val sunset: ZonedDateTime)

/**
 * Sunrise/sunset using the NOAA solar calculator algorithm (zenith 90.833 degrees, i.e. including
 * refraction and the solar radius). Accuracy is about a minute at mid latitudes.
 */
object SunCalculator {
    private const val ZENITH = 90.833

    /** Sunrise and sunset on [date] at ([lat], [lon]) (degrees, east positive), or null for polar day/night. */
    fun sunTimes(lat: Double, lon: Double, date: LocalDate, zone: ZoneId): SunTimes? {
        val rise = eventMinutes(true, lat, lon, date) ?: return null
        val set = eventMinutes(false, lat, lon, date) ?: return null
        return SunTimes(toZoned(date, rise, zone), toZoned(date, set, zone))
    }

    fun sunset(lat: Double, lon: Double, date: LocalDate, zone: ZoneId): ZonedDateTime? =
        sunTimes(lat, lon, date, zone)?.sunset

    fun sunrise(lat: Double, lon: Double, date: LocalDate, zone: ZoneId): ZonedDateTime? =
        sunTimes(lat, lon, date, zone)?.sunrise

    private fun toZoned(date: LocalDate, minutesUtc: Double, zone: ZoneId): ZonedDateTime {
        val millis = date.toEpochDay() * 86_400_000L + Math.round(minutesUtc * 60_000.0)
        return Instant.ofEpochMilli(millis).atZone(zone)
    }

    private fun rad(deg: Double) = Math.toRadians(deg)
    private fun deg(rad: Double) = Math.toDegrees(rad)

    /** Minutes after 0:00 UTC of [date]'s epoch day at which the event happens (may be <0 or >1440). */
    private fun eventMinutes(rise: Boolean, lat: Double, lon: Double, date: LocalDate): Double? {
        val jd = date.toEpochDay() + 2440587.5
        val first = eventOnce(rise, jd, lat, lon) ?: return null
        return eventOnce(rise, jd + first / 1440.0, lat, lon)
    }

    private fun eventOnce(rise: Boolean, jd: Double, lat: Double, lon: Double): Double? {
        val t = (jd - 2451545.0) / 36525.0
        val eqTime = equationOfTime(t)
        val decl = sunDeclination(t)
        val cosHa = cos(rad(ZENITH)) / (cos(rad(lat)) * cos(decl)) - tan(rad(lat)) * tan(decl)
        if (cosHa > 1.0 || cosHa < -1.0) return null
        var ha = acos(cosHa)
        if (!rise) ha = -ha
        val delta = lon + deg(ha)
        return 720.0 - 4.0 * delta - eqTime
    }

    private fun geomMeanLongSun(t: Double): Double {
        val l0 = 280.46646 + t * (36000.76983 + t * 0.0003032)
        return l0 - 360.0 * Math.floor(l0 / 360.0)
    }

    private fun geomMeanAnomalySun(t: Double) = 357.52911 + t * (35999.05029 - 0.0001537 * t)
    private fun eccentEarthOrbit(t: Double) = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)

    private fun sunEqOfCenter(t: Double): Double {
        val m = rad(geomMeanAnomalySun(t))
        return sin(m) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
            sin(2 * m) * (0.019993 - 0.000101 * t) + sin(3 * m) * 0.000289
    }

    private fun apparentLongSun(t: Double): Double {
        val trueLong = geomMeanLongSun(t) + sunEqOfCenter(t)
        val omega = 125.04 - 1934.136 * t
        return trueLong - 0.00569 - 0.00478 * sin(rad(omega))
    }

    private fun obliquityCorrected(t: Double): Double {
        val seconds = 21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))
        val e0 = 23.0 + (26.0 + seconds / 60.0) / 60.0
        val omega = 125.04 - 1934.136 * t
        return e0 + 0.00256 * cos(rad(omega))
    }

    private fun sunDeclination(t: Double): Double =
        Math.asin(sin(rad(obliquityCorrected(t))) * sin(rad(apparentLongSun(t))))

    private fun equationOfTime(t: Double): Double {
        val eps = rad(obliquityCorrected(t))
        val l0 = rad(geomMeanLongSun(t))
        val e = eccentEarthOrbit(t)
        val m = rad(geomMeanAnomalySun(t))
        var y = tan(eps / 2.0)
        y *= y
        val eq = y * sin(2 * l0) - 2 * e * sin(m) + 4 * e * y * sin(m) * cos(2 * l0) -
            0.5 * y * y * sin(4 * l0) - 1.25 * e * e * sin(2 * m)
        return 4.0 * deg(eq)
    }

}
