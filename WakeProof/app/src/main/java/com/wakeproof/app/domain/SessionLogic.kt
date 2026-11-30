package com.wakeproof.app.domain

import com.wakeproof.app.data.AlarmEntity
import com.wakeproof.app.data.SessionEntity
import kotlin.random.Random

/**
 * Pure state-machine transitions for an alarm session. No Android dependencies, so every
 * transition is unit-testable. Side effects (audio, AlarmManager, notifications) are performed by
 * SessionManager based on the returned state.
 */
object SessionLogic {
    private val RINGING_STATES = setOf(
        AlarmState.RINGING, AlarmState.WAITING_FOR_UNLOCK, AlarmState.WAITING_FOR_PUZZLE,
        AlarmState.PUZZLE_IN_PROGRESS, AlarmState.RINGING_AGAIN,
    ).map { it.name }.toSet()

    private val TERMINAL_STATES = setOf(
        AlarmState.COMPLETED, AlarmState.EMERGENCY_DISMISSED, AlarmState.INTERRUPTED,
    ).map { it.name }.toSet()

    fun isRinging(state: String) = state in RINGING_STATES
    fun isTerminal(state: String) = state in TERMINAL_STATES
    fun isActive(state: String) = !isTerminal(state)

    fun create(alarm: AlarmEntity, scheduled: Long, now: Long, isTest: Boolean, rnd: Random = Random.Default): SessionEntity {
        val d = Difficulty.of(alarm.difficulty)
        return SessionEntity(
            alarmId = alarm.id, isTest = isTest, isFajr = alarm.fajrMode, label = alarm.label,
            scheduledTime = scheduled, triggerTime = now, strict = alarm.strictMode,
            difficulty = d.name, soundUri = alarm.soundUri, volume = alarm.volume,
            vibrate = alarm.vibrate, gradual = alarm.gradualVolume,
            verification = alarm.verificationEnabled, verifyMinutes = alarm.verifyMinutes,
            verifyTimeoutSec = alarm.verifyTimeoutSec,
            puzzleSize = d.size, puzzleTiles = PuzzleEngine.encode(PuzzleEngine.generate(d, rnd)),
            state = AlarmState.RINGING.name,
        )
    }

    fun markPuzzleShown(s: SessionEntity, now: Long): SessionEntity =
        if (s.puzzleStartedAt == 0L && isRinging(s.state)) s.copy(puzzleStartedAt = now) else s

    /** Ringing → waiting for unlock (screen on while locked) or waiting for puzzle (unlocked). */
    fun onUnlockProgress(s: SessionEntity, locked: Boolean): SessionEntity = when {
        s.state == AlarmState.RINGING.name || s.state == AlarmState.RINGING_AGAIN.name ->
            s.copy(state = (if (locked) AlarmState.WAITING_FOR_UNLOCK else AlarmState.WAITING_FOR_PUZZLE).name)
        s.state == AlarmState.WAITING_FOR_UNLOCK.name && !locked ->
            s.copy(state = AlarmState.WAITING_FOR_PUZZLE.name)
        else -> s
    }

    /** Applies a tile tap. Returns null when the move is illegal or the session isn't ringing. */
    fun move(s: SessionEntity, index: Int, now: Long, rnd: Random = Random.Default): SessionEntity? {
        if (!isRinging(s.state)) return null
        val board = PuzzleEngine.decode(s.puzzleTiles)
        val next = PuzzleEngine.move(board, index, s.puzzleSize) ?: return null
        val moved = s.copy(
            puzzleTiles = PuzzleEngine.encode(next),
            puzzleMoves = s.puzzleMoves + 1,
            totalMoves = s.totalMoves + 1,
            puzzleStartedAt = if (s.puzzleStartedAt == 0L) now else s.puzzleStartedAt,
            state = AlarmState.PUZZLE_IN_PROGRESS.name,
        )
        return if (PuzzleEngine.isSolved(next)) solved(moved, now, rnd) else moved
    }

    /** Puzzle solved: audio will be silenced. Goes to VERIFICATION_PENDING or straight to COMPLETED. */
    fun solved(s: SessionEntity, now: Long, rnd: Random = Random.Default): SessionEntity {
        val started = if (s.puzzleStartedAt == 0L) now else s.puzzleStartedAt
        val r = s.copy(
            puzzleCompletionMs = now - started,
            firstSolvedAt = if (s.firstSolvedAt == 0L) now else s.firstSolvedAt,
        )
        if (!s.verification) return complete(r, now)
        val checks = scheduleChecks(now, s.verifyMinutes, rnd)
        return r.copy(
            state = AlarmState.VERIFICATION_PENDING.name,
            verifyEndsAt = now + s.verifyMinutes * 60_000L,
            checkTimes = checks.joinToString(","), checksDone = 0,
            challengeType = "", challengePrompt = "", challengeAnswer = "", challengeData = "",
            challengeDeadline = 0,
        )
    }

