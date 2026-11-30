package com.wakeproof.app.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeproof.app.data.SessionEntity
import com.wakeproof.app.domain.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@Composable
fun AlarmRoot(
    vm: AlarmViewModel,
    isLocked: () -> Boolean,
    requestUnlock: () -> Unit,
    onLeave: () -> Unit,
    onContinue: () -> Unit,
) {
    val session by vm.session.collectAsStateWithLifecycle()
    val s = session
    Surface(Modifier.fillMaxSize(), color = WpBg) {
        if (s == null) { Box(Modifier.fillMaxSize()); return@Surface }
        when {
            s.state == AlarmState.COMPLETED.name -> SuccessScreen(s, vm, onContinue)
            SessionLogic.isTerminal(s.state) -> LaunchedEffect(s.state) { onLeave() }
            SessionLogic.isRinging(s.state) -> RingingScreen(s, vm, isLocked, requestUnlock, onLeave)
            else -> VerificationScreen(s, vm, onLeave)
        }
    }
}

@Composable
private fun BigClock(label: String) {
    val is24 = DateFormat.is24HourFormat(LocalContext.current)
    val now by rememberNow()
    val t = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(t.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm")), fontSize = 76.sp, fontWeight = FontWeight.Bold, color = WpText)
        Text(label.ifBlank { "Alarm" }, fontSize = 18.sp, color = WpMuted)
    }
}

@Composable
private fun PulseIcon(color: androidx.compose.ui.graphics.Color = WpAlarm) {
    val inf = rememberInfiniteTransition(label = "pulse")
    val sc by inf.animateFloat(0.9f, 1.12f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "sc")
    Box(Modifier.size(84.dp).scale(sc).clip(CircleShape).background(color.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Alarm, null, Modifier.size(44.dp), tint = color)
    }
}

