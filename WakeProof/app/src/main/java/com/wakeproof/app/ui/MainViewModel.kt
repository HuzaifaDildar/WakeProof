package com.wakeproof.app.ui

import android.app.Application
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wakeproof.app.WakeProofApp
import com.wakeproof.app.data.AlarmEntity
import com.wakeproof.app.data.AppSettings
import com.wakeproof.app.data.SessionEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val a = app as WakeProofApp

    val alarms: StateFlow<List<AlarmEntity>> =
        a.db.alarmDao().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val sessions: StateFlow<List<SessionEntity>> =
        a.db.sessionDao().observeAllReal().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val active: StateFlow<SessionEntity?> =
        a.db.sessionDao().observeActive().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** null until DataStore has loaded (so the splash never flashes the wrong first screen). */
    val settings: StateFlow<AppSettings?> =
        a.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun saveAlarm(alarm: AlarmEntity) { a.appScope.launch { a.controller.save(alarm) } }
    fun deleteAlarm(id: Long) { a.appScope.launch { a.controller.delete(id) } }
    fun setEnabled(id: Long, enabled: Boolean) { a.appScope.launch { a.controller.setEnabled(id, enabled) } }

    fun <T> setPref(key: Preferences.Key<T>, value: T) { viewModelScope.launch { a.settings.set(key, value) } }

    /** Schedules a real test alarm 10 seconds from now so you can lock the phone and watch it ring. */
    fun scheduleTestAlarm() { a.scheduler.scheduleTest(System.currentTimeMillis() + 10_000) }

    fun recover() { a.appScope.launch { a.controller.rescheduleAll(); a.sessions.recover() } }

    fun markFajrPrayed() { viewModelScope.launch { a.settings.addPrayedDate(LocalDate.now().toString()) } }
}
