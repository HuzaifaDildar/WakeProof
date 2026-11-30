package com.wakeproof.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wakeproof.app.WakeProofApp
import com.wakeproof.app.data.SessionEntity
import com.wakeproof.app.domain.SessionLogic
import com.wakeproof.app.domain.StatsCalc
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class AlarmViewModel(app: Application) : AndroidViewModel(app) {
    private val a = app as WakeProofApp
    val sessionId = MutableStateFlow(0L)

    /** The persisted session is the single source of truth; the UI only renders it. */
    val session: StateFlow<SessionEntity?> = sessionId
        .flatMapLatest { if (it == 0L) flowOf(null) else a.db.sessionDao().observe(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val streak: StateFlow<Int> = a.db.sessionDao().observeAllReal()
        .map { StatsCalc.compute(it, LocalDate.now(), ZoneId.systemDefault()).currentStreak }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val haptics: StateFlow<Boolean> = a.settings.flow.map { it.puzzleHaptics }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val strictRinging: Boolean
        get() = session.value?.let { it.strict && SessionLogic.isRinging(it.state) } == true

    private fun run(block: suspend () -> Unit) { a.appScope.launch { block() } }

    fun puzzleVisible(locked: Boolean) = run { a.sessions.onPuzzleVisible(sessionId.value, locked) }
    fun move(index: Int) = run { a.sessions.move(sessionId.value, index) }
    fun emergency() = run { a.sessions.emergencyDismiss(sessionId.value) }
    fun snooze() = run { a.sessions.dismissNonStrict(sessionId.value, true) }
    fun dismiss() = run { a.sessions.dismissNonStrict(sessionId.value, false) }
    suspend fun answerText(text: String): Boolean = a.sessions.answerText(sessionId.value, text)
    fun challengeSolved() = run { a.sessions.challengeSolvedByUi(sessionId.value) }
    fun fajrPrayed() { viewModelScope.launch { a.settings.addPrayedDate(LocalDate.now().toString()) } }
}
