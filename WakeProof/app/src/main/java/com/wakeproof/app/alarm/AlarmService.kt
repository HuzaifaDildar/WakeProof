package com.wakeproof.app.alarm

import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.wakeproof.app.WakeProofApp
import com.wakeproof.app.data.SessionEntity
import com.wakeproof.app.domain.SessionLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Foreground (mediaPlayback) service that owns alarm audio, vibration and volume enforcement.
 * Its lifetime is tied to the persisted session state: it plays only while the session is in a
 * ringing state and shuts itself down the moment the state leaves that set (puzzle solved,
 * emergency dismissal, etc.). Re-delivered start commands for the same session are no-ops, so a
 * duplicate trigger can never create a second player.
 */
class AlarmService : Service() {
    companion object {
        const val ACTION_RING = "com.wakeproof.app.RING"
        const val ACTION_STOP = "com.wakeproof.app.STOP"
        const val EXTRA_SESSION = "session_id"

        fun ring(ctx: Context, sessionId: Long) {
            val i = Intent(ctx, AlarmService::class.java).setAction(ACTION_RING).putExtra(EXTRA_SESSION, sessionId)
            ContextCompat.startForegroundService(ctx, i)
        }

        fun stop(ctx: Context) {
            // Plain startService is not allowed to start a stopped service from background; stopService is.
            ctx.stopService(Intent(ctx, AlarmService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null
    private var observeJob: Job? = null
    private var enforceJob: Job? = null
    private var rampJob: Job? = null
    private var currentId = 0L
    private var strict = false
    private var origVolume = -1
    private var targetVolume = 0
    private var volumeObserver: ContentObserver? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var focusRequest: AudioFocusRequest? = null
    private lateinit var audio: AudioManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AudioManager::class.java)
        Notifications.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val reqId = intent?.getLongExtra(EXTRA_SESSION, 0L) ?: 0L
        // Must go foreground immediately (5 s rule) with a generic notification.
        startForeground(
            Notifications.ID_RING, Notifications.ringing(this, null, reqId),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
        val app = application as WakeProofApp
        scope.launch {
            val dao = app.db.sessionDao()
            val s = (if (reqId != 0L) dao.get(reqId) else dao.getActive())
            if (s == null || !SessionLogic.isRinging(s.state)) { shutdown(); return@launch }
            if (currentId == s.id && player != null) return@launch // duplicate start: already ringing
            if (currentId != 0L) releaseResources()               // different session: restart cleanly
            begin(s)
        }
        return START_STICKY // if the system kills us mid-alarm, it restarts and resumes from the DB
    }

    private fun begin(s: SessionEntity) {
        val app = application as WakeProofApp
        currentId = s.id
        strict = s.strict

        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WakeProof:alarm").apply { acquire(4 * 60 * 60 * 1000L) }

        // --- audio focus + volume ---
        focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(Sounds.alarmAttrs).setAcceptsDelayedFocusGain(false).build()
        audio.requestAudioFocus(focusRequest!!)

        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        origVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        // Respect the user's configured (safe) level: never forced to maximum.
        targetVolume = (max * s.volume / 100f).roundToInt().coerceIn(1, max)
        setAlarmVolume(targetVolume)

        try {
            player = Sounds.createPlayer(this, s.soundUri).also {
                it.setOnErrorListener { mp, _, _ -> try { mp.reset() } catch (_: Exception) {}; false }
                if (s.gradual) it.setVolume(0.15f, 0.15f)
                it.start()
            }
        } catch (_: Exception) { /* vibration + notification still alert the user */ }

        if (s.gradual) rampJob = scope.launch {
            val steps = 30
            for (i in 1..steps) { delay(1000); player?.setVolume(0.15f + 0.85f * i / steps, 0.15f + 0.85f * i / steps) }
        }

        if (s.vibrate) startVibration()
        registerVolumeWatchers()
        registerScreenReceiver()

        // Audio lifetime follows persisted state.
        observeJob = scope.launch {
            app.db.sessionDao().observe(s.id).collect { cur ->
                if (cur == null || !SessionLogic.isRinging(cur.state)) shutdown()
                else getSystemService(android.app.NotificationManager::class.java)
                    .notify(Notifications.ID_RING, Notifications.ringing(this@AlarmService, cur, cur.id))
            }
        }
    }

    private fun setAlarmVolume(v: Int) {
        try { audio.setStreamVolume(AudioManager.STREAM_ALARM, v, 0) } catch (_: SecurityException) {}
    }

    /** Strict mode: if the alarm stream is turned down (or muted) while ringing, restore the configured level. */
    private fun enforceVolume() {
        if (!strict) return
        if (audio.getStreamVolume(AudioManager.STREAM_ALARM) < targetVolume) setAlarmVolume(targetVolume)
    }

    private fun registerVolumeWatchers() {
        volumeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = enforceVolume()
        }.also { contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, it) }
        // Belt and braces: some OEMs don't notify observers for stream changes.
        enforceJob = scope.launch { while (isActive) { delay(1000); enforceVolume() } }
    }

    private fun registerScreenReceiver() {
        val app = application as WakeProofApp
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
                val id = currentId
                if (id != 0L) app.appScope.launch { app.sessions.onScreenEvent(id, locked) }
            }
        }
        val f = IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) }
        ContextCompat.registerReceiver(this, screenReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    @Suppress("DEPRECATION")
    private fun startVibration() {
        vibrator = getSystemService(Vibrator::class.java)
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
    }

    private fun releaseResources() {
        observeJob?.cancel(); enforceJob?.cancel(); rampJob?.cancel()
        observeJob = null; enforceJob = null; rampJob = null
        player?.let { try { it.stop() } catch (_: Exception) {}; it.release() }
        player = null
        vibrator?.cancel()
        volumeObserver?.let { contentResolver.unregisterContentObserver(it) }; volumeObserver = null
        screenReceiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }; screenReceiver = null
        // Restore the audio settings we changed.
        if (origVolume >= 0) { setAlarmVolume(origVolume); origVolume = -1 }
        focusRequest?.let { audio.abandonAudioFocusRequest(it) }; focusRequest = null
        wakeLock?.let { if (it.isHeld) it.release() }; wakeLock = null
        currentId = 0L
    }

    private fun shutdown() {
        releaseResources()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseResources()
        scope.cancel()
        super.onDestroy()
    }
    // Intentionally no onTaskRemoved handling: swiping the app away must not stop a ringing alarm.
}
