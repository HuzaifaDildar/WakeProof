package com.wakeproof.app

import android.content.Intent
import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeproof.app.data.AppSettings
import com.wakeproof.app.domain.AlarmState
import com.wakeproof.app.domain.SessionLogic
import com.wakeproof.app.domain.StatsCalc
import com.wakeproof.app.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm.recover() // re-arm alarms and resume any interrupted session
        setContent {
            val st by vm.settings.collectAsStateWithLifecycle()
            val mode = st?.theme ?: "DARK"
            val dark = isDarkMode(mode)
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            WakeProofTheme(mode) { AppRoot(vm, st) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppRoot(vm: MainViewModel, st: AppSettings?) {
    val ctx = LocalContext.current
    var route by rememberSaveable { mutableStateOf("splash") }
    var tab by rememberSaveable { mutableStateOf(0) }
    var editId by rememberSaveable { mutableStateOf(0L) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val alarms by vm.alarms.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val tick = rememberResumeTick()
    val missing = remember(tick) { Perms.missingCritical(ctx).size }

    // Splash until DataStore has loaded, then onboarding (first run) or home.
    LaunchedEffect(st != null) {
        if (st != null && route == "splash") {
            delay(1200)
            route = if (st.onboarded) "home" else "onboarding"
        }
    }

    // If an alarm is ringing (or a verification challenge is pending) opening the app shows the challenge.
    LaunchedEffect(active?.id, active?.state, active?.challengeType) {
        val a = active ?: return@LaunchedEffect
        val needsUi = SessionLogic.isRinging(a.state) ||
            (a.state == AlarmState.VERIFICATION_IN_PROGRESS.name && a.challengeType.isNotEmpty())
        if (needsUi) ctx.startActivity(
            Intent(ctx, AlarmActivity::class.java).putExtra(AlarmActivity.EXTRA_SESSION_ID, a.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
    }

    val settings = st ?: AppSettings()
    val stats = remember(sessions) { StatsCalc.compute(sessions, LocalDate.now(), ZoneId.systemDefault()) }

    fun openActive() {
        val a = active ?: return
        ctx.startActivity(Intent(ctx, AlarmActivity::class.java).putExtra(AlarmActivity.EXTRA_SESSION_ID, a.id))
    }

    when (route) {
        "splash" -> SplashScreen()
        "onboarding" -> OnboardingScreen(
            onTestAlarm = { vm.scheduleTestAlarm() },
            onDone = { vm.setPref(com.wakeproof.app.data.Keys.ONBOARDED, true); route = "home" },
        )
        "editor" -> {
            BackHandler { route = "home" }
            val existing = alarms.firstOrNull { it.id == editId }
            EditorScreen(
                existing = existing, defaults = settings,
                onSave = { vm.saveAlarm(it); route = "home" },
                onDelete = { vm.deleteAlarm(it); route = "home" },
                onBack = { route = "home" },
            )
        }
        else -> Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            floatingActionButton = {
                if (tab == 0) FloatingActionButton(onClick = { editId = 0L; route = "editor" }) { Icon(Icons.Filled.Add, "New alarm") }
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Filled.Alarm, null) }, label = { Text("Alarms") })
                    NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Filled.BarChart, null) }, label = { Text("Statistics") })
                    NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Filled.Settings, null) }, label = { Text("Settings") })
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (tab) {
                    0 -> HomeScreen(
                        alarms = alarms, active = active, stats = stats, missingPerms = missing,
                        onAdd = { editId = 0L; route = "editor" },
                        onEdit = { a ->
                            if (active?.alarmId == a.id) scope.launch { snack.showSnackbar("This alarm is active right now. Finish the wake-up session first.") }
                            else { editId = a.id; route = "editor" }
                        },
                        onToggle = { a, on -> vm.setEnabled(a.id, on) },
                        onOpenActive = { openActive() },
                        onOpenSettings = { tab = 2 },
                    )
                    1 -> StatsScreen(stats, sessions, settings.prayedDates)
                    else -> SettingsScreen(vm, settings)
                }
            }
        }
    }
}
