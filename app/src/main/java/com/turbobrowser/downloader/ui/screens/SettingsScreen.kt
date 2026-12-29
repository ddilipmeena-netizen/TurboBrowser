package com.turbobrowser.downloader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.turbobrowser.downloader.data.preferences.AppSettings
import com.turbobrowser.downloader.data.preferences.SearchEngine
import com.turbobrowser.downloader.ui.components.ConnectionCountSelector
import com.turbobrowser.downloader.ui.theme.CyanTurbo
import com.turbobrowser.downloader.ui.theme.NavyCard
import com.turbobrowser.downloader.ui.theme.NavyDeep
import com.turbobrowser.downloader.ui.theme.NavySurface
import com.turbobrowser.downloader.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onDefaultConnectionsChange: (Int) -> Unit,
    onMaxConcurrentChange: (Int) -> Unit,
    onDynamicStealingChange: (Boolean) -> Unit,
    onMaxRetriesChange: (Int) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onDesktopUaChange: (Boolean) -> Unit,
    onSearchEngineChange: (SearchEngine) -> Unit,
    onAutoResumeRefreshChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep)
    ) {
        Surface(color = NavySurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text("Turbo Settings", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Tune parallel connections, speed acceleration, and link-refresh behavior",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavyCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Speed & Acceleration", style = MaterialTheme.typography.titleMedium, color = CyanTurbo)
                        Spacer(Modifier.height(12.dp))
                        ConnectionCountSelector(
                            connections = settings.defaultConnections,
                            onConnectionsChange = onDefaultConnectionsChange
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Max Concurrent Downloads: ${settings.maxConcurrentDownloads}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Slider(
                            value = settings.maxConcurrentDownloads.toFloat(),
                            onValueChange = { onMaxConcurrentChange(it.toInt().coerceIn(1, 6)) },
                            valueRange = 1f..6f,
                            steps = 4,
                            colors = SliderDefaults.colors(thumbColor = CyanTurbo, activeTrackColor = CyanTurbo)
                        )
                        Spacer(Modifier.height(8.dp))
                        SettingsSwitchRow(
                            title = "Dynamic Work-Stealing",
                            subtitle = "Automatically splits slow segments in half when fast connections finish early",
                            checked = settings.dynamicWorkStealing,
                            onCheckedChange = onDynamicStealingChange
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Auto-Retry Attempts per Segment: ${settings.maxRetries}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Slider(
                            value = settings.maxRetries.toFloat(),
                            onValueChange = { onMaxRetriesChange(it.toInt().coerceIn(0, 10)) },
                            valueRange = 0f..10f,
                            steps = 9,
                            colors = SliderDefaults.colors(thumbColor = CyanTurbo, activeTrackColor = CyanTurbo)
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavyCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Link Expiration & Network", style = MaterialTheme.typography.titleMedium, color = CyanTurbo)
                        SettingsSwitchRow(
                            title = "Auto-resume exact browser refresh",
                            subtitle = "When refreshing an expired download in the browser, resume immediately if size & ETag match",
                            checked = settings.autoResumeOnExactRefresh,
                            onCheckedChange = onAutoResumeRefreshChange
                        )
                        SettingsSwitchRow(
                            title = "Wi-Fi Only Downloads",
                            subtitle = "Pause or hold downloads when on mobile data",
                            checked = settings.wifiOnly,
                            onCheckedChange = onWifiOnlyChange
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavyCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Browser", style = MaterialTheme.typography.titleMedium, color = CyanTurbo)
                        SettingsSwitchRow(
                            title = "Desktop User-Agent",
                            subtitle = "Request desktop versions of sites for direct download links",
                            checked = settings.desktopUserAgent,
                            onCheckedChange = onDesktopUaChange
                        )
                        Text("Search Engine", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SearchEngine.entries.forEach { engine ->
                                FilterChip(
                                    selected = settings.searchEngine == engine,
                                    onClick = { onSearchEngineChange(engine) },
                                    label = { Text(engine.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyanTurbo.copy(alpha = 0.2f),
                                        selectedLabelColor = CyanTurbo
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = CyanTurbo, checkedTrackColor = CyanTurbo.copy(alpha = 0.35f))
        )
    }
}
