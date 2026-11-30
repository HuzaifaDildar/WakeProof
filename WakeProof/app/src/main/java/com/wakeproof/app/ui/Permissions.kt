package com.wakeproof.app.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.wakeproof.app.WakeProofApp

data class PermItem(val title: String, val why: String, val granted: Boolean, val critical: Boolean, val fixLabel: String, val fix: (Context) -> Unit)

object Perms {
    private fun launch(ctx: Context, i: Intent) {
        try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) {
            try { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        }
    }

    fun notificationsGranted(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 33)
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        else NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    fun items(ctx: Context): List<PermItem> {
        val app = ctx.applicationContext as WakeProofApp
        val pm = ctx.getSystemService(PowerManager::class.java)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val list = mutableListOf<PermItem>()
        list += PermItem(
            "Notifications", "Shows the ringing alarm and the wake-up check, and opens the puzzle from the lock screen.",
            notificationsGranted(ctx), true, "Open settings",
        ) { c ->
            launch(c, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
        }
        list += PermItem(
            "Exact alarms", "Lets Android fire your alarm at the exact minute, even in Doze mode.",
            app.scheduler.canScheduleExact(), true, "Allow",
        ) { c ->
            if (Build.VERSION.SDK_INT >= 31) launch(c, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${c.packageName}")))
        }
        list += PermItem(
            "Full-screen alerts", "Lets the alarm light up the screen over the lock screen. Without it you must tap the notification.",
            if (Build.VERSION.SDK_INT >= 34) nm.canUseFullScreenIntent() else true, false, "Allow",
        ) { c ->
            if (Build.VERSION.SDK_INT >= 34) launch(c, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${c.packageName}")))
        }
        list += PermItem(
            "Unrestricted battery", "Prevents aggressive battery managers from killing the alarm service. Strongly recommended.",
            pm.isIgnoringBatteryOptimizations(ctx.packageName), false, "Open settings",
        ) { c -> launch(c, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        return list
    }

    fun missingCritical(ctx: Context) = items(ctx).filter { it.critical && !it.granted }
}

object OemGuide {
    fun text(manufacturer: String): String {
        val m = manufacturer.lowercase()
        return when {
            "samsung" in m -> "Samsung: Settings → Battery → Background usage limits → turn off \"Put unused apps to sleep\" and add WakeProof to \"Never sleeping apps\". Then App info → Battery → Unrestricted."
            "xiaomi" in m || "redmi" in m || "poco" in m -> "Xiaomi/Redmi/POCO: App info → Battery saver → \"No restrictions\"; Security app → Permissions → Autostart → enable WakeProof; also allow \"Display pop-up windows while running in the background\" and \"Show on Lock screen\"."
            "oppo" in m -> "Oppo: Settings → Battery → App battery management → WakeProof → Allow background activity and auto-launch. App info → Battery usage → Allow."
            "realme" in m -> "Realme: Settings → Battery → App battery management → WakeProof → Allow background activity; Settings → Apps → Auto launch → enable WakeProof."
            "vivo" in m || "iqoo" in m -> "Vivo: Settings → Battery → Background power consumption → WakeProof → Allow high background power; i Manager → Apps → Autostart → enable WakeProof."
            "huawei" in m || "honor" in m -> "Huawei/Honor: Settings → Battery → App launch → WakeProof → Manage manually: enable Auto-launch, Secondary launch and Run in background."
            else -> "Open Settings → Apps → WakeProof → Battery and choose Unrestricted. Some manufacturers also have an \"Autostart\" or \"Protected apps\" list: enable WakeProof there."
        }
    }
}