    fun beginVerification(s: SessionEntity): SessionEntity =
        if (s.state == AlarmState.VERIFICATION_PENDING.name) s.copy(state = AlarmState.VERIFICATION_IN_PROGRESS.name) else s

    fun checkTimeList(s: SessionEntity): List<Long> =
        if (s.checkTimes.isBlank()) emptyList() else s.checkTimes.split(",").map { it.toLong() }

    fun nextCheckAt(s: SessionEntity): Long? = checkTimeList(s).getOrNull(s.checksDone)

    /** 1–3 randomized checks inside the monitoring window; the last one is never later than 95%. */
    fun scheduleChecks(now: Long, minutes: Int, rnd: Random): List<Long> {
        val total = minutes * 60_000L
        val count = when { minutes <= 3 -> 1; minutes <= 12 -> 2; else -> 3 }
        return (0 until count).map { i ->
            val lo = 0.15 + 0.80 * i / count
            val hi = 0.15 + 0.80 * (i + 1) / count
            now + (total * (lo + rnd.nextDouble() * (hi - lo))).toLong()
        }
    }

    fun onCheckDue(s: SessionEntity, now: Long, rnd: Random = Random.Default): SessionEntity {
        if (s.state != AlarmState.VERIFICATION_IN_PROGRESS.name || s.challengeType.isNotEmpty()) return s
        val c = ChallengeGen.generate(rnd)
        return s.copy(
            challengeType = c.type, challengePrompt = c.prompt, challengeAnswer = c.answer,
            challengeData = c.data, challengeDeadline = now + s.verifyTimeoutSec * 1000L,
            verificationAttempts = s.verificationAttempts + 1,
        )
    }

    fun answerCorrect(s: SessionEntity, now: Long): SessionEntity {
        if (s.state != AlarmState.VERIFICATION_IN_PROGRESS.name || s.challengeType.isEmpty()) return s
        if (now > s.challengeDeadline + 1500) return s // too late; timeout path owns this
        val done = s.checksDone + 1
        val cleared = s.copy(
            checksDone = done, challengeType = "", challengePrompt = "", challengeAnswer = "",
            challengeData = "", challengeDeadline = 0,
        )
        return if (done >= checkTimeList(s).size) complete(cleared, now) else cleared
    }

    /** Wrong answer: give a different challenge but keep the original deadline. */
    fun answerWrong(s: SessionEntity, rnd: Random = Random.Default): SessionEntity {
        if (s.state != AlarmState.VERIFICATION_IN_PROGRESS.name || s.challengeType.isEmpty()) return s
        val c = ChallengeGen.generate(rnd, avoid = s.challengeType)
        return s.copy(
            challengeType = c.type, challengePrompt = c.prompt, challengeAnswer = c.answer,
            challengeData = c.data, verificationAttempts = s.verificationAttempts + 1,
        )
    }

    /** Challenge timed out → VERIFICATION_FAILED with a brand-new puzzle. Manager then reactivates. */
    fun onTimeout(s: SessionEntity, now: Long, rnd: Random = Random.Default): SessionEntity {
        if (s.state != AlarmState.VERIFICATION_IN_PROGRESS.name || s.challengeType.isEmpty()) return s
        if (now < s.challengeDeadline - 500) return s
        val d = Difficulty.of(s.difficulty)
        return s.copy(
            state = AlarmState.VERIFICATION_FAILED.name,
            verificationFailures = s.verificationFailures + 1,
            reactivations = s.reactivations + 1,
            puzzleTiles = PuzzleEngine.encode(PuzzleEngine.generate(d, rnd)),
            puzzleMoves = 0, puzzleStartedAt = 0, checksDone = 0, checkTimes = "", verifyEndsAt = 0,
            challengeType = "", challengePrompt = "", challengeAnswer = "", challengeData = "",
            challengeDeadline = 0,
        )
    }

    fun reactivate(s: SessionEntity): SessionEntity =
        if (s.state == AlarmState.VERIFICATION_FAILED.name) s.copy(state = AlarmState.RINGING_AGAIN.name) else s

    fun complete(s: SessionEntity, now: Long) =
        s.copy(state = AlarmState.COMPLETED.name, completedAt = now, endReason = "")

    fun emergency(s: SessionEntity, now: Long) =
        s.copy(state = AlarmState.EMERGENCY_DISMISSED.name, emergency = true, completedAt = now, endReason = "EMERGENCY")

    fun interrupt(s: SessionEntity, now: Long, reason: String) =
        s.copy(state = AlarmState.INTERRUPTED.name, completedAt = now, endReason = reason)
}
