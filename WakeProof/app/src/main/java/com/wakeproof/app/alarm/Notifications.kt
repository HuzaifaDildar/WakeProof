package com.wakeproof.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.wakeproof.app.AlarmActivity
import com.wakeproof.app.R
import com.wakeproof.app.data.SessionEntity
import com.wakeproof.app.domain.AlarmState

object Notifications {
    const val CH_RING = "wakeproof_ring"
    const val CH_VERIFY = "wakeproof_verify"
    const val ID_RING = 1001
    const val ID_VERIFY = 1002

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val ring = NotificationChannel(CH_RING, "Ringing alarm", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Shown while an alarm is ringing. Audio is played by the alarm service."
            setSound(null, null); enableVibration(false); setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val verify = NotificationChannel(CH_VERIFY, "Wake-up verification", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Asks you to prove you are still awake after the alarm is silenced."
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
            enableVibration(true); vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 500)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannels(listOf(ring, verify))
    }

    fun openIntent(ctx: Context, sessionId: Long): PendingIntent {
        val i = Intent(ctx, AlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(AlarmActivity.EXTRA_SESSION_ID, sessionId)
        return PendingIntent.getActivity(ctx, 77, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun ringText(s: SessionEntity?): String = when (s?.state) {
        AlarmState.WAITING_FOR_UNLOCK.name -> "Unlock your phone, then open WakeProof to solve the puzzle."
        AlarmState.WAITING_FOR_PUZZLE.name, AlarmState.PUZZLE_IN_PROGRESS.name -> "Tap to continue the puzzle. The alarm stops when you solve it."
        AlarmState.RINGING_AGAIN.name -> "Verification failed. Solve a new puzzle to silence the alarm."
        else -> "Alarm ringing. Unlock your phone and solve the puzzle to stop it."
    }

    /** No snooze/dismiss actions are ever added: the notification only opens the challenge. */
    fun ringing(ctx: Context, s: SessionEntity?, sessionId: Long): Notification {
        val title = s?.label?.takeIf { it.isNotBlank() } ?: "WakeProof alarm"
        val pi = openIntent(ctx, sessionId)
        return NotificationCompat.Builder(ctx, CH_RING)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(title)
            .setContentText(ringText(s))
            .setStyle(NotificationCompat.BigTextStyle().bigText(ringText(s)))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
    }

    fun showVerify(ctx: Context, s: SessionEntity) {
        ensureChannels(ctx)
        val pi = openIntent(ctx, s.id)
        val n = NotificationCompat.Builder(ctx, CH_VERIFY)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle("Still awake? Prove it.")
            .setContentText("Open WakeProof within ${s.verifyTimeoutSec}s or the alarm will ring again.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter(s.verifyTimeoutSec * 1000L + 2000L)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        try { ctx.getSystemService(NotificationManager::class.java).notify(ID_VERIFY, n) } catch (_: SecurityException) {}
    }

    fun cancelVerify(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).cancel(ID_VERIFY)
    }
}
