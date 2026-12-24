package com.exittimer.app.ui.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.exittimer.app.data.AppTimerEntity
import com.exittimer.app.data.TimerStatus

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onStartMonitoring: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onStopAll: () -> Unit,
    onEmergencyStop: () -> Unit,
    onOpenConfig: () -> Unit,
    onOpenDeviceOwnerSetup: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("APP EXIT TIMER") },
                actions = {
                    TextButton(onClick = onOpenConfig) { Text("KONFIGURASI") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {

            if (!state.isDeviceOwner) {
                CompatibilityWarningBanner(onOpenDeviceOwnerSetup)
            }

            StatusPanel(state = state)

            Divider()

            MainControlsRow(
                monitoringActive = state.monitoringActive,
                onStartMonitoring = onStartMonitoring,
                onPauseAll = onPauseAll,
                onResumeAll = onResumeAll,
                onStopAll = onStopAll,
                onEmergencyStop = onEmergencyStop
            )

            Divider()

            if (state.targets.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Belum ada aplikasi target. Tap KONFIGURASI untuk menambahkan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn {
                    items(state.targets, key = { it.packageName }) { entity ->
                        TargetRow(
                            entity = entity,
                            onToggle = { enabled -> viewModel.toggleTarget(entity.packageName, enabled) }
                        )
                        Divider(thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompatibilityWarningBanner(onOpenDeviceOwnerSetup: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.error.copy(alpha = 0.15f)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Hard termination TIDAK AKTIF",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    "Perangkat ini belum dikonfigurasi sebagai Device Owner. Tanpa itu, aplikasi " +
                        "TIDAK DAPAT secara sah menghentikan paksa proses aplikasi lain. Tidak ada " +
                        "simulasi atau klaim keberhasilan palsu akan ditampilkan.",
                    style = MaterialTheme.typography.bodyMedium
                )
                TextButton(onClick = onOpenDeviceOwnerSetup, contentPadding = PaddingValues(0.dp)) {
                    Text("Lihat langkah aktivasi")
                }
            }
        }
    }
}

@Composable
private fun StatusPanel(state: DashboardUiState) {
    val counting = state.targets.count { it.status == TimerStatus.COUNTING_DOWN }
    Row(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StatusMetric("STATUS", if (state.monitoringActive) "AKTIF" else "NONAKTIF")
        StatusMetric("TERPILIH", state.targets.size.toString())
        StatusMetric("COUNTDOWN AKTIF", counting.toString())
    }
}

@Composable
private fun StatusMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun MainControlsRow(
    monitoringActive: Boolean,
    onStartMonitoring: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onStopAll: () -> Unit,
    onEmergencyStop: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!monitoringActive) {
            Button(onClick = onStartMonitoring, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text("START")
            }
        } else {
            OutlinedButton(onClick = onPauseAll, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Pause, contentDescription = null)
                Text("PAUSE ALL")
            }
            OutlinedButton(onClick = onResumeAll, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text("RESUME")
            }
            OutlinedButton(onClick = onStopAll, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Stop, contentDescription = null)
                Text("STOP")
            }
        }
    }
    Button(
        onClick = onEmergencyStop,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
    ) {
        Text("EMERGENCY STOP")
    }
}

@Composable
private fun TargetRow(entity: AppTimerEntity, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(entity.label, style = MaterialTheme.typography.titleMedium)
            Text(
                "${entity.packageName} — ${entity.durationMillis / 1000}s — ${entity.status.name}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = entity.enabled, onCheckedChange = onToggle)
    }
}
