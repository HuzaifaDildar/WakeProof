package com.wakeproof.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour, minute") fun observeAll(): Flow<List<AlarmEntity>>
    @Query("SELECT * FROM alarms") suspend fun getAll(): List<AlarmEntity>
    @Query("SELECT * FROM alarms WHERE id = :id") suspend fun get(id: Long): AlarmEntity?
    @Insert suspend fun insert(a: AlarmEntity): Long
    @Update suspend fun update(a: AlarmEntity)
    @Query("DELETE FROM alarms WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface SessionDao {
    @Insert suspend fun insert(s: SessionEntity): Long
    @Update suspend fun update(s: SessionEntity)
    @Query("SELECT * FROM sessions WHERE id = :id") suspend fun get(id: Long): SessionEntity?
    @Query("SELECT * FROM sessions WHERE id = :id") fun observe(id: Long): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE state NOT IN ('COMPLETED','EMERGENCY_DISMISSED','INTERRUPTED') ORDER BY id DESC LIMIT 1")
    suspend fun getActive(): SessionEntity?

    @Query("SELECT * FROM sessions WHERE state NOT IN ('COMPLETED','EMERGENCY_DISMISSED','INTERRUPTED') ORDER BY id DESC LIMIT 1")
    fun observeActive(): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE isTest = 0 ORDER BY triggerTime DESC")
    fun observeAllReal(): Flow<List<SessionEntity>>

    @Query("SELECT COUNT(*) FROM sessions WHERE alarmId = :alarmId AND state = 'COMPLETED' AND triggerTime >= :since")
    suspend fun completedSince(alarmId: Long, since: Long): Int
}

@Database(entities = [AlarmEntity::class, SessionEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun sessionDao(): SessionDao

    companion object {
        fun build(ctx: Context): AppDatabase =
            Room.databaseBuilder(ctx.applicationContext, AppDatabase::class.java, "wakeproof.db").build()
    }
}
