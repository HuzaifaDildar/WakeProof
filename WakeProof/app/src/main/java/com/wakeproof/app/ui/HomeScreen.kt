package com.wakeproof.app.ui

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeproof.app.data.AlarmEntity
import com.wakeproof.app.domain.AlarmState
import com.wakeproof.app.domain.Days
import com.wakeproof.app.domain.Difficulty
import com.wakeproof.app.domain.SessionLogic
import com.wakeproof.app.data.SessionEntity
import com.wakeproof.app.domain.Stats
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    alarms: List<AlarmEntity>,
    active: SessionEntity?,
    stats: Stats,
    missingPerms: Int,
    onAdd: () -> Unit,
    onEdit: (AlarmEntity) -> Unit,
    onToggle: (AlarmEntity, Boolean) -> Unit,
    onOpenActive: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val ctx = LocalContext.current
    val is24 = DateFormat.is24HourFormat(ctx)
    val now by rememberNow()
    val zone = ZoneId.systemDefault()
    val clock = Instant.ofEpochMilli(now).atZone(zone)
    val next = alarms.filter { it.enabled && it.nextTrigger > now }.minByOrNull { it.nextTrigger }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(clock.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a")), fontSize = 56.sp, fontWeight = FontWeight.Bold)
                Text(clock.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (active != null) item {
            Card(
                Modifier.fillMaxWidth().clickable(onClick = onOpenActive),
                colors = CardDefaults.cardColors(containerColor = WpAlarm.copy(alpha = 0.18f)),
                border = BorderStroke(1.dp, WpAlarm),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Alarm session in progress", fontWeight = FontWeight.Bold, color = WpAlarm)
                    Text(
                        if (SessionLogic.isRinging(active.state)) "Tap to open the puzzle and silence the alarm."
                        else "Wake-up verification is running. Tap to see your next check.",
                        fontSize = 14.sp,
                    )
                }
            }
        }
        if (missingPerms > 0) item {
            Card(
                Modifier.fillMaxWidth().clickable(onClick = onOpenSettings),
                colors = CardDefaults.cardColors(containerColor = WpWarning.copy(alpha = 0.16f)),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null, tint = WpWarning)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Alarms may not ring reliably", fontWeight = FontWeight.Bold)
                        Text("$missingPerms required permission(s) missing. Tap to fix.", fontSize = 13.sp)
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("NEXT ALARM", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                        if (next == null) Text("No alarm scheduled", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        else {
                            val t = Instant.ofEpochMilli(next.nextTrigger).atZone(zone)
                            Text(
                                fmtTime(t.hour, t.minute, is24) + "  " + t.format(DateTimeFormatter.ofPattern("EEE d MMM")),
                                fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                            )
                            Text("rings in " + fmtDuration(next.nextTrigger - now), color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.LocalFireDepartment, null, tint = WpWarning)
                            Text(" ${stats.currentStreak}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("day streak", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (alarms.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Alarm, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text("No alarms yet", fontWeight = FontWeight.SemiBold)
                Text("Tap + to create your first WakeProof alarm.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(alarms, key = { it.id }) { a ->
            val isActive = active?.alarmId == a.id
            Card(
                Modifier.fillMaxWidth().clickable { onEdit(a) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (a.fajrMode) "Fajr" + (if (a.fajrOffsetMin != 0) " ${if (a.fajrOffsetMin > 0) "+" else ""}${a.fajrOffsetMin}m" else "")
                            else fmtTime(a.hour, a.minute, is24),
                            fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            listOf(a.label.ifBlank { "Alarm" }, Days.describe(a.repeatDays)).joinToString(" · "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (a.strictMode) Pill("Strict", WpAlarm)
                            Pill(Difficulty.of(a.difficulty).label.substringBefore(" ("), WpIndigo)
                            if (a.verificationEnabled) Pill("Verify ${a.verifyMinutes}m", WpSuccess)
                            if (a.fajrMode) Pill("Fajr", WpWarning)
                        }
                    }
                    Switch(checked = a.enabled, enabled = !isActive, onCheckedChange = { onToggle(a, it) })
                }
            }
        }
    }
}