@Composable
private fun RingingScreen(s: SessionEntity, vm: AlarmViewModel, isLocked: () -> Boolean, requestUnlock: () -> Unit, onLeave: () -> Unit) {
    val locked by produceState(isLocked()) { while (true) { value = isLocked(); kotlinx.coroutines.delay(400) } }
    LaunchedEffect(locked) { vm.puzzleVisible(locked) }
    // Strict Mode: Back never dismisses. Non-strict: Back just leaves the screen (alarm keeps ringing).
    BackHandler(enabled = s.strict) { }
    BackHandler(enabled = !s.strict) { onLeave() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BigClock(s.label)
        Spacer(Modifier.height(14.dp))
        PulseIcon()
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (s.strict) { Icon(Icons.Filled.Lock, null, Modifier.size(16.dp), tint = WpAlarm); Spacer(Modifier.width(6.dp)) }
            Text(
                if (s.strict) "Strict Mode · dismissal locked" else "Standard mode",
                color = if (s.strict) WpAlarm else WpMuted, fontWeight = FontWeight.SemiBold,
            )
        }
        if (s.reactivations > 0) Text("Verification failed ${s.reactivations}×. Solve this new puzzle.", color = WpWarning, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(16.dp))

        if (locked) {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = WpCard)) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Unlock your phone to continue", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = WpText, textAlign = TextAlign.Center)
                    Text("The alarm keeps ringing while you unlock. Use your normal PIN, pattern, password or fingerprint.", color = WpMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 8.dp))
                    Button(onClick = requestUnlock, Modifier.fillMaxWidth().height(52.dp)) { Text("Unlock phone") }
                }
            }
        } else {
            val board = remember(s.puzzleTiles) { PuzzleEngine.decode(s.puzzleTiles) }
            val haptic = LocalHapticFeedback.current
            val haptics by vm.haptics.collectAsStateWithLifecycle()
            val now by rememberNow(500)
            Text("Slide the tiles into order. The alarm stops when the puzzle is solved.", color = WpMuted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(
                if (s.puzzleSize == 2) "1 2 / 3 _" else if (s.puzzleSize == 3) "1 2 3 / 4 5 6 / 7 8 _" else "1 … 15 _",
                color = WpMuted, fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            PuzzleBoard(board, s.puzzleSize, Modifier.fillMaxWidth().widthIn(max = 380.dp)) { idx ->
                if (PuzzleEngine.move(board, idx, s.puzzleSize) != null) {
                    if (haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.move(idx)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat("Moves", s.puzzleMoves.toString())
                Stat("Time", fmtStopwatch(if (s.puzzleStartedAt == 0L) 0 else now - s.puzzleStartedAt))
            }
            if (!s.strict) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { vm.snooze(); onLeave() }, Modifier.weight(1f)) { Text("Snooze 9 min") }
                    OutlinedButton(onClick = { vm.dismiss(); onLeave() }, Modifier.weight(1f)) { Text("Dismiss (unverified)") }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        HoldButton("Emergency stop — press and hold", modifier = Modifier) { vm.emergency() }
        Text("Use only for illness, emergencies or accidental activation. Recorded separately in your statistics.", fontSize = 11.sp, color = WpMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = WpText)
        Text(label, fontSize = 12.sp, color = WpMuted)
    }
}

@Composable
private fun VerificationScreen(s: SessionEntity, vm: AlarmViewModel, onLeave: () -> Unit) {
    val now by rememberNow(500)
    val total = s.verifyMinutes * 60_000L
    val start = s.verifyEndsAt - total
    val progress = ((now - start).toFloat() / total).coerceIn(0f, 1f)
    val checks = SessionLogic.checkTimeList(s).size
    val hasChallenge = s.challengeType.isNotEmpty()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.CheckCircle, null, Modifier.size(48.dp), tint = WpSuccess)
        Text("Puzzle solved in ${fmtStopwatch(s.puzzleCompletionMs)} · ${s.puzzleMoves} moves", color = WpText, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Text("Now prove you stay awake.", color = WpMuted)
        Spacer(Modifier.height(16.dp))
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = WpCard)) {
            Column(Modifier.padding(16.dp)) {
                Text("Monitoring · ${fmtDuration(s.verifyEndsAt - now)} left", color = WpText, fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth().padding(vertical = 10.dp))
                Text("Checks completed: ${s.checksDone} of $checks", color = WpMuted)
                Text("If you miss a check, the alarm rings again with a brand-new puzzle and monitoring restarts.", color = WpMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        if (hasChallenge) {
            val left = ((s.challengeDeadline - now) / 1000).coerceAtLeast(0)
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = WpAlarm.copy(alpha = 0.16f))) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Wake-up check · ${left}s left", color = WpAlarm, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    ChallengeView(s, vm)
                }
            }
        } else {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = WpCard)) {
                Text("No check right now. The next one arrives at a random moment with a sound and a notification. Keep this phone nearby.", Modifier.padding(16.dp), color = WpMuted)
            }
            Spacer(Modifier.height(10.dp))
            ActivitySignal()
        }
        Spacer(Modifier.height(16.dp))
        if (!hasChallenge) OutlinedButton(onClick = onLeave, Modifier.fillMaxWidth()) { Text("Close this screen (checks continue in background)") }
        Spacer(Modifier.height(12.dp))
        HoldButton("Emergency stop — press and hold") { vm.emergency() }
    }
}

