package com.wakeproof.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

object ScheduleCalc {
    fun bit(d: DayOfWeek) = 1 shl (d.value - 1)

    /**
     * Next trigger strictly after [now]. [mask] 0 = one-shot (today if still ahead, else tomorrow).
     * [timeFor] supplies the alarm time for a given date (constant for normal alarms, computed for Fajr).
     */
    fun next(now: ZonedDateTime, mask: Int, timeFor: (LocalDate) -> LocalTime): ZonedDateTime? {
        val today = now.toLocalDate()
        for (offset in 0..8L) {
            val date = today.plusDays(offset)
            if (mask != 0 && mask and bit(date.dayOfWeek) == 0) continue
            val candidate = ZonedDateTime.of(date, timeFor(date), now.zone)
            if (candidate.isAfter(now)) return candidate
        }
        return null
    }
}
