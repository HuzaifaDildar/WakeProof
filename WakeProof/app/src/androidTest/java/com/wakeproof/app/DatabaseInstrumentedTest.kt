package com.wakeproof.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wakeproof.app.data.AlarmEntity
import com.wakeproof.app.data.AppDatabase
import com.wakeproof.app.domain.AlarmState
import com.wakeproof.app.domain.PuzzleEngine
import com.wakeproof.app.domain.SessionLogic
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Run on a device/emulator: ./gradlew connectedDebugAndroidTest */
@RunWith(AndroidJUnit4::class)
class DatabaseInstrumentedTest {
    private lateinit var db: AppDatabase

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() = db.close()

    @Test fun alarmCrud() = runBlocking {
        val id = db.alarmDao().insert(AlarmEntity(hour = 5, minute = 15, label = "Fajr", repeatDays = 127))
        assertEquals(5, db.alarmDao().get(id)!!.hour)
        db.alarmDao().update(db.alarmDao().get(id)!!.copy(enabled = false))
        assertFalse(db.alarmDao().get(id)!!.enabled)
        db.alarmDao().delete(id)
        assertNull(db.alarmDao().get(id))
    }

    @Test fun puzzleStateSurvivesReload() = runBlocking {
        val alarm = AlarmEntity(id = 1)
        val s = SessionLogic.create(alarm, 0, 1000, false)
        val id = db.sessionDao().insert(s)
        val blank = PuzzleEngine.decode(s.puzzleTiles).indexOf(0)
        val moved = SessionLogic.move(db.sessionDao().get(id)!!, PuzzleEngine.neighbors(blank, s.puzzleSize).first(), 2000)!!
        db.sessionDao().update(moved)
        val reloaded = db.sessionDao().get(id)!!   // what a recreated Activity/process would read
        assertEquals(moved.puzzleTiles, reloaded.puzzleTiles)
        assertEquals(1, reloaded.puzzleMoves)
    }

    @Test fun onlyOneActiveSessionIsReturnedAndTerminalOnesAreIgnored() = runBlocking {
        val a = SessionLogic.create(AlarmEntity(id = 1), 0, 1000, false)
        val id = db.sessionDao().insert(a)
        assertEquals(id, db.sessionDao().getActive()!!.id)
        db.sessionDao().update(SessionLogic.emergency(db.sessionDao().get(id)!!, 3000))
        assertNull(db.sessionDao().getActive())
        assertEquals(AlarmState.EMERGENCY_DISMISSED.name, db.sessionDao().get(id)!!.state)
    }

    @Test fun testSessionsAreExcludedFromStatsQuery() = runBlocking {
        db.sessionDao().insert(SessionLogic.create(AlarmEntity(id = -1), 0, 1000, true))
        db.sessionDao().insert(SessionLogic.create(AlarmEntity(id = 2), 0, 2000, false))
        val real = db.sessionDao().observeAllReal().first()
        assertEquals(1, real.size)
    }
}
