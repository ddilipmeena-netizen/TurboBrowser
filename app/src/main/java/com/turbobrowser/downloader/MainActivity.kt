package com.turbobrowser.downloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.turbobrowser.downloader.ads.AdMobManager
import com.turbobrowser.downloader.ads.StartupAdFormat
import com.turbobrowser.downloader.data.model.DownloadStatus
import com.turbobrowser.downloader.data.model.DownloadWithSegments
import com.turbobrowser.downloader.engine.RefreshValidationResult
import com.turbobrowser.downloader.service.DownloadService
import com.turbobrowser.downloader.ui.MainTab
import com.turbobrowser.downloader.ui.MainViewModel
import com.turbobrowser.downloader.ui.components.AddDownloadDialog
import com.turbobrowser.downloader.ui.components.ConfirmDownloadDialog
import com.turbobrowser.downloader.ui.components.ConfirmRefreshMatchDialog
import com.turbobrowser.downloader.ui.components.ExpiredLinkRedirectDialog
import com.turbobrowser.downloader.ui.components.PasteRefreshLinkDialog
import com.turbobrowser.downloader.ui.components.StartupAdDialog
import com.turbobrowser.downloader.ui.screens.BrowserScreen
import com.turbobrowser.downloader.ui.screens.DownloadsScreen
import com.turbobrowser.downloader.ui.screens.SettingsScreen
import com.turbobrowser.downloader.ui.theme.AmberExpired
import com.turbobrowser.downloader.ui.theme.LocalTurboPalette
import com.turbobrowser.downloader.ui.theme.TurboBrowserTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val batteryOptIgnoredState = mutableStateOf(true)

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully */ }

    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val label = uri.lastPathSegment
                ?.substringAfter(':')
                ?.trim('/')
                ?.takeIf { it.isNotBlank() }
                ?: "Custom Folder"
            viewModel.setDownloadFolder(uri.toString(), label)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        batteryOptIgnoredState.value = isIgnoringBatteryOptimizations()
        requestNotificationPermissionIfNeeded()
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            TurboBrowserTheme(nightMode = settings.nightMode) {
                val palette = LocalTurboPalette.current
                val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
                val downloads by viewModel.downloads.collectAsStateWithLifecycle()
                val speedDialItems by viewModel.speedDialItems.collectAsStateWithLifecycle()
                val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
                val historyItems by viewModel.historyItems.collectAsStateWithLifecycle()
                val searchHistoryItems by viewModel.searchHistoryItems.collectAsStateWithLifecycle()
                val browserTabs by viewModel.browserTabs.collectAsStateWithLifecycle()
                val activeBrowserTabId by viewModel.activeBrowserTabId.collectAsStateWithLifecycle()
                val refreshMode by viewModel.refreshMode.collectAsStateWithLifecycle()
                val pendingDownload by viewModel.pendingDownload.collectAsStateWithLifecycle()
                val pendingRefreshDecision by viewModel.pendingRefreshDecision.collectAsStateWithLifecycle()
                val validatingRefresh by viewModel.validatingRefresh.collectAsStateWithLifecycle()
                val totalBlockedAds by viewModel.totalBlockedAds.collectAsStateWithLifecycle()
                val googleSuggestions by viewModel.googleSuggestions.collectAsStateWithLifecycle()
                val newsArticles by viewModel.newsArticles.collectAsStateWithLifecycle()
                val newsLoading by viewModel.newsLoading.collectAsStateWithLifecycle()
                val newsError by viewModel.newsError.collectAsStateWithLifecycle()
                val startupAdRequest by viewModel.startupAdRequest.collectAsStateWithLifecycle()
                val lastClosedTab by viewModel.lastClosedTab.collectAsStateWithLifecycle()
                val pendingExpiredPrompt by viewModel.pendingExpiredPrompt.collectAsStateWithLifecycle()

                var showAddDialog by remember { mutableStateOf(false) }
                var pasteRefreshTarget by remember { mutableStateOf<DownloadWithSegments?>(null) }
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    viewModel.uiMessages.collect { msg ->
                        snackbarHostState.showSnackbar(msg)
                    }
                }

                // Back from Downloads/Settings returns smoothly to Browser
                BackHandler(enabled = selectedTab != MainTab.BROWSER) {
                    viewModel.selectTab(MainTab.BROWSER)
                }

                val activeCount = downloads.count { it.task.status.isActive }
                val expiredCount = downloads.count { it.task.status == DownloadStatus.EXPIRED }

                Scaffold(
                    containerColor = palette.background,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(12.dp),
                                shadowElevation = 6.dp,
                                border = BorderStroke(1.dp, Color(0xFFD0D7DE)),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = data.visuals.message,
                                    color = Color(0xFF1F2329),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }
                    },
                    bottomBar = {
                        // Show clean NavigationBar only on Downloads/Settings; Browser uses its UC 5-icon bar!
                        if (selectedTab != MainTab.BROWSER) {
                            NavigationBar(containerColor = palette.surface) {
                                NavigationBarItem(
                                    selected = false,
                                    onClick = { viewModel.selectTab(MainTab.BROWSER) },
                                    icon = { Icon(Icons.Rounded.Public, contentDescription = "Browser") },
                                    label = { Text("Browser") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = palette.primary,
                                        selectedTextColor = palette.primary,
                                        unselectedIconColor = palette.textSecondary,
                                        unselectedTextColor = palette.textSecondary,
                                        indicatorColor = palette.elevated
                                    )
                                )
                                NavigationBarItem(
                                    selected = selectedTab == MainTab.DOWNLOADS,
                                    onClick = { viewModel.selectTab(MainTab.DOWNLOADS) },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                when {
                                                    expiredCount > 0 -> Badge(containerColor = AmberExpired) { Text("$expiredCount") }
                                                    activeCount > 0 -> Badge(containerColor = palette.primary) { Text("$activeCount") }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = "Downloads")
                                        }
                                    },
                                    label = { Text("Downloads") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = palette.primary,
                                        selectedTextColor = palette.primary,
                                        unselectedIconColor = palette.textSecondary,
                                        unselectedTextColor = palette.textSecondary,
                                        indicatorColor = palette.elevated
                                    )
                                )
                                NavigationBarItem(
                                    selected = selectedTab == MainTab.SETTINGS,
                                    onClick = { viewModel.selectTab(MainTab.SETTINGS) },
                                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                                    label = { Text("Settings") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = palette.primary,
                                        selectedTextColor = palette.primary,
                                        unselectedIconColor = palette.textSecondary,
                                        unselectedTextColor = palette.textSecondary,
                                        indicatorColor = palette.elevated
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        // Keep BrowserScreen always mounted so opening Downloads/Settings never destroys or reloads WebViews
                        BrowserScreen(
                            isBrowserVisible = selectedTab == MainTab.BROWSER,
                            tabs = browserTabs,
                            activeTabId = activeBrowserTabId,
                            lastClosedTab = lastClosedTab,
                            speedDialItems = speedDialItems,
                            bookmarks = bookmarks,
                            historyItems = historyItems,
                            searchHistoryItems = searchHistoryItems,
                            searchEngineName = settings.searchEngine.displayName,
                            googleSuggestions = googleSuggestions,
                            newsEnabled = settings.newsEnabled,
                            newsLanguage = settings.newsLanguage,
                            newsArticles = newsArticles,
                            newsLoading = newsLoading,
                            newsError = newsError,
                            downloads = downloads,
                            refreshMode = refreshMode,
                            desktopUserAgent = settings.desktopUserAgent,
                            desktopModeDomains = settings.desktopModeDomains,
                            nightMode = settings.nightMode,
                            adBlockEnabled = settings.adBlockEnabled,
                            redirectGuardEnabled = settings.redirectGuardEnabled,
                            totalBlockedAds = totalBlockedAds,
                            customBlockedDomains = settings.customBlockedDomains,
                            defaultConnections = settings.defaultConnections,
                            pendingNavCommand = viewModel.pendingNavCommand,
                            onAddressQueryChanged = viewModel::onAddressQueryChanged,
                            onClearGoogleSuggestions = viewModel::clearGoogleSuggestions,
                            onNewsLanguageChange = viewModel::setNewsLanguage,
                            onRefreshNews = { viewModel.loadNews(force = true) },
                            onNavigate = viewModel::navigateActiveTab,
                            onNewTab = { incognito -> viewModel.newBrowserTab(incognito = incognito) },
                            onSelectTab = viewModel::selectBrowserTab,
                            onCloseTab = viewModel::closeBrowserTab,
                            onCloseAllIncognito = viewModel::closeAllIncognitoTabs,
                            onCloseAllTabs = viewModel::closeAllTabs,
                            onUndoCloseTab = viewModel::reopenLastClosedTab,
                            onGoHome = viewModel::goHome,
                            onToggleDesktopUa = { viewModel.setDesktopUserAgent(!settings.desktopUserAgent) },
                            onToggleDesktopForSite = viewModel::toggleDesktopModeForUrl,
                            onToggleNightMode = { viewModel.setNightMode(!settings.nightMode) },
                            onToggleAdBlock = { viewModel.setAdBlockEnabled(!settings.adBlockEnabled) },
                            onToggleRedirectGuard = { viewModel.setRedirectGuardEnabled(!settings.redirectGuardEnabled) },
                            onBlockDomain = viewModel::addCustomBlockedDomain,
                            onPinCurrentSiteAsMain = viewModel::pinCurrentSiteAsMain,
                            onShowMessage = viewModel::showToast,
                            onToggleBookmark = viewModel::toggleBookmark,
                            onDeleteBookmark = viewModel::deleteBookmark,
                            onDeleteHistoryEntry = viewModel::deleteHistoryEntry,
                            onClearAllHistory = viewModel::clearAllHistory,
                            onDeleteSearchHistoryEntry = viewModel::deleteSearchHistoryEntry,
                            onClearSearchHistory = viewModel::clearSearchHistory,
                            onAddSpeedDial = viewModel::addSpeedDial,
                            onUpdateSpeedDial = viewModel::updateSpeedDial,
                            onDeleteSpeedDial = viewModel::deleteSpeedDial,
                            onMoveSpeedDial = viewModel::moveSpeedDial,
                            onResetSpeedDial = viewModel::resetSpeedDialDefaults,
                            onUpdateTabMeta = viewModel::updateBrowserTabMeta,
                            onBlockedAd = viewModel::incrementBlockedAds,
                            onDownloadIntercepted = viewModel::onBrowserDownloadIntercepted,
                            onCancelRefreshMode = viewModel::cancelRefreshMode,
                            onJumpToDownloads = { viewModel.selectTab(MainTab.DOWNLOADS) },
                            onOpenSettings = { viewModel.selectTab(MainTab.SETTINGS) },
                            onRequestExit = { exitAppCleanly() }
                        )

                        AnimatedVisibility(
                            visible = selectedTab == MainTab.DOWNLOADS,
                            enter = fadeIn(tween(180)) + slideInVertically(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                initialOffsetY = { it / 20 }
                            ),
                            exit = fadeOut(tween(150)) + slideOutVertically(
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                                targetOffsetY = { it / 20 }
                            ),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Surface(
                                color = palette.background,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                            ) {
                                DownloadsScreen(
                                    downloads = downloads,
                                    onAddClick = { showAddDialog = true },
                                    onPause = viewModel.coordinator::pause,
                                    onResume = viewModel.coordinator::resume,
                                    onPauseAll = viewModel.coordinator::pauseAll,
                                    onResumeAll = viewModel.coordinator::resumeAll,
                                    onDelete = viewModel.coordinator::delete,
                                    onClearCompleted = viewModel.coordinator::deleteCompleted,
                                    onRefreshInBrowser = viewModel::startBrowserLinkRefresh,
                                    onPasteNewLink = { pasteRefreshTarget = it },
                                    onOpenFile = { viewModel.coordinator.openDownloadedFile(it) },
                                    onShareFile = { viewModel.coordinator.shareDownloadedFile(it) },
                                    onExportFile = viewModel::exportToPublicDownloads
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = selectedTab == MainTab.SETTINGS,
                            enter = fadeIn(tween(180)) + slideInVertically(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                initialOffsetY = { it / 20 }
                            ),
                            exit = fadeOut(tween(150)) + slideOutVertically(
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                                targetOffsetY = { it / 20 }
                            ),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Surface(
                                color = palette.background,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                            ) {
                                SettingsScreen(
                                    settings = settings,
                                    onDefaultConnectionsChange = viewModel::setDefaultConnections,
                                    onMaxConcurrentChange = viewModel::setMaxConcurrentDownloads,
                                    onDynamicStealingChange = viewModel::setDynamicWorkStealing,
                                    onMaxRetriesChange = viewModel::setMaxRetries,
                                    onWifiOnlyChange = viewModel::setWifiOnly,
                                    onDesktopUaChange = viewModel::setDesktopUserAgent,
                                    onAddDesktopModeDomain = viewModel::addDesktopModeDomain,
                                    onRemoveDesktopModeDomain = viewModel::removeDesktopModeDomain,
                                    onSearchEngineChange = viewModel::setSearchEngine,
                                    onAutoResumeRefreshChange = viewModel::setAutoResumeOnExactRefresh,
                                    onPromptRefreshOnExpireChange = viewModel::setPromptRefreshOnExpire,
                                    onAdBlockChange = viewModel::setAdBlockEnabled,
                                    onRedirectGuardChange = viewModel::setRedirectGuardEnabled,
                                    onAddCustomBlockedDomain = viewModel::addCustomBlockedDomain,
                                    onRemoveCustomBlockedDomain = viewModel::removeCustomBlockedDomain,
                                    onClearHistory = viewModel::clearAllHistory,
                                    onClearSearchHistory = viewModel::clearSearchHistory,
                                    onAutoSaveChange = viewModel::setAutoSaveToPublicDownloads,
                                    onPickCustomFolder = { folderPickerLauncher.launch(null) },
                                    onSelectPresetFolder = { label -> viewModel.setDownloadFolder(null, label) },
                                    onNewsEnabledChange = viewModel::setNewsEnabled,
                                    onNewsLanguageChange = viewModel::setNewsLanguage,
                                    onSaveAdMobConfig = viewModel::setAdMobConfig,
                                    onPreviewAdMob = viewModel::previewAdMob,
                                    isBatteryOptimizationIgnored = batteryOptIgnoredState.value,
                                    onRequestBatteryOptimization = { requestIgnoreBatteryOptimizations() },
                                    onOpenIncognitoTab = viewModel::openIncognitoTab
                                )
                            }
                        }

                        if (validatingRefresh) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = AmberExpired)
                            }
                        }
                    }
                }

                // Dialogs
                pendingDownload?.let { pending ->
                    ConfirmDownloadDialog(
                        pending = pending,
                        defaultConnections = settings.defaultConnections,
                        onDismiss = viewModel::dismissPendingDownload,
                        onConfirm = viewModel::confirmPendingDownload
                    )
                }

                if (showAddDialog) {
                    AddDownloadDialog(
                        defaultConnections = settings.defaultConnections,
                        onDismiss = { showAddDialog = false },
                        onAdd = { url, name, pageUrl, conn, referer, cookies ->
                            showAddDialog = false
                            viewModel.addManualDownload(url, name, pageUrl, conn, referer, cookies)
                        }
                    )
                }

                pasteRefreshTarget?.let { target ->
                    PasteRefreshLinkDialog(
                        task = target.task,
                        downloadedPercent = target.progressPercent,
                        onDismiss = { pasteRefreshTarget = null },
                        onValidate = { newUrl, referer, cookies ->
                            pasteRefreshTarget = null
                            viewModel.validateAndHandleRefresh(
                                task = target.task,
                                newUrl = newUrl,
                                referer = referer,
                                cookies = cookies,
                                fromBrowser = false
                            )
                        }
                    )
                }

                pendingRefreshDecision?.let { decision ->
                    ConfirmRefreshMatchDialog(
                        decision = decision,
                        onDismiss = viewModel::dismissRefreshDecision,
                        onResume = { restartFromZero ->
                            val probe = when (val v = decision.validation) {
                                is RefreshValidationResult.Compatible -> v.probe
                                is RefreshValidationResult.Mismatch -> v.probe
                                is RefreshValidationResult.NoRangeSupport -> v.probe
                                else -> null
                            }
                            if (probe != null) {
                                viewModel.applyRefreshDecision(decision, probe, restartFromZero)
                            } else {
                                viewModel.dismissRefreshDecision()
                            }
                        }
                    )
                }

                startupAdRequest?.let { adReq ->
                    if (adReq.format == StartupAdFormat.BANNER_CARD) {
                        StartupAdDialog(
                            adUnitId = adReq.adUnitId,
                            onDismiss = viewModel::dismissStartupAd
                        )
                    } else {
                        LaunchedEffect(adReq.id) {
                            if (adReq.isPreview) {
                                viewModel.showToast("Loading AdMob ${adReq.format.label} ad…")
                            }
                            AdMobManager.loadAndShowFullScreen(
                                activity = this@MainActivity,
                                format = adReq.format,
                                adUnitId = adReq.adUnitId,
                                onError = { msg -> viewModel.showToast(msg) },
                                onComplete = { viewModel.dismissStartupAd() }
                            )
                        }
                    }
                }

                pendingExpiredPrompt?.let { expiredPrompt ->
                    ExpiredLinkRedirectDialog(
                        fileName = expiredPrompt.fileName,
                        reason = expiredPrompt.reason,
                        sourcePageUrl = expiredPrompt.sourcePageUrl,
                        downloadedPercent = expiredPrompt.downloadedPercent,
                        downloadedLabel = expiredPrompt.downloadedLabel,
                        retriesAttempted = expiredPrompt.retriesAttempted,
                        isHardExpiry = expiredPrompt.isHardExpiry,
                        onOpenSourceSite = viewModel::openSourceSiteForExpiredPrompt,
                        onPasteNewLink = {
                            val target = viewModel.findDownloadById(expiredPrompt.taskId)
                            viewModel.dismissExpiredPrompt()
                            if (target != null) {
                                pasteRefreshTarget = target
                            }
                        },
                        onRetryAgain = viewModel::retryExpiredPrompt,
                        onDismiss = viewModel::dismissExpiredPrompt
                    )
                }
            }
        }
    }

    override fun onStop() {
        viewModel.persistSessionNow()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        batteryOptIgnoredState.value = isIgnoringBatteryOptimizations()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun exitAppCleanly() {
        viewModel.persistSessionNow()
        if (viewModel.coordinator.hasActiveDownloads()) {
            viewModel.showToast("Downloads will continue in the background")
            moveTaskToBack(true)
        } else {
            finishAndRemoveTask()
        }
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(packageName) == true
        } else {
            true
        }
    }

    private fun requestIgnoreBatteryOptimizations() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        runCatching {
            startActivity(directIntent)
        }.onFailure {
            runCatching {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }.onFailure {
                viewModel.showToast("Open Battery settings to allow TurboBrowser in background")
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getStringExtra(DownloadService.EXTRA_OPEN_TAB) == "downloads") {
            viewModel.selectTab(MainTab.DOWNLOADS)
        }
        val uri = intent.data
        if (intent.action == Intent.ACTION_VIEW && uri != null) {
            val url = uri.toString()
            if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                viewModel.openExternalUrl(url)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
