package com.wakeproof.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wakeproof.app.WakeProofApp
import kotlinx.coroutines.launch

/** Re-arms every enabled alarm after reboot, app update, clock or timezone change; resumes active sessions. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as WakeProofApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                app.controller.rescheduleAll()
                app.sessions.recover()
            } finally {
                pending.finish()
            }
        }
    }
}
