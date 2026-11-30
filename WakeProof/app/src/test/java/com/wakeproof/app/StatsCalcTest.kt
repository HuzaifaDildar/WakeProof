package com.wakeproof.app

import com.wakeproof.app.data.SessionEntity
import com.wakeproof.app.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StatsCalcTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 26)
    private fun ms(d: LocalDate) = d.atTime(6, 0).atZone(zone).toInstant().toEpochMilli()
    private fun sess(d: LocalDate, state: AlarmState, reason: String = "", emergency: Boolean = false, test: Boolean = false) =
        SessionEntity(
            alarmId = 1, isTest = test, scheduledTime = ms(d), triggerTime = ms(d), strict = true, difficulty = "NORMAL",
            soundUri = "", volume = 70, vibrate = true, gradual = false, verification = true, verifyMinutes = 10,
            verifyTimeoutSec = 30, puzzleSize = 3, puzzleTiles = "1,2,3,4,5,6,7,8,0", state = state.name,
            firstSolvedAt = if (state == AlarmState.COMPLETED) ms(d) + 120_000 else 0,
            puzzleCompletionMs = if (state == AlarmState.COMPLETED) 60_000 else 0,
            emergency = emergency, endReason = reason,
        )

    @Test fun streaks() {
        val days = setOf(0L, 1, 2, 4, 5, 6, 7, 8).map { today.minusDays(it) }.toSet()
        val (cur, longest) = StatsCalc.streaks(days, today)
        assertEquals(3, cur); assertEquals(5, longest)
    }

    @Test fun streakSurvivesUntilEndOfToday() {
        val days = setOf(today.minusDays(1), today.minusDays(2))
        assertEquals(2, StatsCalc.streaks(days, today).first)
        assertEquals(0, StatsCalc.streaks(setOf(today.minusDays(3)), today).first)
    }

    @Test fun countsSeparateVerifiedFromEmergencyMissedAndIgnoreTests() {
        val list = listOf(
            sess(today, AlarmState.COMPLETED), sess(today.minusDays(1), AlarmState.COMPLETED),
            sess(today.minusDays(2), AlarmState.EMERGENCY_DISMISSED, "EMERGENCY", true),
            sess(today.minusDays(3), AlarmState.INTERRUPTED, "MISSED"),
            sess(today.minusDays(4), AlarmState.INTERRUPTED, "DISMISSED"),
            sess(today, AlarmState.COMPLETED, test = true),
        )
        val s = StatsCalc.compute(list, today, zone)
        assertEquals(5, s.triggered); assertEquals(2, s.completed); assertEquals(1, s.emergency)
        assertEquals(1, s.missed); assertEquals(2, s.interrupted); assertEquals(2, s.currentStreak)
        assertEquals(60.0, s.avgPuzzleSec, 0.001); assertEquals(120.0, s.avgWakeDelaySec, 0.001)
        assertEquals(7, s.last7.size); assertEquals(1, s.last7.last().second)
    }
}
