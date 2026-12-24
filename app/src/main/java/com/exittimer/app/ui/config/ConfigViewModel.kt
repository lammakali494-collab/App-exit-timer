package com.exittimer.app.ui.config

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.exittimer.app.data.AppTimerEntity
import com.exittimer.app.data.AppTimerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

class ConfigViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppTimerRepository(application)
    private val packageManager: PackageManager = application.packageManager

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    init {
        loadInstalledLaunchableApps()
    }

    private fun loadInstalledLaunchableApps() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                packageManager.queryIntentActivities(launcherIntent, 0)
                    .mapNotNull { resolveInfo ->
                        val appInfo: ApplicationInfo = resolveInfo.activityInfo.applicationInfo
                        val pkg = appInfo.packageName
                        if (pkg == getApplication<Application>().packageName) return@mapNotNull null
                        InstalledAppInfo(
                            packageName = pkg,
                            label = packageManager.getApplicationLabel(appInfo).toString()
                        )
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.label.lowercase() }
            }
            _installedApps.value = apps
        }
    }

    fun saveTarget(app: InstalledAppInfo, durationMillis: Long) {
        viewModelScope.launch {
            val existing = repository.get(app.packageName)
            repository.save(
                existing?.copy(durationMillis = durationMillis, enabled = true)
                    ?: AppTimerEntity(
                        packageName = app.packageName,
                        label = app.label,
                        durationMillis = durationMillis,
                        enabled = true
                    )
            )
        }
    }

    companion object {
        val DURATION_PRESETS_MINUTES = listOf(5, 15, 30, 45, 60, 90, 120)
    }
}
