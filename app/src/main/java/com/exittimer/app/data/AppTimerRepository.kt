package com.exittimer.app.data

import android.content.Context
import kotlinx.coroutines.flow.Flow

class AppTimerRepository(context: Context) {
    private val dao = AppDatabase.get(context).appTimerDao()

    fun observeAll(): Flow<List<AppTimerEntity>> = dao.observeAll()

    suspend fun getEnabledTargets(): List<AppTimerEntity> = dao.getEnabledTargets()

    suspend fun get(packageName: String): AppTimerEntity? = dao.get(packageName)

    suspend fun save(entity: AppTimerEntity) = dao.upsert(entity)

    suspend fun remove(entity: AppTimerEntity) = dao.delete(entity)

    suspend fun setEnabled(packageName: String, enabled: Boolean) {
        val current = dao.get(packageName) ?: return
        dao.update(
            current.copy(
                enabled = enabled,
                status = if (enabled) TimerStatus.IDLE else TimerStatus.DISABLED
            )
        )
    }

    suspend fun checkpoint(packageName: String, status: TimerStatus, remainingMillis: Long, enteredAt: Long) =
        dao.checkpoint(packageName, status, remainingMillis, enteredAt)

    suspend fun setStatus(packageName: String, status: TimerStatus) =
        dao.setStatus(packageName, status)

    suspend fun pauseAll() = dao.setStatusForAllExcept(TimerStatus.PAUSED, TimerStatus.DISABLED)

    suspend fun resumeAll() = dao.setStatusForAllExcept(TimerStatus.IDLE, TimerStatus.DISABLED)
}
