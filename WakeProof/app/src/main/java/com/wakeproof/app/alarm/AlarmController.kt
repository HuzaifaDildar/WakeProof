package com.wakeproof.app.alarm

import com.wakeproof.app.data.AlarmEntity
import com.wakeproof.app.data.AppDatabase
import com.wakeproof.app.data.AppSettings
import com.wakeproof.app.data.SettingsStore
import com.wakeproof.app.domain.CalcMethod
import com.wakeproof.app.domain.Cities
import com.wakeproof.app.domain.PrayerTimes
import com.wakeproof.app.domain.ScheduleCalc
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Alarm CRUD + (re)scheduling. Everything here works offline. */
class AlarmController(
    private val db: AppDatabase,
    private val scheduler: AlarmScheduler,
    private val settings: SettingsStore,
) {
    private val dao = db.alarmDao()

    /** Returns the alarm time for a date: fixed time, or computed Fajr + offset for Fajr alarms. */
    fun timeFor(alarm: AlarmEntity, s: AppSettings): (LocalDate) -> LocalTime = { date ->
        if (alarm.fajrMode) {
            val f = PrayerTimes.forCity(date, Cities.of(s.fajrCity), CalcMethod.of(s.fajrMethod)).fajr
            (f ?: LocalTime.of(alarm.hour, alarm.minute)).plusMinutes(alarm.fajrOffsetMin.toLong())
        } else LocalTime.of(alarm.hour, alarm.minute)
    }

    suspend fun computeNext(alarm: AlarmEntity, after: Long = System.currentTimeMillis()): Long? {
        val s = settings.current()
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(after), zone)
        return ScheduleCalc.next(now, alarm.repeatDays, timeFor(alarm, s))?.toInstant()?.toEpochMilli()
    }

    suspend fun scheduleOne(alarm: AlarmEntity, after: Long = System.currentTimeMillis()) {
        if (!alarm.enabled) {
            scheduler.cancelAlarm(alarm.id)
            dao.update(alarm.copy(nextTrigger = 0))
            return
        }
        val next = computeNext(alarm, after) ?: return
        scheduler.scheduleAlarm(alarm.id, next)
        dao.update(alarm.copy(nextTrigger = next))
        if (alarm.fajrMode && alarm.fajrBackup) scheduleFajrBackup(alarm, next) else scheduler.cancelBackup(alarm.id)
    }

    private suspend fun scheduleFajrBackup(alarm: AlarmEntity, fajrAt: Long) {
        val s = settings.current()
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(fajrAt).atZone(zone).toLocalDate()
        val sunrise = PrayerTimes.forCity(date, Cities.of(s.fajrCity), CalcMethod.of(s.fajrMethod)).sunrise ?: return
        val at = ZonedDateTime.of(date, sunrise, zone).minusMinutes(s.fajrBackupMinBeforeSunrise.toLong()).toInstant().toEpochMilli()
        if (at > fajrAt + 60_000) scheduler.scheduleBackup(alarm.id, at) else scheduler.cancelBackup(alarm.id)
    }

    suspend fun save(alarm: AlarmEntity): Long {
        val id = if (alarm.id == 0L) dao.insert(alarm) else { dao.update(alarm); alarm.id }
        dao.get(id)?.let { scheduleOne(it) }
        return id
    }

    suspend fun delete(id: Long) {
        scheduler.cancelAlarm(id)
        dao.delete(id)
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) {
        val a = dao.get(id) ?: return
        scheduleOne(a.copy(enabled = enabled))
    }

    /** Called after an alarm fired: repeating alarms are re-armed, one-shot alarms switch themselves off. */
    suspend fun afterTrigger(alarm: AlarmEntity, firedAt: Long) {
        if (alarm.repeatDays == 0) {
            dao.update(alarm.copy(enabled = false, nextTrigger = 0))
            scheduler.cancelBackup(alarm.id)
        } else scheduleOne(alarm, after = maxOf(firedAt, System.currentTimeMillis()) + 1000)
    }

    /** Boot / time-change / app-update recovery. */
    suspend fun rescheduleAll() {
        for (a in dao.getAll()) if (a.enabled) scheduleOne(a) else scheduler.cancelAlarm(a.id)
    }
}
