package com.wakeproof.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object Defaults {
    const val BUILTIN_BEEP = "builtin:beep"
    const val TEST_ALARM_ID = -1L
}

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int = 7,
    val minute: Int = 0,
    val label: String = "",
    /** Bit mask: Monday = 1 ... Sunday = 64. 0 means "once". */
    val repeatDays: Int = 0,
    val enabled: Boolean = true,
    val soundUri: String = Defaults.BUILTIN_BEEP,
    /** Percent of the device's maximum alarm-stream volume (1..100). */
    val volume: Int = 70,
    val vibrate: Boolean = true,
    val gradualVolume: Boolean = false,
    val strictMode: Boolean = true,
    val difficulty: String = "NORMAL",
    val verificationEnabled: Boolean = true,
    val verifyMinutes: Int = 10,
    val verifyTimeoutSec: Int = 30,
    val nextTrigger: Long = 0,
    val fajrMode: Boolean = false,
    val fajrOffsetMin: Int = 0,
    val fajrBackup: Boolean = false,
)

/**
 * One ringing/verification session. Alarm settings are snapshotted so editing or deleting the
 * alarm can never change or break a session that is already in progress.
 */
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val alarmId: Long,
    val isTest: Boolean = false,
    val isFajr: Boolean = false,
    val label: String = "",
    val scheduledTime: Long,
    val triggerTime: Long,
    val strict: Boolean,
    val difficulty: String,
    val soundUri: String,
    val volume: Int,
    val vibrate: Boolean,
    val gradual: Boolean,
    val verification: Boolean,
    val verifyMinutes: Int,
    val verifyTimeoutSec: Int,
    // ---- puzzle ----
    val puzzleSize: Int,
    /** Comma separated tiles, 0 = empty. Persisted after every move. */
    val puzzleTiles: String,
    val puzzleMoves: Int = 0,
    val puzzleStartedAt: Long = 0,
    val puzzleCompletionMs: Long = 0,
    val totalMoves: Int = 0,
    val firstSolvedAt: Long = 0,
    // ---- state machine ----
    val state: String,
    // ---- verification ----
    val verifyEndsAt: Long = 0,
    val checkTimes: String = "",
    val checksDone: Int = 0,
    val challengeType: String = "",
    val challengePrompt: String = "",
    val challengeAnswer: String = "",
    val challengeData: String = "",
    val challengeDeadline: Long = 0,
    val verificationAttempts: Int = 0,
    val verificationFailures: Int = 0,
    val reactivations: Int = 0,
    // ---- result ----
    val completedAt: Long = 0,
    val emergency: Boolean = false,
    /** "", "EMERGENCY", "MISSED", "DISMISSED", "SNOOZED" */
    val endReason: String = "",
)
