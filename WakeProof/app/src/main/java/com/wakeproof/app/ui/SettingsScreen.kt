package com.wakeproof.app.ui

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeproof.app.alarm.Sounds
import com.wakeproof.app.data.AppSettings
import com.wakeproof.app.data.Keys
import com.wakeproof.app.domain.CalcMethod
import com.wakeproof.app.domain.Cities
import com.wakeproof.app.domain.Difficulty

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel, s: AppSettings) {
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    val perms = remember(tick) { Perms.items(ctx) }
    var showSound by remember { mutableStateOf(false) }
    var showCity by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.Bold)

        SectionTitle("APPEARANCE")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("DARK" to "Dark", "LIGHT" to "Light", "SYSTEM" to "System").forEach { (k, l) ->
                FilterChip(selected = s.theme == k, onClick = { vm.setPref(Keys.THEME, k) }, label = { Text(l) })
            }
        }

        SectionTitle("ALARM DEFAULTS")
        OutlinedButton(onClick = { showSound = true }, Modifier.fillMaxWidth()) { Text("Default sound: " + Sounds.titleOf(ctx, s.defaultSound)) }
        Text("Default volume: ${s.defaultVolume}% of device alarm level", Modifier.padding(top = 8.dp))
        var vol by remember(s.defaultVolume) { mutableFloatStateOf(s.defaultVolume.toFloat()) }
        Slider(vol, { vol = it }, valueRange = 10f..100f, onValueChangeFinished = { vm.setPref(Keys.VOLUME, vol.toInt()) })
        Text("Default puzzle difficulty")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Difficulty.entries.forEach { d -> FilterChip(selected = s.defaultDifficulty == d.name, onClick = { vm.setPref(Keys.DIFF, d.name) }, label = { Text(d.label) }) }
        }
        SwitchRow("Strict Mode by default", null, s.defaultStrict) { vm.setPref(Keys.STRICT, it) }
        Text("Default verification duration", Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15, 20, 30).forEach { m -> FilterChip(selected = s.defaultVerifyMinutes == m, onClick = { vm.setPref(Keys.VERIFY_MIN, m) }, label = { Text("$m min") }) }
        }
        Text("Default response time per check", Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 30, 45, 60).forEach { t -> FilterChip(selected = s.defaultVerifyTimeoutSec == t, onClick = { vm.setPref(Keys.TIMEOUT, t) }, label = { Text("$t s") }) }
        }
        SwitchRow("Vibration by default", null, s.defaultVibrate) { vm.setPref(Keys.VIBRATE, it) }
        SwitchRow("Gradual volume by default", null, s.defaultGradual) { vm.setPref(Keys.GRADUAL, it) }
        SwitchRow("Haptic feedback in puzzle", null, s.puzzleHaptics) { vm.setPref(Keys.HAPTICS, it) }

        SectionTitle("FAJR MODE")
        OutlinedButton(onClick = { showCity = true }, Modifier.fillMaxWidth()) { Text("City: " + Cities.of(s.fajrCity).name) }
        Text("Calculation method", Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CalcMethod.entries.forEachIndexed { i, m -> FilterChip(selected = s.fajrMethod == i, onClick = { vm.setPref(Keys.METHOD, i) }, label = { Text(m.label) }) }
        }
        Text("Backup alarm: ${s.fajrBackupMinBeforeSunrise} min before sunrise", Modifier.padding(top = 8.dp))
        var bk by remember(s.fajrBackupMinBeforeSunrise) { mutableFloatStateOf(s.fajrBackupMinBeforeSunrise.toFloat()) }
        Slider(bk, { bk = it }, valueRange = 5f..60f, steps = 10, onValueChangeFinished = { vm.setPref(Keys.BACKUP_MIN, bk.toInt()); vm.recover() })
        Text("Times are computed on-device (no internet). Verify against your local mosque or authority; accuracy is typically within a few minutes.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionTitle("PERMISSIONS & RELIABILITY")
        perms.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (p.granted) Icons.Filled.CheckCircle else Icons.Filled.Warning, null, tint = if (p.granted) WpSuccess else if (p.critical) WpAlarm else WpWarning)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.title + if (p.critical) "" else " (recommended)", fontWeight = FontWeight.Medium)
                    Text(p.why, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!p.granted) TextButton(onClick = { p.fix(ctx) }) { Text(p.fixLabel) }
            }
        }
        Card(Modifier.fillMaxWidth().padding(top = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(14.dp)) {
                Text("Battery optimization guidance (${Build.MANUFACTURER})", fontWeight = FontWeight.SemiBold)
                Text(OemGuide.text(Build.MANUFACTURER), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }

        SectionTitle("TEST")
        Button(onClick = { vm.scheduleTestAlarm() }, Modifier.fillMaxWidth()) { Text("Ring a test alarm in 10 seconds") }
        Text("Lock your phone after tapping to test the real lock-screen flow. The test uses your default settings and a 1-minute verification.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionTitle("ABOUT & PRIVACY")
        Text("All data (alarms, sessions, statistics, settings) is stored only on this device. WakeProof has no accounts, no analytics SDK, no ads and does not use the internet.",
            fontSize = 13.sp)
        TextButton(onClick = { showAbout = true }) { Text("About WakeProof & limitations") }
        Spacer(Modifier.height(24.dp))
    }

    if (showSound) SoundPickerDialog(s.defaultSound, { vm.setPref(Keys.SOUND, it); showSound = false }, { showSound = false })
    if (showCity) AlertDialog(
        onDismissRequest = { showCity = false },
        confirmButton = { TextButton(onClick = { showCity = false }) { Text("Close") } },
        title = { Text("Fajr city") },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                itemsIndexed(Cities.ALL) { i, c ->
                    Row(Modifier.fillMaxWidth().clickable { vm.setPref(Keys.CITY, i); vm.recover(); showCity = false }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = s.fajrCity == i, onClick = { vm.setPref(Keys.CITY, i); vm.recover(); showCity = false })
                        Text(c.name)
                    }
                }
            }
        },
    )
    if (showAbout) AlertDialog(
        onDismissRequest = { showAbout = false },
        confirmButton = { TextButton(onClick = { showAbout = false }) { Text("OK") } },
        title = { Text("WakeProof 1.0.0") },
        text = { Text(LIMITATIONS, fontSize = 13.sp, modifier = Modifier.verticalScroll(rememberScrollState())) },
    )
}

const val LIMITATIONS =
    "Don't just wake up. Stay awake.\n\n" +
        "WakeProof uses only standard Android APIs. Android does not allow any normal app to prevent: powering off the phone, " +
        "force-stopping or uninstalling the app, revoking its permissions, or every possible system volume change. " +
        "Some manufacturers also kill background apps despite correct settings.\n\n" +
        "What WakeProof does: keeps ringing through the power button, Home, Back and removing the app from recents; " +
        "requires you to unlock with your own PIN/biometrics; restores your configured alarm volume; and verifies you stay awake after the puzzle.\n\n" +
        "Motion data is shown only as a hint and is never treated as proof of sleep. There is always an emergency stop (press and hold)."
