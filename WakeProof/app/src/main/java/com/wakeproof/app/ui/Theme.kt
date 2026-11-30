package com.wakeproof.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val WpBg = Color(0xFF0B1120)
val WpSurface = Color(0xFF111827)
val WpCard = Color(0xFF1E293B)
val WpAccent = Color(0xFF3B82F6)
val WpIndigo = Color(0xFF6366F1)
val WpSuccess = Color(0xFF22C55E)
val WpAlarm = Color(0xFFEF4444)
val WpWarning = Color(0xFFF59E0B)
val WpText = Color(0xFFF8FAFC)
val WpMuted = Color(0xFF94A3B8)

private val Dark = darkColorScheme(
    primary = WpAccent, onPrimary = Color.White, secondary = WpIndigo, onSecondary = Color.White,
    tertiary = WpSuccess, background = WpBg, onBackground = WpText, surface = WpSurface, onSurface = WpText,
    surfaceVariant = WpCard, onSurfaceVariant = WpMuted, error = WpAlarm, outline = Color(0xFF334155),
)
private val Light = lightColorScheme(
    primary = Color(0xFF2563EB), onPrimary = Color.White, secondary = Color(0xFF4F46E5), onSecondary = Color.White,
    tertiary = Color(0xFF16A34A), background = Color(0xFFF8FAFC), onBackground = Color(0xFF0F172A),
    surface = Color.White, onSurface = Color(0xFF0F172A), surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569), error = Color(0xFFDC2626), outline = Color(0xFFCBD5E1),
)

@Composable
fun isDarkMode(mode: String): Boolean = when (mode) {
    "LIGHT" -> false
    "SYSTEM" -> isSystemInDarkTheme()
    else -> true
}

@Composable
fun WakeProofTheme(mode: String = "DARK", content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isDarkMode(mode)) Dark else Light, content = content)
}
