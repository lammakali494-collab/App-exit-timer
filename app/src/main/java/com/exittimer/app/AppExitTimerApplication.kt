package com.exittimer.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class AppExitTimerApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val manager = getSystemService(NotificationManager::class.java)

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MONITORING,
                "Monitoring Status",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Status pemantauan aplikasi yang sedang berjalan (foreground service)."
            }
        )

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_EVENTS,
                "Timer Events",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifikasi saat aplikasi target dihentikan paksa."
            }
        )
    }

    companion object {
        const val CHANNEL_MONITORING = "monitoring_status"
        const val CHANNEL_EVENTS = "timer_events"
    }
}
