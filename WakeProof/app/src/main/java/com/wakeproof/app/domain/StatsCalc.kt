package com.wakeproof.app.domain

import com.wakeproof.app.data.SessionEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class Stats(
    val triggered: Int = 0,
    val completed: Int = 0,
    val missed: Int = 0,
    val emergency: Int = 0,
    val interrupted: Int = 0,
    val avgPuzzleSec: Double = 0.0,
    val avgWakeDelaySec: Double = 0.0,
    val verificationFailures: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    /** Completed sessions for each of the last 7 days (oldest first). */
    val last7: List<Pair<LocalDate, Int>> = emptyList(),
    /** Completed sessions for each of the last 4 weeks (oldest first). */
    val last4Weeks: List<Int> = emptyList(),
)

object StatsCalc {
    fun dateOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun streaks(days: Set<LocalDate>, today: LocalDate): Pair<Int, Int> {
        var current = 0
        var d = if (today in days) today else today.minusDays(1)
        while (d in days) { current++; d = d.minusDays(1) }
        var longest = 0
        for (day in days) {
            if (day.minusDays(1) in days) continue
            var len = 0; var x = day
            while (x in days) { len++; x = x.plusDays(1) }
            if (len > longest) longest = len
        }
        return current to longest
    }

    fun compute(all: List<SessionEntity>, today: LocalDate, zone: ZoneId): Stats {
        val s = all.filter { !it.isTest }
        val done = s.filter { it.state == AlarmState.COMPLETED.name }
        val days = done.map { dateOf(it.triggerTime, zone) }.toSet()
        val (cur, longest) = streaks(days, today)
        val solved = s.filter { it.firstSolvedAt > 0 }
        val perDay = done.groupingBy { dateOf(it.triggerTime, zone) }.eachCount()
        return Stats(
            triggered = s.size,
            completed = done.size,
            missed = s.count { it.endReason == "MISSED" },
            emergency = s.count { it.emergency },
            interrupted = s.count { it.state == AlarmState.INTERRUPTED.name },
            avgPuzzleSec = if (solved.isEmpty()) 0.0 else solved.map { it.puzzleCompletionMs }.average() / 1000.0,
            avgWakeDelaySec = if (solved.isEmpty()) 0.0 else solved.map { it.firstSolvedAt - it.triggerTime }.average() / 1000.0,
            verificationFailures = s.sumOf { it.verificationFailures },
            currentStreak = cur, longestStreak = longest,
            last7 = (6 downTo 0).map { today.minusDays(it.toLong()).let { d -> d to (perDay[d] ?: 0) } },
            last4Weeks = (3 downTo 0).map { w ->
                (0 until 7).sumOf { i -> perDay[today.minusDays((w * 7 + i).toLong())] ?: 0 }
            },
        )
    }
}
