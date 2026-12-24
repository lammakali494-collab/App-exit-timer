package com.exittimer.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class TimerStatus {
    IDLE,          // app not currently in foreground, timer not running
    COUNTING_DOWN, // app in foreground, countdown active
    PAUSED,        // individually or globally paused
    DISABLED       // monitoring disabled for this target
}

@Entity(tableName = "app_timers")
data class AppTimerEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val durationMillis: Long,
    val enabled: Boolean = true,
    val status: TimerStatus = TimerStatus.IDLE,
    val remainingMillisAtLastCheckpoint: Long = 0L,
    val lastForegroundEnterTimestamp: Long = 0L,
    val protectedFromSuspension: Boolean = false
)
