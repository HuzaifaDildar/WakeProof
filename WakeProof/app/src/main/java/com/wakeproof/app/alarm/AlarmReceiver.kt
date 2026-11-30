package com.wakeproof.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wakeproof.app.WakeProofApp
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_TRIGGER = "com.wakeproof.app.TRIGGER"
        const val ACTION_VERIFY_CHECK = "com.wakeproof.app.VERIFY_CHECK"
        const val ACTION_VERIFY_TIMEOUT = "com.wakeproof.app.VERIFY_TIMEOUT"
        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_SESSION_ID = "session_id"
        const val EXTRA_KIND = "kind"
        const val KIND_NORMAL = "NORMAL"
        const val KIND_BACKUP = "BACKUP"
        const val KIND_SNOOZE = "SNOOZE"
        const val KIND_TEST = "TEST"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as WakeProofApp
        val pending = goAsync()
        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, 0L)
        val sessionId = intent.getLongExtra(EXTRA_SESSION_ID, 0L)
        val kind = intent.getStringExtra(EXTRA_KIND) ?: KIND_NORMAL
        app.appScope.launch {
            try {
                when (intent.action) {
                    ACTION_TRIGGER -> app.sessions.onAlarmTriggered(alarmId, kind)
                    ACTION_VERIFY_CHECK -> app.sessions.onCheckDue(sessionId)
                    ACTION_VERIFY_TIMEOUT -> app.sessions.onTimeout(sessionId)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
