package com.wakeproof.app.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.*

data class City(val name: String, val lat: Double, val lon: Double, val zone: String)

enum class CalcMethod(val label: String, val fajrAngle: Double) {
    MWL("Muslim World League (18°)", 18.0),
    KARACHI("Univ. of Islamic Sciences, Karachi (18°)", 18.0),
    ISNA("ISNA (15°)", 15.0),
    EGYPT("Egyptian General Authority (19.5°)", 19.5),
    UMM_AL_QURA("Umm al-Qura, Makkah (18.5°)", 18.5);

    companion object { fun of(i: Int) = entries.getOrElse(i) { UMM_AL_QURA } }
}

object Cities {
    val ALL = listOf(
        City("Makkah", 21.4225, 39.8262, "Asia/Riyadh"),
        City("Madinah", 24.4672, 39.6024, "Asia/Riyadh"),
        City("Riyadh", 24.7136, 46.6753, "Asia/Riyadh"),
        City("Lahore", 31.5204, 74.3587, "Asia/Karachi"),
        City("Karachi", 24.8607, 67.0011, "Asia/Karachi"),
        City("Islamabad", 33.6844, 73.0479, "Asia/Karachi"),
        City("Delhi", 28.6139, 77.2090, "Asia/Kolkata"),
        City("Dhaka", 23.8103, 90.4125, "Asia/Dhaka"),
        City("Jakarta", -6.2088, 106.8456, "Asia/Jakarta"),
        City("Kuala Lumpur", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
        City("Dubai", 25.2048, 55.2708, "Asia/Dubai"),
        City("Doha", 25.2854, 51.5310, "Asia/Qatar"),
        City("Kuwait City", 29.3759, 47.9774, "Asia/Kuwait"),
        City("Tehran", 35.6892, 51.3890, "Asia/Tehran"),
        City("Baghdad", 33.3152, 44.3661, "Asia/Baghdad"),
        City("Istanbul", 41.0082, 28.9784, "Europe/Istanbul"),
        City("Cairo", 30.0444, 31.2357, "Africa/Cairo"),
        City("Casablanca", 33.5731, -7.5898, "Africa/Casablanca"),
        City("Lagos", 6.5244, 3.3792, "Africa/Lagos"),
        City("Nairobi", -1.2921, 36.8219, "Africa/Nairobi"),
        City("London", 51.5072, -0.1276, "Europe/London"),
        City("Paris", 48.8566, 2.3522, "Europe/Paris"),
        City("New York", 40.7128, -74.0060, "America/New_York"),
        City("Toronto", 43.6532, -79.3832, "America/Toronto"),
        City("Sydney", -33.8688, 151.2093, "Australia/Sydney"),
    )
    fun of(i: Int) = ALL.getOrElse(i) { ALL[0] }
}

/**
 * Offline astronomical Fajr/sunrise calculation (same low-precision solar model used by common
 * open-source prayer-time libraries). Accuracy is typically within a couple of minutes; it is NOT a
 * replacement for your local mosque/authority timetable. Returns null at latitudes where the sun
 * never reaches the Fajr angle (high-latitude summer).
 */
object PrayerTimes {
    data class Times(val fajr: LocalTime?, val sunrise: LocalTime?)

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return r }

    fun compute(date: LocalDate, lat: Double, lon: Double, zone: ZoneId, fajrAngle: Double): Times {
        val d = date.toEpochDay() + 2440588.0 - 2451545.0 // days since J2000 at 12:00 UTC of the date
        val g = fix(357.529 + 0.98560028 * d, 360.0)
        val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = fix(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)), 360.0)
        val e = 23.439 - 0.00000036 * d
        val ra = fix(deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15.0, 24.0)
        val eqt = fix(q / 15.0 - ra + 12.0, 24.0) - 12.0
        val decl = asin(sin(rad(e)) * sin(rad(l)))
        val noonUtc = 12.0 - lon / 15.0 - eqt

        fun hoursBelow(angle: Double): Double? {
            val x = (-sin(rad(angle)) - sin(decl) * sin(rad(lat))) / (cos(decl) * cos(rad(lat)))
            return if (x < -1.0 || x > 1.0) null else deg(acos(x)) / 15.0
        }

        val offsetH = zone.rules.getOffset(date.atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 3600.0
        fun toLocal(utcH: Double?): LocalTime? {
            if (utcH == null) return null
            val h = fix(utcH + offsetH, 24.0)
            return LocalTime.ofSecondOfDay(min(86399.0, (h * 3600.0)).toLong())
        }
        return Times(
            fajr = toLocal(hoursBelow(fajrAngle)?.let { noonUtc - it }),
            sunrise = toLocal(hoursBelow(0.833)?.let { noonUtc - it }),
        )
    }

    fun forCity(date: LocalDate, city: City, method: CalcMethod) =
        compute(date, city.lat, city.lon, ZoneId.of(city.zone), method.fajrAngle)
}
