package com.exittimer.app.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.exittimer.app.admin.DeviceOwnerManager
import com.exittimer.app.data.AppTimerEntity
import com.exittimer.app.data.AppTimerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val targets: List<AppTimerEntity> = emptyList(),
    val isDeviceOwner: Boolean = false,
    val monitoringActive: Boolean = false
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppTimerRepository(application)
    private val deviceOwnerManager = DeviceOwnerManager(application)

    private val monitoringActiveFlow = MutableStateFlow(false)

    val uiState: StateFlow<DashboardUiState> = combine(
        repository.observeAll(),
        monitoringActiveFlow
    ) { targets, active ->
        DashboardUiState(
            targets = targets,
            isDeviceOwner = deviceOwnerManager.isDeviceOwner(),
            monitoringActive = active
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    fun setMonitoringActive(active: Boolean) {
        monitoringActiveFlow.value = active
    }

    fun toggleTarget(packageName: String, enabled: Boolean) {
        viewModelScope.launch { repository.setEnabled(packageName, enabled) }
    }

    fun removeTarget(entity: AppTimerEntity) {
        viewModelScope.launch { repository.remove(entity) }
    }

    fun refreshDeviceOwnerStatus() {
        monitoringActiveFlow.value = monitoringActiveFlow.value // no-op trigger; recombination reads isDeviceOwner fresh
    }
}
