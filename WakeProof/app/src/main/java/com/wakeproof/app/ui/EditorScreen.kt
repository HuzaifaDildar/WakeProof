package com.wakeproof.app.ui

import android.media.MediaPlayer
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeproof.app.alarm.Sounds
import com.wakeproof.app.data.AlarmEntity
import com.wakeproof.app.data.AppSettings
import com.wakeproof.app.domain.*
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    existing: AlarmEntity?,
    defaults: AppSettings,
    onSave: (AlarmEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val is24 = DateFormat.is24HourFormat(ctx)
    val base = existing ?: AlarmEntity(
        soundUri = defaults.defaultSound, volume = defaults.defaultVolume, vibrate = defaults.defaultVibrate,
        gradualVolume = defaults.defaultGradual, strictMode = defaults.defaultStrict, difficulty = defaults.defaultDifficulty,
        verifyMinutes = defaults.defaultVerifyMinutes, verifyTimeoutSec = defaults.defaultVerifyTimeoutSec,
    )
    val timeState = rememberTimePickerState(base.hour, base.minute, is24)
    var label by remember { mutableStateOf(base.label) }
    var days by remember { mutableIntStateOf(base.repeatDays) }
    var sound by remember { mutableStateOf(base.soundUri) }
    var volume by remember { mutableFloatStateOf(base.volume.toFloat()) }
    var vibrate by remember { mutableStateOf(base.vibrate) }
    var gradual by remember { mutableStateOf(base.gradualVolume) }
    var strict by remember { mutableStateOf(base.strictMode) }
    var diff by remember { mutableStateOf(base.difficulty) }
    var verify by remember { mutableStateOf(base.verificationEnabled) }
    var verifyMin by remember { mutableIntStateOf(base.verifyMinutes) }
    var timeout by remember { mutableIntStateOf(base.verifyTimeoutSec) }
    var fajr by remember { mutableStateOf(base.fajrMode) }
    var fajrOffset by remember { mutableFloatStateOf(base.fajrOffsetMin.toFloat()) }
    var fajrBackup by remember { mutableStateOf(base.fajrBackup) }
    var showSounds by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(if (existing == null) "New alarm" else "Edit alarm") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                if (existing != null) IconButton(onClick = { onDelete(existing.id) }) { Icon(Icons.Filled.Delete, "Delete alarm", tint = WpAlarm) }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            // ---- time ----
            if (!fajr) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state = timeState) }
            } else {
                val t = PrayerTimes.forCity(LocalDate.now(), Cities.of(defaults.fajrCity), CalcMethod.of(defaults.fajrMethod)).fajr
                Card(Modifier.fillMaxWidth().padding(vertical = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Fajr today in ${Cities.of(defaults.fajrCity).name}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(t?.let { fmtTime(it.hour, it.minute, is24) } ?: "Not available at this latitude", fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Text("Calculated offline (${CalcMethod.of(defaults.fajrMethod).label}). Change city/method in Settings. The alarm time is recalculated every day.",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("Offset: ${fajrOffset.toInt()} min ${if (fajrOffset < 0) "before" else if (fajrOffset > 0) "after" else "(at Fajr)"}")
                Slider(fajrOffset, { fajrOffset = it }, valueRange = -45f..30f, steps = 14)
                SwitchRow("Backup alarm before sunrise", "Rings again ${defaults.fajrBackupMinBeforeSunrise} min before sunrise if you haven't completed Fajr.", fajrBackup) { fajrBackup = it }
            }
            SwitchRow("Fajr mode", "Use the calculated Fajr time instead of a fixed time.", fajr) {
                fajr = it
                if (it && days == 0) days = Days.EVERY_DAY
            }

            OutlinedTextField(label, { label = it.take(40) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Label") }, singleLine = true)

            SectionTitle("REPEAT")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, l ->
                    FilterChip(
                        selected = days and (1 shl i) != 0,
                        onClick = { days = days xor (1 shl i) },
                        label = { Text(l, Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text(Days.describe(days), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionTitle("SOUND")
            OutlinedButton(onClick = { showSounds = true }, Modifier.fillMaxWidth()) { Text(Sounds.titleOf(ctx, sound)) }
            Text("Alarm volume: ${volume.toInt()}% of the device's alarm level", Modifier.padding(top = 8.dp))
            Slider(volume, { volume = it }, valueRange = 10f..100f)
            SwitchRow("Vibration", null, vibrate) { vibrate = it }
            SwitchRow("Gradual volume increase", "Ramps up over 30 seconds to your chosen level.", gradual) { gradual = it }

            SectionTitle("PUZZLE")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Difficulty.entries.forEach { d -> FilterChip(selected = diff == d.name, onClick = { diff = d.name }, label = { Text(d.label) }) }
            }
            SwitchRow(
                "Strict Mode",
                "No snooze, no dismiss button, volume is held at your chosen level and the alarm rings until the puzzle is solved (or you use the emergency stop).",
                strict,
            ) { strict = it }

            SectionTitle("ANTI-SLEEP VERIFICATION")
            SwitchRow("Verify I stay awake", "After the puzzle, random checks prove you didn't go back to sleep. Miss one and the alarm rings again with a new puzzle.", verify) { verify = it }
            if (verify) {
                Text("Monitoring duration", Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 20, 30).forEach { m -> FilterChip(selected = verifyMin == m, onClick = { verifyMin = m }, label = { Text("$m min") }) }
                }
                Text("Response time per check", Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).forEach { s -> FilterChip(selected = timeout == s, onClick = { timeout = s }, label = { Text("$s s") }) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        Button(
            onClick = {
                onSave(
                    base.copy(
                        hour = timeState.hour, minute = timeState.minute, label = label.trim(), repeatDays = days, enabled = true,
                        soundUri = sound, volume = volume.toInt(), vibrate = vibrate, gradualVolume = gradual, strictMode = strict,
                        difficulty = diff, verificationEnabled = verify, verifyMinutes = verifyMin, verifyTimeoutSec = timeout,
                        fajrMode = fajr, fajrOffsetMin = fajrOffset.toInt(), fajrBackup = fajr && fajrBackup,
                    ),
                )
            },
            Modifier.fillMaxWidth().padding(20.dp).height(54.dp),
        ) { Text("Save alarm", fontSize = 16.sp) }
    }

    if (showSounds) SoundPickerDialog(sound, { sound = it; showSounds = false }, { showSounds = false })
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

@Composable
fun SoundPickerDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val options = remember { Sounds.options(ctx) }
    var playing by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    fun stopPreview() { player?.let { try { it.stop() } catch (_: Exception) {}; it.release() }; player = null; playing = null }
    DisposableEffect(Unit) { onDispose { stopPreview() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Alarm sound") },
        text = {
            Column {
                Text("Preview plays at your device's current alarm volume.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(options) { o ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(o.uri) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = o.uri == selected, onClick = { onPick(o.uri) })
                            Text(o.title, Modifier.weight(1f))
                            IconButton(onClick = {
                                if (playing == o.uri) stopPreview() else {
                                    stopPreview()
                                    try {
                                        player = Sounds.createPlayer(ctx, o.uri, loop = false).also { p ->
                                            p.setOnCompletionListener { stopPreview() }; p.start()
                                        }
                                        playing = o.uri
                                    } catch (_: Exception) { stopPreview() }
                                }
                            }) { Icon(if (playing == o.uri) Icons.Filled.Stop else Icons.Filled.PlayArrow, "Preview ${o.title}") }
                        }
                    }
                }
            }
        },
    )
}
