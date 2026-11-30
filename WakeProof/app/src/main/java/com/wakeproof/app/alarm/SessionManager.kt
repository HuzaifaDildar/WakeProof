package com.wakeproof.app.alarm

import android.app.KeyguardManager
import android.content.Context
import com.wakeproof.app.data.AlarmEntity
import com.wakeproof.app.data.AppDatabase
import com.wakeproof.app.data.Defaults
import com.wakeproof.app.data.SessionEntity
import com.wakeproof.app.data.SettingsStore
import com.wakeproof.app.domain.AlarmState
import com.wakeproof.app.domain.ChallengeGen
import com.wakeproof.app.domain.SessionLogic
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Orchestrates alarm sessions: persists every transition (SessionLogic) and performs the side
 * effects (service, AlarmManager, notifications). All transitions are serialized by one mutex, so
 * duplicate/simultaneous triggers cannot create two sessions or two foreground services.
 */
class SessionManager(
    private val ctx: Context,
    db: AppDatabase,
    private val scheduler: AlarmScheduler,
    private val controller: AlarmController,
    private val settings: SettingsStore,
) {
    private val dao = db.sessionDao()
    private val alarms = db.alarmDao()
    private val mutex = Mutex()

    companion object {
        const val STALE_AFTER_MS = 8 * 60 * 60 * 1000L
        const val SNOOZE_MS = 9 * 60 * 1000L
    }

    private suspend fun save(s: SessionEntity): SessionEntity { dao.update(s); return s }

    // ------------------------------------------------------------------ triggers

    suspend fun onAlarmTriggered(alarmId: Long, kind: String): Unit = mutex.withLock {
        val now = System.currentTimeMillis()
        val isTest = kind == AlarmReceiver.KIND_TEST
        val alarm: AlarmEntity? = if (isTest) testAlarm() else alarms.get(alarmId)
        if (alarm == null) return@withLock

        // Re-arm / disable the alarm no matter what happens next (even if this trigger is ignored).
        if (kind == AlarmReceiver.KIND_NORMAL) {
            if (!alarm.enabled) return@withLock // raced with the user disabling it
            controller.afterTrigger(alarm, now)
        }

        val active = dao.getActive()
        if (active != null) {
            // Duplicate trigger or a second alarm while one is running: keep the current session.
            if (SessionLogic.isRinging(active.state)) AlarmService.ring(ctx, active.id)
            return@withLock
        }
        if (kind == AlarmReceiver.KIND_BACKUP) {
            // Skip the Fajr backup if the user already completed this alarm in the last 4 hours.
            if (dao.completedSince(alarmId, now - 4 * 3600_000L) > 0) return@withLock
        }
        val s = SessionLogic.create(alarm, scheduled = now, now = now, isTest = isTest)
        val id = dao.insert(s)
        AlarmService.ring(ctx, id)
    }

    private suspend fun testAlarm(): AlarmEntity {
        val st = settings.current()
        return AlarmEntity(
            id = Defaults.TEST_ALARM_ID, label = "Test alarm", soundUri = st.defaultSound, volume = st.defaultVolume,
            vibrate = st.defaultVibrate, gradualVolume = st.defaultGradual, strictMode = st.defaultStrict,
            difficulty = st.defaultDifficulty, verificationEnabled = true, verifyMinutes = 1,
            verifyTimeoutSec = st.defaultVerifyTimeoutSec,
        )
    }

    // ------------------------------------------------------------------ unlock / puzzle

    suspend fun onScreenEvent(sessionId: Long, locked: Boolean): Unit = mutex.withLock {
        val s = dao.get(sessionId) ?: return@withLock
        val n = SessionLogic.onUnlockProgress(s, locked)
        if (n != s) save(n)
    }

    /** Called by the UI. While the keyguard is locked the puzzle is NOT started; it starts only once unlocked. */
    suspend fun onPuzzleVisible(sessionId: Long, locked: Boolean): Unit = mutex.withLock {
        var s = dao.get(sessionId) ?: return@withLock
        if (!SessionLogic.isRinging(s.state)) return@withLock
        s = SessionLogic.onUnlockProgress(s, locked)
        if (!locked) s = SessionLogic.markPuzzleShown(s, System.currentTimeMillis())
        save(s)
    }

    suspend fun move(sessionId: Long, index: Int): Boolean = mutex.withLock {
        val s = dao.get(sessionId) ?: return@withLock false
        val n = SessionLogic.move(s, index, System.currentTimeMillis()) ?: return@withLock false
        save(n)
        afterTransition(n)
        true
    }

    private suspend fun afterTransition(s: SessionEntity) {
        when (s.state) {
            AlarmState.VERIFICATION_PENDING.name -> {
                AlarmService.stop(ctx) // silence immediately
                startVerification(s)
            }
            AlarmState.COMPLETED.name -> finish(s)
            AlarmState.RINGING_AGAIN.name -> AlarmService.ring(ctx, s.id)
        }
    }

    private suspend fun startVerification(s: SessionEntity) {
        val v = save(SessionLogic.beginVerification(s))
        SessionLogic.nextCheckAt(v)?.let { scheduler.scheduleCheck(v.id, it) }
    }

    private fun finish(s: SessionEntity) {
        scheduler.cancelVerification(s.id)
        Notifications.cancelVerify(ctx)
        AlarmService.stop(ctx)
    }

    // ------------------------------------------------------------------ verification

    suspend fun onCheckDue(sessionId: Long): Unit = mutex.withLock {
        val s = dao.get(sessionId) ?: return@withLock
        if (s.state != AlarmState.VERIFICATION_IN_PROGRESS.name) return@withLock
        val n = SessionLogic.onCheckDue(s, System.currentTimeMillis())
        if (n == s) return@withLock
        save(n)
        scheduler.scheduleTimeout(n.id, n.challengeDeadline)
        Notifications.showVerify(ctx, n)
    }

    suspend fun answerText(sessionId: Long, text: String): Boolean = mutex.withLock {
        val s = dao.get(sessionId) ?: return@withLock false
        val c = com.wakeproof.app.domain.Challenge(s.challengeType, s.challengePrompt, s.challengeAnswer, s.challengeData)
        if (ChallengeGen.checkText(c, text)) { correct(s); true } else {
            if (s.challengeType.isNotEmpty()) save(SessionLogic.answerWrong(s))
            false
        }
    }

    /** For TAP and MINI challenges, where the UI itself verifies success. */
    suspend fun challengeSolvedByUi(sessionId: Long): Unit = mutex.withLock {
        dao.get(sessionId)?.let { correct(it) }
    }

    private suspend fun correct(s: SessionEntity) {
        val n = SessionLogic.answerCorrect(s, System.currentTimeMillis())
        if (n == s) return
        save(n)
        Notifications.cancelVerify(ctx)
        if (n.state == AlarmState.COMPLETED.name) finish(n) else {
            scheduler.cancelVerification(n.id) // drops this check's timeout
            SessionLogic.nextCheckAt(n)?.let { scheduler.scheduleCheck(n.id, it) }
        }
    }

    suspend fun wrongByUi(sessionId: Long): Unit = mutex.withLock {
        val s = dao.get(sessionId) ?: return@withLock
        save(SessionLogic.answerWrong(s))
    }

    suspend fun onTimeout(sessionId: Long): Unit = mutex.withLock {
        val s = dao.get(sessionId) ?: return@withLock
        val failed = SessionLogic.onTimeout(s, System.currentTimeMillis())
        if (failed == s) return@withLock
        save(failed)
        Notifications.cancelVerify(ctx)
        scheduler.cancelVerification(failed.id)
        val again = save(SessionLogic.reactivate(failed))
        AlarmService.ring(ctx, again.id)
    }

    // ------------------------------------------------------------------ dismissal paths

    suspend fun emergencyDismiss(sessionId: Long): Unit = mutex.withLock {
        val s = dao.get(sessionId) ?: return@withLock
        if (SessionLogic.isTerminal(s.state)) return@withLock
        val n = save(SessionLogic.emergency(s, System.currentTimeMillis()))
        finish(n)
    }

    /** Non-strict alarms only: stop without a puzzle. Counted as "interrupted", never as verified. */
    suspend fun dismissNonStrict(sessionId: Long, snooze: Boolean): Unit = mutex.withLock {
        val s = dao.get(sessionId) ?: return@withLock
        if (s.strict || SessionLogic.isTerminal(s.state)) return@withLock
        val n = save(SessionLogic.interrupt(s, System.currentTimeMillis(), if (snooze) "SNOOZED" else "DISMISSED"))
        finish(n)
        if (snooze && s.alarmId > 0) scheduler.scheduleSnooze(s.alarmId, System.currentTimeMillis() + SNOOZE_MS)
    }

    // ------------------------------------------------------------------ recovery

    /** Resume an interrupted session after reboot / process death / app start. */
    suspend fun recover(): Unit = mutex.withLock {
        val s = dao.getActive() ?: return@withLock
        val now = System.currentTimeMillis()
        if (now - s.triggerTime > STALE_AFTER_MS) {
            finish(save(SessionLogic.interrupt(s, now, "MISSED")))
            return@withLock
        }
        when {
            SessionLogic.isRinging(s.state) -> try { AlarmService.ring(ctx, s.id) } catch (_: Exception) { /* FGS start may be refused from background */ }
            s.state == AlarmState.VERIFICATION_PENDING.name -> startVerification(s)
            s.state == AlarmState.VERIFICATION_FAILED.name -> {
                val again = save(SessionLogic.reactivate(s)); AlarmService.ring(ctx, again.id)
            }
            s.state == AlarmState.VERIFICATION_IN_PROGRESS.name -> {
                if (s.challengeType.isNotEmpty()) {
                    if (now >= s.challengeDeadline) {
                        val failed = SessionLogic.onTimeout(s, now)
                        if (failed != s) { save(failed); val again = save(SessionLogic.reactivate(failed)); AlarmService.ring(ctx, again.id) }
                    } else scheduler.scheduleTimeout(s.id, s.challengeDeadline)
                } else {
                    val due = SessionLogic.nextCheckAt(s)
                    if (due != null) scheduler.scheduleCheck(s.id, maxOf(due, now + 1000))
                }
            }
        }
    }

    fun isDeviceLocked(): Boolean = ctx.getSystemService(KeyguardManager::class.java).isKeyguardLocked
}