@Composable
private fun ChallengeView(s: SessionEntity, vm: AlarmViewModel) {
    val scope = rememberCoroutineScope()
    Text(s.challengePrompt, color = WpText, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Spacer(Modifier.height(10.dp))
    when (s.challengeType) {
        ChallengeGen.MATH, ChallengeGen.CODE -> {
            var text by remember(s.challengePrompt) { mutableStateOf("") }
            var wrong by remember(s.challengePrompt) { mutableStateOf(false) }
            OutlinedTextField(
                text, { text = it.filter(Char::isDigit).take(8); wrong = false }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = wrong, label = { Text("Answer") }, modifier = Modifier.fillMaxWidth(),
            )
            if (wrong) Text("Not quite — here's a new one.", color = WpAlarm, fontSize = 12.sp)
            Button(onClick = { scope.launch { if (!vm.answerText(text)) wrong = true } }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Submit") }
        }
        ChallengeGen.TAP -> {
            val order = remember(s.challengeData) { s.challengeData.split(",").map { it.toInt() } }
            var next by remember(s.challengeData) { mutableIntStateOf(1) }
            for (row in order.chunked(3)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { n ->
                        val done = n < next
                        Button(
                            onClick = {
                                if (n == next) { next++; if (next > order.size) vm.challengeSolved() } else next = 1
                            },
                            Modifier.weight(1f).height(64.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (done) WpSuccess else MaterialTheme.colorScheme.primary),
                        ) { Text(n.toString(), fontSize = 22.sp) }
                    }
                }
            }
            Text("Wrong tap restarts the sequence.", color = WpMuted, fontSize = 12.sp)
        }
        else -> {
            var tiles by remember(s.challengeData) { mutableStateOf(PuzzleEngine.decode(s.challengeData)) }
            PuzzleBoard(tiles, 2, Modifier.fillMaxWidth(0.6f)) { idx ->
                PuzzleEngine.move(tiles, idx, 2)?.let { nt ->
                    tiles = nt
                    if (PuzzleEngine.isSolved(nt)) vm.challengeSolved()
                }
            }
        }
    }
}

/**
 * Supplementary hint only. Stillness is NEVER treated as sleep (you may be praying, reading or sitting).
 * It does not affect pass/fail.
 */
@Composable
private fun ActivitySignal() {
    val ctx = LocalContext.current
    var lastMove by remember { mutableLongStateOf(0L) }
    var supported by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || sensor == null) { supported = false; return@DisposableEffect onDispose { } }
        var last = FloatArray(3)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val d = abs(e.values[0] - last[0]) + abs(e.values[1] - last[1]) + abs(e.values[2] - last[2])
                last = e.values.clone()
                if (d > 0.8f) lastMove = System.currentTimeMillis()
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm.unregisterListener(l) }
    }
    val now by rememberNow(1000)
    val text = when {
        !supported -> "Motion sensor not available (not needed)."
        lastMove != 0L && now - lastMove < 30_000 -> "Phone movement detected recently."
        else -> "No recent phone movement. This is only a hint — stillness is never treated as sleep."
    }
    Text(text, color = WpMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
}

@Composable
private fun SuccessScreen(s: SessionEntity, vm: AlarmViewModel, onContinue: () -> Unit) {
    val streak by vm.streak.collectAsStateWithLifecycle()
    var fajrAnswered by remember { mutableStateOf(false) }
    val msgs = listOf("You did it. The day is yours.", "Verified awake. Make it count.", "Up and proven. Bismillah — go!", "That's a win before breakfast.")
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.CheckCircle, null, Modifier.size(88.dp), tint = WpSuccess)
        Text("You're awake!", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = WpText, modifier = Modifier.padding(top = 12.dp))
        Text(msgs[(s.id % msgs.size).toInt()], color = WpMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 20.dp))
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = WpCard)) {
            Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat("Puzzle time", fmtStopwatch(s.puzzleCompletionMs))
                Stat("Moves", s.totalMoves.toString())
                Stat("Reactivations", s.reactivations.toString())
                Stat("Streak", "$streak d")
            }
        }
        if (s.isFajr && !fajrAnswered) {
            Spacer(Modifier.height(18.dp))
            Text("Did you pray Fajr?", color = WpText, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                Button(onClick = { vm.fajrPrayed(); fajrAnswered = true }) { Text("Yes, alhamdulillah") }
                OutlinedButton(onClick = { fajrAnswered = true }) { Text("Not yet") }
            }
        }
        Spacer(Modifier.height(26.dp))
        Button(onClick = onContinue, Modifier.fillMaxWidth().height(54.dp)) { Text("Continue", fontSize = 16.sp) }
    }
}
