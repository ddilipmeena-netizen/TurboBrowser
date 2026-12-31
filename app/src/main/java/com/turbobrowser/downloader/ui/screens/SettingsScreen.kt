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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.turbobrowser.downloader.BuildConfig
import com.turbobrowser.downloader.ads.AdMobConfig
import com.turbobrowser.downloader.ads.StartupAdFormat
import com.turbobrowser.downloader.browser.NewsLanguage
import com.turbobrowser.downloader.data.preferences.AppSettings
import com.turbobrowser.downloader.data.preferences.SearchEngine
import com.turbobrowser.downloader.ui.components.ConnectionCountSelector
import com.turbobrowser.downloader.ui.theme.CyanTurbo
import com.turbobrowser.downloader.ui.theme.EmeraldDone

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit = {},
    onDefaultConnectionsChange: (Int) -> Unit,
    onMaxConcurrentChange: (Int) -> Unit,
    onDynamicStealingChange: (Boolean) -> Unit,
    onMaxRetriesChange: (Int) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onDesktopUaChange: (Boolean) -> Unit,
    onAddDesktopModeDomain: (String) -> Unit,
    onRemoveDesktopModeDomain: (String) -> Unit,
    onSearchEngineChange: (SearchEngine) -> Unit,
    onAutoResumeRefreshChange: (Boolean) -> Unit,
    onPromptRefreshOnExpireChange: (Boolean) -> Unit,
    onAdBlockChange: (Boolean) -> Unit,
    onRedirectGuardChange: (Boolean) -> Unit,
    onAddCustomBlockedDomain: (String) -> Unit,
    onRemoveCustomBlockedDomain: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onAutoSaveChange: (Boolean) -> Unit,
    onPickCustomFolder: () -> Unit,
    onSelectPresetFolder: (label: String) -> Unit,
    onNewsEnabledChange: (Boolean) -> Unit,
    onNewsLanguageChange: (NewsLanguage) -> Unit,
    onSaveAdMobConfig: (enabled: Boolean, useTestAds: Boolean, format: StartupAdFormat, adUnitId: String) -> Unit,
    onPreviewAdMob: (enabled: Boolean, useTestAds: Boolean, format: StartupAdFormat, adUnitId: String) -> Unit,
    isBatteryOptimizationIgnored: Boolean,
    onRequestBatteryOptimization: () -> Unit,
    onOpenIncognitoTab: () -> Unit
) {
    var customDomainInput by remember { mutableStateOf("") }
    var desktopDomainInput by remember { mutableStateOf("") }
    var adEnabledDraft by remember(settings.startupAdEnabled) { mutableStateOf(settings.startupAdEnabled) }
    var adTestModeDraft by remember(settings.adMobUseTestAds) { mutableStateOf(settings.adMobUseTestAds) }
    var adFormatDraft by remember(settings.adMobFormat) { mutableStateOf(settings.adMobFormat) }
    var adUnitIdDraft by remember(settings.adMobAdUnitId) { mutableStateOf(settings.adMobAdUnitId) }
    var maxConcurrentDraft by remember(settings.maxConcurrentDownloads) { mutableFloatStateOf(settings.maxConcurrentDownloads.toFloat()) }
    var maxRetriesDraft by remember(settings.maxRetries) { mutableFloatStateOf(settings.maxRetries.toFloat()) }
    val unitIdHint = remember(adUnitIdDraft) { AdMobConfig.validationHint(adUnitIdDraft) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to browser",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Turbo Settings", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "News language, startup ad, download folder, speed & privacy",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = CyanTurbo, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download Folder & Auto-Save", style = MaterialTheme.typography.titleMedium, color = CyanTurbo)
                        }
                        SettingsSwitchRow(
                            title = "Auto-Save Completed Downloads",
                            subtitle = "Automatically save finished files straight into your selected folder",
                            checked = settings.autoSaveToPublicDownloads,
                            onCheckedChange = onAutoSaveChange
                        )
                        Text(
                            text = "Current folder: ${settings.downloadFolderLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = settings.downloadFolderUri == null && settings.downloadFolderLabel == "Downloads/TurboBrowser",
                                onClick = { onSelectPresetFolder("Downloads/TurboBrowser") },
                                label = { Text("Downloads/TurboBrowser") }
                            )
                            FilterChip(
                                selected = settings.downloadFolderUri == null && settings.downloadFolderLabel == "Downloads",
                                onClick = { onSelectPresetFolder("Downloads") },
                                label = { Text("Downloads") }
                            )
                        }
                        Button(
                            onClick = onPickCustomFolder,
                            colors = ButtonDefaults.buttonColors(containerColor = CyanTurbo),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Choose Custom Folder", color = Color.White)
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Newspaper, contentDescription = null, tint = CyanTurbo, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Latest News", style = MaterialTheme.typography.titleMedium, color = CyanTurbo)
                        }
                        SettingsSwitchRow(
                            title = "Show Latest News on Home",
                            subtitle = "Displays top India headlines from Google News RSS on the browser home screen",
                            checked = settings.newsEnabled,
                            onCheckedChange = onNewsEnabledChange
                        )
                        Text("News Language", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NewsLanguage.entries.forEach { language ->
                                FilterChip(
                                    selected = settings.newsLanguage == language,
                                    onClick = { onNewsLanguageChange(language) },
                                    label = { Text(language.label) },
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

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    val isSampleManifestApp = AdMobConfig.isSampleAppId(BuildConfig.ADMOB_APP_ID)
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Campaign, contentDescription = null, tint = EmeraldDone, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Startup Ad (Google AdMob)", style = MaterialTheme.typography.titleMedium, color = EmeraldDone)
                        }
                        SettingsSwitchRow(
                            title = "Show AdMob Ad on Browser Launch",
                            subtitle = "Shows once per launch using the native Google Mobile Ads SDK (no blank WebView popup).",
                            checked = adEnabledDraft,
                            onCheckedChange = { adEnabledDraft = it }
                        )
                        Text("Ad Format", style = MaterialTheme.typography.titleMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StartupAdFormat.entries.forEach { format ->
                                FilterChip(
                                    selected = adFormatDraft == format,
                                    onClick = { adFormatDraft = format },
                                    label = { Text(format.label) }
                                )
                            }
                        }
                        SettingsSwitchRow(
                            title = "Use Google Test Ads (Safe Mode)",
                            subtitle = "Recommended while testing. Always fills a real 'Test Ad' with zero risk to your AdMob account.",
                            checked = adTestModeDraft,
                            onCheckedChange = { adTestModeDraft = it }
                        )
                        OutlinedTextField(
                            value = adUnitIdDraft,
                            onValueChange = { adUnitIdDraft = it },
                            label = { Text("AdMob Ad Unit ID (ca-app-pub-.../...)") },
                            supportingText = unitIdHint?.let { hint ->
                                { Text(hint, color = Color(0xFFF59E0B)) }
                            },
                            isError = unitIdHint != null && !adTestModeDraft,
                            enabled = !adTestModeDraft,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = if (isSampleManifestApp) {
                                "App ID in APK: ${BuildConfig.ADMOB_APP_ID} (Google Test App ID). Share your real AdMob App ID (ca-app-pub-...~...) when ready to switch live."
                            } else {
                                "App ID in APK: ${BuildConfig.ADMOB_APP_ID} (Live)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSaveAdMobConfig(adEnabledDraft, adTestModeDraft, adFormatDraft, adUnitIdDraft)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CyanTurbo),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save Ad Settings", color = Color.White)
                            }
                            OutlinedButton(
                                onClick = {
                                    onPreviewAdMob(adEnabledDraft, adTestModeDraft, adFormatDraft, adUnitIdDraft)
                                },
                                enabled = adTestModeDraft || AdMobConfig.isValidUnitId(adUnitIdDraft)
                            ) {
                                Text("Preview")
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = EmeraldDone, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Privacy, Ad Block & Redirect Guard", style = MaterialTheme.typography.titleMedium, color = EmeraldDone)
                        }
                        SettingsSwitchRow(
                            title = "Ad & Tracker Blocker",
                            subtitle = "Blocks known ad networks, pop-unders, trackers, and collapses ad banners",
                            checked = settings.adBlockEnabled,
                            onCheckedChange = onAdBlockChange
                        )
                        SettingsSwitchRow(
                            title = "Redirect Guard (Anti-Hijack)",
                            subtitle = "Blocks popup/overlay redirect traps & shows one-tap 'Back to Site' past multi-click redirects",
                            checked = settings.redirectGuardEnabled,
                            onCheckedChange = onRedirectGuardChange
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onClearSearchHistory,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Clear Searches")
                            }
                            OutlinedButton(
                                onClick = onClearHistory,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Clear History", color = Color(0xFFEF4444))
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenIncognitoTab,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                tint = Color(0xFFC084FC),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Open New Incognito Tab", color = Color(0xFFC084FC))
                        }

                        Text("Custom Blocked Domains", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customDomainInput,
                                onValueChange = { customDomainInput = it },
                                label = { Text("ads.example.com") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    onAddCustomBlockedDomain(customDomainInput)
                                    customDomainInput = ""
                                },
                                enabled = customDomainInput.contains('.'),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldDone)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Block domain", modifier = Modifier.size(18.dp))
                            }
                        }

                        if (settings.customBlockedDomains.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                settings.customBlockedDomains.sorted().forEach { domain ->
                                    InputChip(
                                        selected = false,
                                        onClick = { onRemoveCustomBlockedDomain(domain) },
                                        label = { Text(domain) },
                                        trailingIcon = {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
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
                            "Max Concurrent Downloads: ${maxConcurrentDraft.toInt().coerceIn(1, 6)}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Slider(
                            value = maxConcurrentDraft,
                            onValueChange = { maxConcurrentDraft = it },
                            onValueChangeFinished = {
                                onMaxConcurrentChange(maxConcurrentDraft.toInt().coerceIn(1, 6))
                            },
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
                            "Auto-Retry Attempts per Segment: ${maxRetriesDraft.toInt().coerceIn(0, 10)}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Slider(
                            value = maxRetriesDraft,
                            onValueChange = { maxRetriesDraft = it },
                            onValueChangeFinished = {
                                onMaxRetriesChange(maxRetriesDraft.toInt().coerceIn(0, 10))
                            },
                            valueRange = 0f..10f,
                            steps = 9,
                            colors = SliderDefaults.colors(thumbColor = CyanTurbo, activeTrackColor = CyanTurbo)
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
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
                            title = "Popup to Open Source Site on Expire",
                            subtitle = "After retrying connections, show a popup to redirect back to the website where the file was downloaded",
                            checked = settings.promptRefreshOnExpire,
                            onCheckedChange = onPromptRefreshOnExpireChange
                        )
                        SettingsSwitchRow(
                            title = "Wi-Fi Only Downloads",
                            subtitle = "Pause or hold downloads when on mobile data",
                            checked = settings.wifiOnly,
                            onCheckedChange = onWifiOnlyChange
                        )
                        Text(
                            text = if (isBatteryOptimizationIgnored) {
                                "Background downloads: Unrestricted (recommended)"
                            } else {
                                "Background downloads: Restricted by battery saver (may pause when phone locks)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isBatteryOptimizationIgnored) EmeraldDone else Color(0xFFF59E0B)
                        )
                        if (!isBatteryOptimizationIgnored) {
                            OutlinedButton(
                                onClick = onRequestBatteryOptimization,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Allow Background Downloads (Screen Locked)")
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Browser", style = MaterialTheme.typography.titleMedium, color = CyanTurbo)
                        SettingsSwitchRow(
                            title = "Desktop User-Agent (All Sites)",
                            subtitle = "Force desktop version on every website. Use the list below for specific sites only.",
                            checked = settings.desktopUserAgent,
                            onCheckedChange = onDesktopUaChange
                        )
                        Text("Desktop Mode Websites (Per-Site)", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = desktopDomainInput,
                                onValueChange = { desktopDomainInput = it },
                                label = { Text("drive.google.com") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    onAddDesktopModeDomain(desktopDomainInput)
                                    desktopDomainInput = ""
                                },
                                enabled = desktopDomainInput.contains('.'),
                                colors = ButtonDefaults.buttonColors(containerColor = CyanTurbo)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add desktop site", modifier = Modifier.size(18.dp))
                            }
                        }
                        if (settings.desktopModeDomains.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                settings.desktopModeDomains.sorted().forEach { domain ->
                                    InputChip(
                                        selected = false,
                                        onClick = { onRemoveDesktopModeDomain(domain) },
                                        label = { Text(domain) },
                                        trailingIcon = {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                                        }
                                    )
                                }
                            }
                        }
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
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = CyanTurbo, checkedTrackColor = CyanTurbo.copy(alpha = 0.35f))
        )
    }
}
