package com.wakeproof.app

import android.app.Application
import com.wakeproof.app.alarm.AlarmController
import com.wakeproof.app.alarm.AlarmScheduler
import com.wakeproof.app.alarm.Notifications
import com.wakeproof.app.alarm.SessionManager
import com.wakeproof.app.data.AppDatabase
import com.wakeproof.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class WakeProofApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db: AppDatabase by lazy { AppDatabase.build(this) }
    val settings: SettingsStore by lazy { SettingsStore(this) }
    val scheduler: AlarmScheduler by lazy { AlarmScheduler(this) }
    val controller: AlarmController by lazy { AlarmController(db, scheduler, settings) }
    val sessions: SessionManager by lazy { SessionManager(this, db, scheduler, controller, settings) }

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannels(this)
    }
}
