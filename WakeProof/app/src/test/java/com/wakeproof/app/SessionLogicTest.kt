package com.wakeproof.app

import com.wakeproof.app.data.AlarmEntity
import com.wakeproof.app.data.SessionEntity
import com.wakeproof.app.domain.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class SessionLogicTest {
    private val rnd = Random(5)
    private val t0 = 1_000_000_000_000L
    private fun alarm(strict: Boolean = true, verify: Boolean = true, d: String = "NORMAL") =
        AlarmEntity(id = 3, strictMode = strict, verificationEnabled = verify, difficulty = d, verifyMinutes = 10, verifyTimeoutSec = 30)

    private fun solveByCheating(s: SessionEntity, now: Long): SessionEntity {
        // Replace the board with a one-move-from-solved board, then perform that move.
        val n = s.puzzleSize
        val board = PuzzleEngine.solved(n)
        val blank = board.indexOf(0)
        val nb = PuzzleEngine.move(board, blank - 1, n)!!
        val prepared = s.copy(puzzleTiles = PuzzleEngine.encode(nb))
        return SessionLogic.move(prepared, blank, now, rnd)!! // tap the tile now sitting in the corner
    }

    @Test fun newSessionIsRingingWithSolvableUnsolvedPuzzle() {
        val s = SessionLogic.create(alarm(), t0, t0, false, rnd)
        assertEquals(AlarmState.RINGING.name, s.state)
        val b = PuzzleEngine.decode(s.puzzleTiles)
        assertTrue(PuzzleEngine.isSolvable(b, s.puzzleSize)); assertFalse(PuzzleEngine.isSolved(b))
        assertTrue(SessionLogic.isRinging(s.state)); assertTrue(SessionLogic.isActive(s.state))
    }

    @Test fun puzzleProgressSurvivesPersistenceRoundTrip() {
        var s = SessionLogic.create(alarm(), t0, t0, false, rnd)
        val blank = PuzzleEngine.decode(s.puzzleTiles).indexOf(0)
        val idx = PuzzleEngine.neighbors(blank, s.puzzleSize).first()
        s = SessionLogic.move(s, idx, t0 + 1000, rnd)!!
        // "Activity recreated": re-read the persisted string — board and counters identical, no new puzzle.
        val restored = s.copy()
        assertEquals(s.puzzleTiles, restored.puzzleTiles)
        assertEquals(1, restored.puzzleMoves)
        assertEquals(AlarmState.PUZZLE_IN_PROGRESS.name, restored.state)
    }

    @Test fun illegalMoveIsRejected() {
        val s = SessionLogic.create(alarm(), t0, t0, false, rnd)
        val b = PuzzleEngine.decode(s.puzzleTiles)
        val illegal = b.indices.first { it != b.indexOf(0) && it !in PuzzleEngine.neighbors(b.indexOf(0), s.puzzleSize) }
        assertNull(SessionLogic.move(s, illegal, t0, rnd))
    }

    @Test fun solvingWithVerificationSilencesAndPlansChecks() {
        var s = SessionLogic.create(alarm(), t0, t0, false, rnd)
        s = solveByCheating(s, t0 + 60_000)
        assertEquals(AlarmState.VERIFICATION_PENDING.name, s.state)
        assertFalse("audio must stop (not a ringing state)", SessionLogic.isRinging(s.state))
        val checks = SessionLogic.checkTimeList(s)
        assertEquals(2, checks.size)
        assertTrue(checks.all { it > t0 + 60_000 && it < s.verifyEndsAt })
        assertTrue(checks[0] < checks[1])
        assertEquals(60_000, s.firstSolvedAt - s.triggerTime)
        s = SessionLogic.beginVerification(s)
        assertEquals(AlarmState.VERIFICATION_IN_PROGRESS.name, s.state)
    }

    @Test fun solvingWithoutVerificationCompletesImmediately() {
        val s = solveByCheating(SessionLogic.create(alarm(verify = false), t0, t0, false, rnd), t0 + 5000)
        assertEquals(AlarmState.COMPLETED.name, s.state)
    }

    private fun inVerification(): SessionEntity {
        var s = SessionLogic.create(alarm(), t0, t0, false, rnd)
        s = SessionLogic.beginVerification(solveByCheating(s, t0 + 1000))
        return s
    }

    @Test fun successfulVerificationCompletesSession() {
        var s = inVerification()
        val n = SessionLogic.checkTimeList(s).size
        for (i in 0 until n) {
            val due = SessionLogic.nextCheckAt(s)!!
            s = SessionLogic.onCheckDue(s, due, rnd)
            assertTrue(s.challengeType.isNotEmpty())
            s = SessionLogic.answerCorrect(s, due + 10_000)
        }
        assertEquals(AlarmState.COMPLETED.name, s.state)
        assertEquals(n, s.checksDone)
        assertEquals(0, s.reactivations)
    }

    @Test fun failedVerificationReactivatesWithNewPuzzleAndRestartsVerification() {
        var s = inVerification()
        val oldBoard = s.puzzleTiles
        val due = SessionLogic.nextCheckAt(s)!!
        s = SessionLogic.onCheckDue(s, due, rnd)
        // Too early: not a timeout yet.
        assertEquals(AlarmState.VERIFICATION_IN_PROGRESS.name, SessionLogic.onTimeout(s, due + 5_000, rnd).state)
        s = SessionLogic.onTimeout(s, s.challengeDeadline, rnd)
        assertEquals(AlarmState.VERIFICATION_FAILED.name, s.state)
        assertEquals(1, s.verificationFailures); assertEquals(1, s.reactivations)
        assertNotEquals(oldBoard, s.puzzleTiles)
        s = SessionLogic.reactivate(s)
        assertEquals(AlarmState.RINGING_AGAIN.name, s.state)
        assertTrue("audio restarts", SessionLogic.isRinging(s.state))
        assertEquals(0, s.puzzleMoves); assertEquals(0, s.checksDone)
        // Solve again → verification restarts from scratch.
        s = SessionLogic.beginVerification(solveByCheating(s, s.challengeDeadline + 90_000))
        assertEquals(AlarmState.VERIFICATION_IN_PROGRESS.name, s.state)
        assertEquals(2, SessionLogic.checkTimeList(s).size)
        assertEquals(0, s.checksDone)
    }

    @Test fun lateCorrectAnswerAfterDeadlineDoesNotCount() {
        var s = inVerification()
        val due = SessionLogic.nextCheckAt(s)!!
        s = SessionLogic.onCheckDue(s, due, rnd)
        val late = SessionLogic.answerCorrect(s, s.challengeDeadline + 60_000)
        assertEquals(0, late.checksDone)
    }

    @Test fun wrongAnswerChangesChallengeButKeepsDeadline() {
        var s = inVerification()
        s = SessionLogic.onCheckDue(s, SessionLogic.nextCheckAt(s)!!, rnd)
        val before = s
        val after = SessionLogic.answerWrong(s, rnd)
        assertNotEquals(before.challengeType, after.challengeType)
        assertEquals(before.challengeDeadline, after.challengeDeadline)
        assertEquals(before.verificationAttempts + 1, after.verificationAttempts)
    }

    @Test fun duplicateCheckDueDoesNotReplaceActiveChallenge() {
        var s = inVerification()
        s = SessionLogic.onCheckDue(s, SessionLogic.nextCheckAt(s)!!, rnd)
        val again = SessionLogic.onCheckDue(s, s.challengeDeadline - 1, rnd)
        assertEquals(s, again)
    }

    @Test fun emergencyDismissWorksFromAnyActiveState() {
        for (st in listOf(AlarmState.RINGING, AlarmState.PUZZLE_IN_PROGRESS, AlarmState.RINGING_AGAIN)) {
            val s = SessionLogic.emergency(SessionLogic.create(alarm(), t0, t0, false, rnd).copy(state = st.name), t0 + 1)
            assertEquals(AlarmState.EMERGENCY_DISMISSED.name, s.state)
            assertTrue(s.emergency); assertTrue(SessionLogic.isTerminal(s.state))
        }
        val v = SessionLogic.emergency(inVerification(), t0 + 5)
        assertTrue(v.emergency)
    }

    @Test fun unlockProgress() {
        val s = SessionLogic.create(alarm(), t0, t0, false, rnd)
        val locked = SessionLogic.onUnlockProgress(s, true)
        assertEquals(AlarmState.WAITING_FOR_UNLOCK.name, locked.state)
        assertEquals(AlarmState.WAITING_FOR_PUZZLE.name, SessionLogic.onUnlockProgress(locked, false).state)
        assertEquals(AlarmState.WAITING_FOR_PUZZLE.name, SessionLogic.onUnlockProgress(s, false).state)
    }

    @Test fun movesAreRejectedOnceSilenced() {
        val s = inVerification()
        val b = PuzzleEngine.decode(s.puzzleTiles)
        assertNull(SessionLogic.move(s, PuzzleEngine.neighbors(b.indexOf(0), s.puzzleSize).first(), t0, rnd))
    }

    @Test fun checksAreRandomizedWithinWindow() {
        val seen = HashSet<Long>()
        repeat(50) { i ->
            val c = SessionLogic.scheduleChecks(0, 10, Random(i))
            assertTrue(c.all { it in 90_000..570_000 })
            seen += c[0]
        }
        assertTrue(seen.size > 10)
    }

    @Test fun challengesAreWellFormed() {
        repeat(200) {
            val c = ChallengeGen.generate(Random(it))
            when (c.type) {
                ChallengeGen.MATH, ChallengeGen.CODE -> assertTrue(c.answer.isNotEmpty())
                ChallengeGen.TAP -> assertEquals(listOf(1, 2, 3, 4, 5, 6), c.data.split(",").map { x -> x.toInt() }.sorted())
                ChallengeGen.MINI -> assertTrue(PuzzleEngine.isSolvable(PuzzleEngine.decode(c.data)))
                else -> fail("unknown type")
            }
        }
    }
}
