package com.exittimer.app.ui.config

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ConfigScreen(
    viewModel: ConfigViewModel,
    onBack: () -> Unit
) {
    val apps by viewModel.installedApps.collectAsState()
    var selected by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var customMinutes by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Konfigurasi") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("KEMBALI") }
                }
            )
        }
    ) { padding ->
        Row(Modifier.padding(padding).fillMaxSize()) {

            // Left: installed app list (pemilihan aplikasi)
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(apps, key = { it.packageName }) { app ->
                    ListItem(
                        headlineContent = { Text(app.label) },
                        supportingContent = { Text(app.packageName, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.clickableRow { selected = app }
                    )
                    Divider(thickness = 0.5.dp)
                }
            }

            // Right: duration configuration for the selected app
            Column(
                modifier = Modifier.weight(1f).padding(12.dp)
            ) {
                if (selected == null) {
                    Text("Pilih aplikasi di sebelah kiri.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Durasi untuk ${selected!!.label}", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))

                    FlowPresetRow(
                        presets = ConfigViewModel.DURATION_PRESETS_MINUTES,
                        onPick = { minutes ->
                            viewModel.saveTarget(selected!!, minutes * 60_000L)
                            selected = null
                        }
                    )

                    Spacer(Modifier.height(12.dp))
                    Text("Durasi khusus (menit)", style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(
                        value = customMinutes,
                        onValueChange = { customMinutes = it.filter(Char::isDigit) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val minutes = customMinutes.toLongOrNull() ?: return@Button
                            viewModel.saveTarget(selected!!, minutes * 60_000L)
                            selected = null
                            customMinutes = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("SIMPAN")
                    }
                }
            }
        }
    }
}

@Composable
private fun FlowPresetRow(presets: List<Int>, onPick: (Int) -> Unit) {
    Column {
        presets.chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowItems.forEach { minutes ->
                    OutlinedButton(onClick = { onPick(minutes) }) { Text("${minutes}m") }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

// Small helper to keep ListItem clickable without pulling in Material ripple boilerplate inline above.
private fun Modifier.clickableRow(onClick: () -> Unit): Modifier =
    this.then(androidx.compose.foundation.clickable(onClick = onClick))
