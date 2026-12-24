package com.exittimer.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppTimerDao {

    @Query("SELECT * FROM app_timers ORDER BY label ASC")
    fun observeAll(): Flow<List<AppTimerEntity>>

    @Query("SELECT * FROM app_timers WHERE enabled = 1")
    suspend fun getEnabledTargets(): List<AppTimerEntity>

    @Query("SELECT * FROM app_timers WHERE packageName = :packageName LIMIT 1")
    suspend fun get(packageName: String): AppTimerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AppTimerEntity)

    @Update
    suspend fun update(entity: AppTimerEntity)

    @Delete
    suspend fun delete(entity: AppTimerEntity)

    @Query("UPDATE app_timers SET status = :status WHERE packageName = :packageName")
    suspend fun setStatus(packageName: String, status: TimerStatus)

    @Query(
        """UPDATE app_timers
           SET status = :status, remainingMillisAtLastCheckpoint = :remainingMillis,
               lastForegroundEnterTimestamp = :enteredAt
           WHERE packageName = :packageName"""
    )
    suspend fun checkpoint(
        packageName: String,
        status: TimerStatus,
        remainingMillis: Long,
        enteredAt: Long
    )

    @Query("UPDATE app_timers SET status = :status WHERE status != :excludeStatus")
    suspend fun setStatusForAllExcept(status: TimerStatus, excludeStatus: TimerStatus)
}
