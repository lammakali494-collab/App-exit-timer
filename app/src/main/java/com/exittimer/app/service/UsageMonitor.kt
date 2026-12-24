package com.exittimer.app.service

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

/**
 * Determines which package is currently in the foreground using UsageEvents
 * (ACTIVITY_RESUMED / ACTIVITY_PAUSED), which is far more precise and far less battery
 * costly than polling queryUsageStats() in a loop. Requires PACKAGE_USAGE_STATS, which is
 * a "special access" permission the user must grant manually under
 * Settings > Apps > Special access > Usage access — it cannot be requested via a runtime
 * permission dialog.
 */
class UsageMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val usageStatsManager =
        appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    private var lastEventTimestamp: Long = System.currentTimeMillis() - 2_000

    fun hasUsageAccess(): Boolean {
        val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Returns the package name that most recently moved to the foreground since the last
     * call, or null if no relevant event occurred. Call this every poll tick
     * (see MonitoringForegroundService's POLL_INTERVAL_MS).
     */
    fun pollForegroundChange(): ForegroundEvent? {
        val now = System.currentTimeMillis()
        val events = usageStatsManager.queryEvents(lastEventTimestamp, now)
        var latestResumed: String? = null
        var latestPaused: String? = null

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> latestResumed = event.packageName
                UsageEvents.Event.ACTIVITY_PAUSED -> latestPaused = event.packageName
            }
        }
        lastEventTimestamp = now

        return when {
            latestResumed != null -> ForegroundEvent.Entered(latestResumed)
            latestPaused != null -> ForegroundEvent.Left(latestPaused)
            else -> null
        }
    }

    sealed class ForegroundEvent(val packageName: String) {
        class Entered(packageName: String) : ForegroundEvent(packageName)
        class Left(packageName: String) : ForegroundEvent(packageName)
    }
}
