package com.wakeproof.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeproof.app.data.SessionEntity
import com.wakeproof.app.domain.Stats
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun StatsScreen(stats: Stats, sessions: List<SessionEntity>, prayedDates: Set<String>) {
    val fajrSessions = sessions.filter { it.isFajr && it.state == "COMPLETED" }.size
    val today = LocalDate.now()
    val prayed30 = (0 until 30).count { prayedDates.contains(today.minusDays(it.toLong()).toString()) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("Statistics", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Card(Modifier.fillMaxWidth().padding(top = 10.dp), colors = CardDefaults.cardColors(containerColor = WpIndigo.copy(alpha = 0.16f))) {
            Text(
                "These numbers only count what WakeProof can verify: puzzles you solved and wake-up checks you passed. " +
                    "They are not a sleep measurement, and \"missed\" means a session that was never resolved.",
                Modifier.padding(14.dp), fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(12.dp))
        val tiles = listOf(
            "Alarms triggered" to stats.triggered.toString(),
            "Verified wake-ups" to stats.completed.toString(),
            "Missed alarms" to stats.missed.toString(),
            "Emergency dismissals" to stats.emergency.toString(),
            "Interrupted sessions" to stats.interrupted.toString(),
            "Verification failures" to stats.verificationFailures.toString(),
            "Avg. puzzle time" to fmtStopwatch((stats.avgPuzzleSec * 1000).toLong()),
            "Avg. wake-up delay" to fmtStopwatch((stats.avgWakeDelaySec * 1000).toLong()),
            "Current streak" to "${stats.currentStreak} d",
            "Longest streak" to "${stats.longestStreak} d",
        )
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (k, v) ->
                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(v, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text(k, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        SectionTitle("VERIFIED WAKE-UPS · LAST 7 DAYS")
        BarChart(stats.last7.map { it.second }, stats.last7.map { it.first.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2) }, MaterialTheme.colorScheme.primary)
        SectionTitle("VERIFIED WAKE-UPS · LAST 4 WEEKS")
        BarChart(stats.last4Weeks, listOf("3w ago", "2w ago", "Last wk", "This wk"), WpIndigo)
        SectionTitle("FAJR")
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(14.dp)) {
                Text("Fajr wake-ups verified: $fajrSessions")
                Text("Fajr prayers you confirmed (last 30 days): $prayed30 / 30")
                Text("Confirmation is self-reported and stays on this device.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun BarChart(values: List<Int>, labels: List<String>, color: Color, maxBar: Dp = 90.dp) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i, v ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Text(v.toString(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(Modifier.fillMaxWidth().height((maxBar.value * v / max).dp.coerceAtLeast(4.dp)).clip(RoundedCornerShape(6.dp)).background(if (v == 0) color.copy(alpha = 0.25f) else color))
                    Text(labels.getOrElse(i) { "" }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
