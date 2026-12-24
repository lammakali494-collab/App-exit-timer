package com.exittimer.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.exittimer.app.admin.DeviceOwnerManager
import com.exittimer.app.service.MonitoringForegroundService
import com.exittimer.app.ui.config.ConfigScreen
import com.exittimer.app.ui.config.ConfigViewModel
import com.exittimer.app.ui.dashboard.DashboardScreen
import com.exittimer.app.ui.dashboard.DashboardViewModel
import com.exittimer.app.ui.theme.AppExitTimerTheme
import com.exittimer.app.ui.theme.ThemeMode

private sealed class Screen {
    object Dashboard : Screen()
    object Config : Screen()
    object DeviceOwnerSetup : Screen()
}

class MainActivity : ComponentActivity() {

    private val dashboardViewModel: DashboardViewModel by lazy {
        androidx.lifecycle.ViewModelProvider(this)[DashboardViewModel::class.java]
    }
    private val configViewModel: ConfigViewModel by lazy {
        androidx.lifecycle.ViewModelProvider(this)[ConfigViewModel::class.java]
    }

    private lateinit var deviceOwnerManager: DeviceOwnerManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        deviceOwnerManager = DeviceOwnerManager(this)

        setContent {
            var screen by remember { mutableStateOf<Screen>(Screen.Dashboard) }
            var themeMode by remember { mutableStateOf(ThemeMode.FOLLOW_SYSTEM) }
            var monitoringActive by remember { mutableStateOf(false) }

            AppExitTimerTheme(themeMode = themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    when (screen) {
                        is Screen.Dashboard -> DashboardScreen(
                            viewModel = dashboardViewModel,
                            onStartMonitoring = {
                                startMonitoringService(MonitoringForegroundService.ACTION_RESUME_ALL)
                                monitoringActive = true
                                dashboardViewModel.setMonitoringActive(true)
                            },
                            onPauseAll = { startMonitoringService(MonitoringForegroundService.ACTION_PAUSE_ALL) },
                            onResumeAll = { startMonitoringService(MonitoringForegroundService.ACTION_RESUME_ALL) },
                            onStopAll = {
                                startMonitoringService(MonitoringForegroundService.ACTION_STOP_ALL)
                                monitoringActive = false
                                dashboardViewModel.setMonitoringActive(false)
                            },
                            onEmergencyStop = {
                                startMonitoringService(MonitoringForegroundService.ACTION_EMERGENCY_STOP)
                                monitoringActive = false
                                dashboardViewModel.setMonitoringActive(false)
                            },
                            onOpenConfig = { screen = Screen.Config },
                            onOpenDeviceOwnerSetup = { screen = Screen.DeviceOwnerSetup }
                        )
                        is Screen.Config -> ConfigScreen(
                            viewModel = configViewModel,
                            onBack = { screen = Screen.Dashboard }
                        )
                        is Screen.DeviceOwnerSetup -> DeviceOwnerSetupScreen(
                            command = deviceOwnerManager.provisioningCommand(),
                            isDeviceOwner = deviceOwnerManager.isDeviceOwner(),
                            onOpenUsageAccessSettings = {
                                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            },
                            onBack = { screen = Screen.Dashboard }
                        )
                    }
                }
            }
        }
    }

    private fun startMonitoringService(action: String) {
        val intent = Intent(this, MonitoringForegroundService::class.java).setAction(action)
        ContextCompat.startForegroundService(this, intent)
    }
}

@Composable
private fun DeviceOwnerSetupScreen(
    command: String,
    isDeviceOwner: Boolean,
    onOpenUsageAccessSettings: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Aktivasi Device Owner") },
                navigationIcon = { TextButton(onClick = onBack) { Text("KEMBALI") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp).fillMaxSize()
        ) {
            Text(
                "Status saat ini: ${if (isDeviceOwner) "DEVICE OWNER AKTIF" else "BUKAN DEVICE OWNER"}",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Hard termination (force-close) hanya tersedia ketika aplikasi ini terdaftar " +
                    "sebagai Device Owner. Ini adalah mode pengelolaan perangkat resmi Android, " +
                    "umumnya dipakai oleh aplikasi MDM/kiosk perusahaan. Device Owner HANYA " +
                    "dapat diaktifkan melalui ADB dan HANYA jika perangkat belum memiliki akun " +
                    "apa pun (akun Google, dll.) yang terpasang.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(16.dp))
            Text("Langkah (Windows, dengan Android SDK Platform-Tools terpasang):", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("1. Factory reset perangkat, lewati semua proses login akun saat setup awal.")
            Text("2. Aktifkan USB debugging (Developer Options) dan hubungkan ke PC.")
            Text("3. Jalankan di Command Prompt / PowerShell:")
            Spacer(Modifier.height(6.dp))
            CommandBox(command)
            Spacer(Modifier.height(16.dp))
            Text(
                "Jika perintah di atas gagal dengan pesan terkait akun aktif, hapus semua akun " +
                    "di perangkat (Settings > Accounts) lalu ulangi, atau lakukan factory reset.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(16.dp))
            Divider()
            Spacer(Modifier.height(16.dp))
            Text("Izin lain yang juga wajib diaktifkan manual:", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Button(onClick = onOpenUsageAccessSettings) {
                Text("BUKA PENGATURAN USAGE ACCESS")
            }
        }
    }
}

@Composable
private fun CommandBox(text: String) {
    androidx.compose.foundation.text.selection.SelectionContainer {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(10.dp)
        )
    }
}

private fun Modifier.background(color: androidx.compose.ui.graphics.Color) =
    this.then(androidx.compose.foundation.background(color))
