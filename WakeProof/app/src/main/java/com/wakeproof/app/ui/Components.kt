package com.wakeproof.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

fun fmtTime(h: Int, m: Int, is24: Boolean): String =
    LocalTime.of(h, m).format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a"))

fun fmtDuration(ms: Long): String {
    val s = (ms.coerceAtLeast(0)) / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "${h}h ${m}m" else if (m > 0) "${m}m ${"%02d".format(sec)}s" else "${sec}s"
}

fun fmtStopwatch(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** Ticks with the current time at the given interval. */
@Composable
fun rememberNow(intervalMs: Long = 1000): State<Long> =
    produceState(System.currentTimeMillis(), intervalMs) {
        while (true) { value = System.currentTimeMillis(); delay(intervalMs) }
    }

/** Increments every time the host lifecycle resumes (used to refresh permission status). */
@Composable
fun rememberResumeTick(): Int {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

@Composable
fun Pill(text: String, color: Color = MaterialTheme.colorScheme.primary, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
    ) { Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium) }
}

/**
 * Tiles are drawn at animated positions (smooth sliding). Tapping any tile calls [onTap] with its
 * current index; the engine decides whether the move is legal.
 */
@Composable
fun PuzzleBoard(tiles: IntArray, size: Int, modifier: Modifier = Modifier, onTap: (Int) -> Unit) {
    BoxWithConstraints(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(6.dp),
    ) {
        val cell = maxWidth / size
        for (v in 1 until size * size) {
            key(v) {
                val idx = tiles.indexOf(v)
                val x by animateDpAsState(cell * (idx % size), tween(150), label = "x$v")
                val y by animateDpAsState(cell * (idx / size), tween(150), label = "y$v")
                val inPlace = idx == v - 1
                Box(
                    Modifier.offset(x, y).size(cell).padding(3.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (inPlace) WpSuccess.copy(alpha = 0.85f) else MaterialTheme.colorScheme.primary)
                        .clickable { onTap(tiles.indexOf(v)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(v.toString(), color = Color.White, fontSize = (cell.value * 0.42f).sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Press-and-hold confirmation, used for the always-available emergency dismissal. Also exposes a
 * single accessibility action so TalkBack/Switch Access users are never locked out.
 */
@Composable
fun HoldButton(label: String, holdMs: Int = 3000, modifier: Modifier = Modifier, onConfirmed: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.fillMaxWidth().height(52.dp).clip(shape)
            .background(WpAlarm.copy(alpha = 0.14f))
            .semantics(mergeDescendants = true) { onClick(label = label) { onConfirmed(); true } }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val job: Job = scope.launch {
                        progress.animateTo(1f, tween(holdMs, easing = LinearEasing))
                        onConfirmed()
                    }
                    tryAwaitRelease()
                    if (progress.value < 1f) { job.cancel(); scope.launch { progress.snapTo(0f) } }
                })
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value).background(WpAlarm.copy(alpha = 0.45f)))
        Text(label, Modifier.fillMaxWidth(), color = WpAlarm, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
}
