package com.wakeproof.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


@Composable
fun SplashScreen() {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, androidx.compose.animation.core.tween(900)) }
    Box(Modifier.fillMaxSize().background(WpBg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(a.value).scale(0.8f + 0.2f * a.value)) {
            Box(
                Modifier.size(112.dp).clip(CircleShape).background(Brush.linearGradient(listOf(WpAccent, WpIndigo))),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Alarm, null, Modifier.size(60.dp), tint = WpText) }
            Spacer(Modifier.height(24.dp))
            Text("WakeProof", color = WpText, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text("Don't just wake up. Stay awake.", color = WpMuted, fontSize = 14.sp)
        }
    }
}

private data class Page(val title: String, val body: String)

private val PAGES = listOf(
    Page("Why normal alarms fail", "Half-asleep, you can dismiss an alarm without remembering it. Then you fall back asleep — and your alarm has already done its job as far as your phone is concerned."),
    Page("Prove you're awake", "To stop a WakeProof alarm you unlock your phone and solve a sliding-tile puzzle. A new, solvable puzzle is generated every time, with no skip and no auto-solve."),
    Page("Strict Mode", "In Strict Mode there is no snooze or dismiss button. Pressing the power button, Home or Back won't stop the alarm, and your configured volume is restored if you turn it down. You always keep a press-and-hold emergency stop."),
    Page("Anti-Sleep Verification", "After the puzzle the alarm goes quiet, but you're not done. At random moments you'll get a quick challenge. Miss one within the time limit and the alarm rings again with a harder-to-ignore new puzzle."),
    Page("What Android won't allow", "No normal app can stop you powering off, force-stopping or uninstalling it, or changing permissions. Some phone brands also kill background apps. WakeProof is honest about this and shows you how to make it as reliable as possible."),
)

@Composable
fun OnboardingScreen(onTestAlarm: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var page by rememberSaveable { mutableStateOf(0) }
    val last = PAGES.size
    val tick = rememberResumeTick()
    val perms = remember(tick) { Perms.items(ctx) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            if (page < last) {
                Text("${page + 1} / ${last + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Text(PAGES[page].title, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                Text(PAGES[page].body, fontSize = 17.sp, lineHeight = 26.sp)
            } else {
                Text("${last + 1} / ${last + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Get ready", fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                Text("Check that your phone is set up to ring reliably. Each item explains why it's needed.", Modifier.padding(vertical = 10.dp))
                perms.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (p.granted) Icons.Filled.CheckCircle else Icons.Filled.Warning, null, tint = if (p.granted) WpSuccess else WpWarning)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, fontWeight = FontWeight.Medium)
                            Text(p.why, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!p.granted) TextButton(onClick = {
                            if (p.title == "Notifications" && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else p.fix(ctx)
                        }) { Text(p.fixLabel) }
                    }
                }
                Text("Your phone (${Build.MANUFACTURER}): " + OemGuide.text(Build.MANUFACTURER), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                OutlinedButton(onClick = onTestAlarm, Modifier.fillMaxWidth().padding(top = 14.dp)) { Text("Ring a test alarm in 10 seconds") }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (page > 0) page-- }, enabled = page > 0) { Text("Back") }
            Button(onClick = { if (page < last) page++ else onDone() }) { Text(if (page < last) "Next" else "Start using WakeProof") }
        }
    }
}
