package com.wakeproof.app

import com.wakeproof.app.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ScheduleAndPrayerTest {
    private val zone = ZoneId.of("Asia/Karachi")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int) = ZonedDateTime.of(y, m, d, h, min, 0, 0, zone)
    private val seven = { _: LocalDate -> LocalTime.of(7, 0) }

    @Test fun onceAlarmLaterTodayFiresToday() {
        val n = ScheduleCalc.next(at(2026, 11, 26, 6, 0), 0, seven)!!
        assertEquals(LocalDate.of(2026, 11, 26), n.toLocalDate())
    }

    @Test fun onceAlarmAlreadyPassedFiresTomorrow() {
        val n = ScheduleCalc.next(at(2026, 11, 26, 8, 0), 0, seven)!!
        assertEquals(LocalDate.of(2026, 11, 27), n.toLocalDate())
    }

    @Test fun alarmExactlyNowIsNotRescheduledForNow() {
        val n = ScheduleCalc.next(at(2026, 11, 26, 7, 0), 0, seven)!!
        assertEquals(LocalDate.of(2026, 11, 27), n.toLocalDate())
    }

    @Test fun weekdaysSkipWeekend() {
        // 2026-11-27 is a Friday; after 7:00 Friday the next weekday is Monday 11-30.
        val n = ScheduleCalc.next(at(2026, 11, 27, 8, 0), 31, seven)!!
        assertEquals(DayOfWeek.MONDAY, n.dayOfWeek)
        assertEquals(LocalDate.of(2026, 11, 30), n.toLocalDate())
    }

    @Test fun singleRepeatDayFindsNextWeek() {
        val thursdayOnly = ScheduleCalc.bit(DayOfWeek.THURSDAY)
        val n = ScheduleCalc.next(at(2026, 11, 26, 8, 0), thursdayOnly, seven)!! // Thursday, already past
        assertEquals(LocalDate.of(2026, 12, 3), n.toLocalDate())
    }

    @Test fun daysDescription() {
        assertEquals("Once", Days.describe(0)); assertEquals("Every day", Days.describe(127))
        assertEquals("Weekdays", Days.describe(31)); assertEquals("Mon, Wed", Days.describe(5))
    }

    @Test fun makkahFajrIsPlausible() {
        val t = PrayerTimes.forCity(LocalDate.of(2026, 1, 15), Cities.of(0), CalcMethod.UMM_AL_QURA)
        val f = t.fajr!!; val sr = t.sunrise!!
        assertTrue("fajr $f", f.isAfter(LocalTime.of(5, 0)) && f.isBefore(LocalTime.of(6, 15)))
        assertTrue("sunrise $sr", sr.isAfter(LocalTime.of(6, 30)) && sr.isBefore(LocalTime.of(7, 30)))
        assertTrue(f.isBefore(sr))
    }

    @Test fun fajrIsBeforeSunriseAcrossYearAndCities() {
        for (c in Cities.ALL) for (m in listOf(1, 4, 7, 10)) {
            val t = PrayerTimes.forCity(LocalDate.of(2026, m, 15), c, CalcMethod.MWL)
            if (t.fajr != null && t.sunrise != null) {
                val gap = Duration.between(t.fajr, t.sunrise).toMinutes()
                assertTrue("${c.name} $m gap=$gap", gap in 60..200)
            }
        }
    }

    @Test fun highLatitudeSummerReturnsNullNotGarbage() {
        val t = PrayerTimes.compute(LocalDate.of(2026, 6, 21), 69.6, 18.9, ZoneId.of("Europe/Oslo"), 18.0)
        assertNull(t.fajr)
    }

    @Test fun fajrTimeForOffset() {
        val city = Cities.of(0)
        val base = PrayerTimes.forCity(LocalDate.of(2026, 3, 1), city, CalcMethod.MWL).fajr!!
        val withOffset = base.plusMinutes(-15)
        assertEquals(15, Duration.between(withOffset, base).toMinutes())
    }
}
