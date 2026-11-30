package com.wakeproof.app.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "wakeproof_settings")

data class AppSettings(
    val theme: String = "DARK", // DARK | LIGHT | SYSTEM
    val defaultSound: String = Defaults.BUILTIN_BEEP,
    val defaultVolume: Int = 70,
    val defaultDifficulty: String = "NORMAL",
    val defaultStrict: Boolean = true,
    val defaultVerifyMinutes: Int = 10,
    val defaultVerifyTimeoutSec: Int = 30,
    val defaultVibrate: Boolean = true,
    val defaultGradual: Boolean = false,
    val puzzleHaptics: Boolean = true,
    val onboarded: Boolean = false,
    val fajrCity: Int = 0,
    val fajrMethod: Int = 4,
    val fajrBackupMinBeforeSunrise: Int = 20,
    val prayedDates: Set<String> = emptySet(),
)

object Keys {
    val THEME = stringPreferencesKey("theme")
    val SOUND = stringPreferencesKey("def_sound")
    val VOLUME = intPreferencesKey("def_volume")
    val DIFF = stringPreferencesKey("def_diff")
    val STRICT = booleanPreferencesKey("def_strict")
    val VERIFY_MIN = intPreferencesKey("def_verify_min")
    val TIMEOUT = intPreferencesKey("def_timeout")
    val VIBRATE = booleanPreferencesKey("def_vibrate")
    val GRADUAL = booleanPreferencesKey("def_gradual")
    val HAPTICS = booleanPreferencesKey("haptics")
    val ONBOARDED = booleanPreferencesKey("onboarded")
    val CITY = intPreferencesKey("fajr_city")
    val METHOD = intPreferencesKey("fajr_method")
    val BACKUP_MIN = intPreferencesKey("fajr_backup_min")
    val PRAYED = stringSetPreferencesKey("prayed_dates")
}

class SettingsStore(private val ctx: Context) {
    val flow: Flow<AppSettings> = ctx.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            theme = p[Keys.THEME] ?: d.theme,
            defaultSound = p[Keys.SOUND] ?: d.defaultSound,
            defaultVolume = p[Keys.VOLUME] ?: d.defaultVolume,
            defaultDifficulty = p[Keys.DIFF] ?: d.defaultDifficulty,
            defaultStrict = p[Keys.STRICT] ?: d.defaultStrict,
            defaultVerifyMinutes = p[Keys.VERIFY_MIN] ?: d.defaultVerifyMinutes,
            defaultVerifyTimeoutSec = p[Keys.TIMEOUT] ?: d.defaultVerifyTimeoutSec,
            defaultVibrate = p[Keys.VIBRATE] ?: d.defaultVibrate,
            defaultGradual = p[Keys.GRADUAL] ?: d.defaultGradual,
            puzzleHaptics = p[Keys.HAPTICS] ?: d.puzzleHaptics,
            onboarded = p[Keys.ONBOARDED] ?: d.onboarded,
            fajrCity = p[Keys.CITY] ?: d.fajrCity,
            fajrMethod = p[Keys.METHOD] ?: d.fajrMethod,
            fajrBackupMinBeforeSunrise = p[Keys.BACKUP_MIN] ?: d.fajrBackupMinBeforeSunrise,
            prayedDates = p[Keys.PRAYED] ?: d.prayedDates,
        )
    }

    suspend fun current(): AppSettings = flow.first()

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        ctx.dataStore.edit { it[key] = value }
    }

    suspend fun addPrayedDate(date: String) {
        ctx.dataStore.edit { it[Keys.PRAYED] = (it[Keys.PRAYED] ?: emptySet()) + date }
    }
}


