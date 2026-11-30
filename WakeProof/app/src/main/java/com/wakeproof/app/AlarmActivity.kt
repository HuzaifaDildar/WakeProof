package com.wakeproof.app

import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color as AColor
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.wakeproof.app.ui.AlarmRoot
import com.wakeproof.app.ui.AlarmViewModel
import com.wakeproof.app.ui.WakeProofTheme
import kotlinx.coroutines.launch

/**
 * Shows over the lock screen but never replaces it: the puzzle is only rendered once the keyguard is
 * unlocked with the user's own PIN/pattern/password/biometric.
 */
class AlarmActivity : ComponentActivity() {
    companion object { const val EXTRA_SESSION_ID = "session_id" }

    private val vm: AlarmViewModel by viewModels()
    private lateinit var keyguard: KeyguardManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        keyguard = getSystemService(KeyguardManager::class.java)
        val style = SystemBarStyle.dark(AColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        resolve(intent)
        setContent {
            WakeProofTheme("DARK") {
                AlarmRoot(
                    vm = vm,
                    isLocked = { keyguard.isKeyguardLocked },
                    requestUnlock = {
                        // Hands off to Android's own authentication UI. The alarm keeps ringing meanwhile.
                        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {})
                    },
                    onLeave = { finish() },
                    onContinue = {
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resolve(intent)
    }

    private fun resolve(i: Intent) {
        lifecycleScope.launch {
            val app = application as WakeProofApp
            val id = i.getLongExtra(EXTRA_SESSION_ID, 0L).takeIf { it != 0L } ?: app.db.sessionDao().getActive()?.id
            if (id == null) finish() else vm.sessionId.value = id
        }
    }

    // Strict Mode: hardware volume keys do nothing while ringing (volume is also restored by the service).
    private fun isVolumeKey(k: Int) = k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        if (isVolumeKey(keyCode) && vm.strictRinging) true else super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (isVolumeKey(keyCode) && vm.strictRinging) true else super.onKeyUp(keyCode, event)
}
