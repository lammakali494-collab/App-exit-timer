package com.exittimer.app.service

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.exittimer.app.AppExitTimerApplication
import com.exittimer.app.MainActivity
import com.exittimer.app.R
import com.exittimer.app.admin.DeviceOwnerManager
import com.exittimer.app.data.AppTimerRepository
import com.exittimer.app.data.TimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.os.Handler
import android.os.HandlerThread
import android.app.PendingIntent

/**
 * Drives the state machine described in the spec:
 *
 *   APP LAUNCH -> COUNTDOWN -> FORCE CLOSE -> WAITING -> APP REOPEN -> COUNTDOWN -> ...
 *
 * One timer per monitored package, independent of the others. The service polls
 * UsageEvents at a fixed interval (not a tight busy loop) and keeps per-package countdown
 * state in memory, checkpointing to Room only on transitions so the UI (Dashboard) reflects
 * live state via Room's Flow without the service needing to push anything to it directly.
 */
class MonitoringForegroundService : Service() {

    private val handlerThread = HandlerThread("ExitTimerMonitor").apply { start() }
    private val serviceJob = SupervisorJob()
    private lateinit var scope: CoroutineScope

    private lateinit var repository: AppTimerRepository
    private lateinit var usageMonitor: UsageMonitor
    private lateinit var deviceOwnerManager: DeviceOwnerManager
    private lateinit var preferencesManager: com.exittimer.app.util.PreferencesManager

    // In-memory countdown state: packageName -> millis remaining at last tick.
    private val remainingMillis = HashMap<String, Long>()
    // packageName -> currently in foreground per our own tracking (avoids re-querying DB every tick)
    private val foregroundSet = HashSet<String>()

    private var globallyPaused = false
    private var tickerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val dispatcher = Handler(handlerThread.looper).asCoroutineDispatcher("ExitTimerMonitorDispatcher")
        scope = CoroutineScope(serviceJob + dispatcher)

        repository = AppTimerRepository(applicationContext)
        usageMonitor = UsageMonitor(applicationContext)
        deviceOwnerManager = DeviceOwnerManager(applicationContext)
        preferencesManager = com.exittimer.app.util.PreferencesManager(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALL -> {
                scope.launch { preferencesManager.setMonitoringActive(false) }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_ALL -> {
                globallyPaused = true
                scope.launch { repository.pauseAll() }
                startForeground(NOTIFICATION_ID, buildStatusNotification("Dijeda"))
                return START_STICKY
            }
            ACTION_RESUME_ALL -> {
                globallyPaused = false
                scope.launch {
                    repository.resumeAll()
                    preferencesManager.setMonitoringActive(true)
                }
                startForeground(NOTIFICATION_ID, buildStatusNotification("Memantau"))
                if (tickerJob == null) tickerJob = scope.launch { runLoop() }
                return START_STICKY
            }
            ACTION_EMERGENCY_STOP -> {
                scope.launch {
                    repository.pauseAll()
                    preferencesManager.setMonitoringActive(false)
                }
                globallyPaused = true
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        scope.launch { preferencesManager.setMonitoringActive(true) }
        startForeground(NOTIFICATION_ID, buildStatusNotification("Memantau"))
        if (tickerJob == null) {
            tickerJob = scope.launch { runLoop() }
        }
        return START_STICKY
    }

    private suspend fun runLoop() {
        if (!usageMonitor.hasUsageAccess()) {
            updateStatusNotification("Izin Usage Access belum diberikan")
            return
        }

        while (true) {
            if (!globallyPaused) {
                tick()
            }
            delay(POLL_INTERVAL_MS)
        }
    }

    private suspend fun tick() {
        val targets = repository.getEnabledTargets().associateBy { it.packageName }
        if (targets.isEmpty()) return

        // 1. Update foreground/background transitions for targets we care about.
        usageMonitor.pollForegroundChange()?.let { event ->
            val pkg = event.packageName
            if (pkg in targets) {
                when (event) {
                    is UsageMonitor.ForegroundEvent.Entered -> onTargetEnteredForeground(pkg, targets.getValue(pkg).durationMillis)
                    is UsageMonitor.ForegroundEvent.Left -> onTargetLeftForeground(pkg)
                }
            }
        }

        // 2. Decrement countdowns for everything currently tracked as foreground.
        val now = System.currentTimeMillis()
        for (pkg in foregroundSet.toList()) {
            val entity = targets[pkg] ?: continue
            if (entity.status == TimerStatus.PAUSED) continue

            val remaining = (remainingMillis[pkg] ?: entity.durationMillis) - POLL_INTERVAL_MS
            remainingMillis[pkg] = remaining

            if (remaining <= 0L) {
                performHardStop(pkg, entity.durationMillis)
            } else {
                repository.checkpoint(pkg, TimerStatus.COUNTING_DOWN, remaining, now)
            }
        }
    }

    private suspend fun onTargetEnteredForeground(packageName: String, durationMillis: Long) {
        foregroundSet.add(packageName)
        remainingMillis[packageName] = durationMillis
        repository.checkpoint(packageName, TimerStatus.COUNTING_DOWN, durationMillis, System.currentTimeMillis())
    }

    private suspend fun onTargetLeftForeground(packageName: String) {
        // App was backgrounded by the user manually (not by our hard stop). Per spec there
        // is no explicit "pause on background" requirement beyond the countdown always
        // restarting from full duration on the NEXT reopen, so we simply clear in-memory
        // state and mark IDLE; onTargetEnteredForeground will reset to full duration again.
        foregroundSet.remove(packageName)
        remainingMillis.remove(packageName)
        repository.setStatus(packageName, TimerStatus.IDLE)
    }

    private suspend fun performHardStop(packageName: String, originalDurationMillis: Long) {
        foregroundSet.remove(packageName)
        remainingMillis.remove(packageName)

        val succeeded = deviceOwnerManager.hardStopAndReleaseForNextLaunch(packageName)

        repository.checkpoint(
            packageName,
            TimerStatus.IDLE,
            originalDurationMillis,
            System.currentTimeMillis()
        )

        notifyHardStopResult(packageName, succeeded)
    }

    private fun notifyHardStopResult(packageName: String, succeeded: Boolean) {
        val text = if (succeeded) {
            "Waktu habis — $packageName dihentikan."
        } else {
            "Waktu habis — gagal menghentikan $packageName (Device Owner tidak aktif)."
        }
        val notification = NotificationCompat.Builder(this, AppExitTimerApplication.CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("App Exit Timer")
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        getSystemService(android.app.NotificationManager::class.java)
            .notify(packageName.hashCode(), notification)
    }

    private fun buildStatusNotification(statusText: String): Notification {
        val contentIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, AppExitTimerApplication.CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle("App Exit Timer")
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(contentIntent)
            .build()
    }

    private fun updateStatusNotification(statusText: String) {
        getSystemService(android.app.NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildStatusNotification(statusText))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        tickerJob?.cancel()
        serviceJob.cancel()
        handlerThread.quitSafely()
        super.onDestroy()
    }

    companion object {
        const val POLL_INTERVAL_MS = 1_000L
        const val NOTIFICATION_ID = 1001

        const val ACTION_STOP_ALL = "com.exittimer.app.action.STOP_ALL"
        const val ACTION_PAUSE_ALL = "com.exittimer.app.action.PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.exittimer.app.action.RESUME_ALL"
        const val ACTION_EMERGENCY_STOP = "com.exittimer.app.action.EMERGENCY_STOP"
    }
}
