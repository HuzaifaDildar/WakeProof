package com.wakeproof.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.wakeproof.app.MainActivity

class AlarmScheduler(private val ctx: Context) {
    private val am: AlarmManager = ctx.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()

    private fun op(action: String, code: Int, alarmId: Long = 0, sessionId: Long = 0, kind: String = AlarmReceiver.KIND_NORMAL): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java).setAction(action)
            .putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
            .putExtra(AlarmReceiver.EXTRA_SESSION_ID, sessionId)
            .putExtra(AlarmReceiver.EXTRA_KIND, kind)
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun showIntent(): PendingIntent =
        PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    /** User-visible alarm (shows in the system "next alarm" UI and is exempt from Doze deferral). */
    private fun setAlarmClock(time: Long, pi: PendingIntent) {
        try {
            if (canScheduleExact()) am.setAlarmClock(AlarmManager.AlarmClockInfo(time, showIntent()), pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        }
    }

    private fun setExactIdle(time: Long, pi: PendingIntent) {
        try {
            if (canScheduleExact()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        }
    }

    // ---- alarms ----
    fun scheduleAlarm(alarmId: Long, at: Long) =
        setAlarmClock(at, op(AlarmReceiver.ACTION_TRIGGER, alarmId.toInt(), alarmId = alarmId))

    fun cancelAlarm(alarmId: Long) {
        am.cancel(op(AlarmReceiver.ACTION_TRIGGER, alarmId.toInt(), alarmId = alarmId))
        am.cancel(op(AlarmReceiver.ACTION_TRIGGER, BACKUP_BASE + alarmId.toInt(), alarmId = alarmId, kind = AlarmReceiver.KIND_BACKUP))
    }

    fun scheduleBackup(alarmId: Long, at: Long) =
        setExactIdle(at, op(AlarmReceiver.ACTION_TRIGGER, BACKUP_BASE + alarmId.toInt(), alarmId = alarmId, kind = AlarmReceiver.KIND_BACKUP))

    fun cancelBackup(alarmId: Long) =
        am.cancel(op(AlarmReceiver.ACTION_TRIGGER, BACKUP_BASE + alarmId.toInt(), alarmId = alarmId, kind = AlarmReceiver.KIND_BACKUP))

    fun scheduleSnooze(alarmId: Long, at: Long) =
        setAlarmClock(at, op(AlarmReceiver.ACTION_TRIGGER, SNOOZE_BASE + alarmId.toInt(), alarmId = alarmId, kind = AlarmReceiver.KIND_SNOOZE))

    fun scheduleTest(at: Long) =
        setAlarmClock(at, op(AlarmReceiver.ACTION_TRIGGER, TEST_CODE, alarmId = com.wakeproof.app.data.Defaults.TEST_ALARM_ID, kind = AlarmReceiver.KIND_TEST))

    // ---- verification ----
    fun scheduleCheck(sessionId: Long, at: Long) =
        setExactIdle(at, op(AlarmReceiver.ACTION_VERIFY_CHECK, CHECK_BASE + sessionId.toInt(), sessionId = sessionId))

    fun scheduleTimeout(sessionId: Long, at: Long) =
        setExactIdle(at, op(AlarmReceiver.ACTION_VERIFY_TIMEOUT, TIMEOUT_BASE + sessionId.toInt(), sessionId = sessionId))

    fun cancelVerification(sessionId: Long) {
        am.cancel(op(AlarmReceiver.ACTION_VERIFY_CHECK, CHECK_BASE + sessionId.toInt(), sessionId = sessionId))
        am.cancel(op(AlarmReceiver.ACTION_VERIFY_TIMEOUT, TIMEOUT_BASE + sessionId.toInt(), sessionId = sessionId))
    }

    companion object {
        const val BACKUP_BASE = 100_000
        const val SNOOZE_BASE = 200_000
        const val CHECK_BASE = 300_000
        const val TIMEOUT_BASE = 400_000
        const val TEST_CODE = 99
    }
}
