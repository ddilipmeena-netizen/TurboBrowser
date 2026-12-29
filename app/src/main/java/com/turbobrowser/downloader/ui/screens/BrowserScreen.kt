package com.turbobrowser.downloader.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.turbobrowser.downloader.data.model.BookmarkEntity
import com.turbobrowser.downloader.data.model.DownloadStatus
import com.turbobrowser.downloader.data.model.DownloadWithSegments
import com.turbobrowser.downloader.engine.HttpClientProvider
import com.turbobrowser.downloader.ui.BrowserTab
import com.turbobrowser.downloader.ui.RefreshModeState
import com.turbobrowser.downloader.ui.theme.AmberExpired
import com.turbobrowser.downloader.ui.theme.CyanTurbo
import com.turbobrowser.downloader.ui.theme.NavyCard
import com.turbobrowser.downloader.ui.theme.NavyDeep
import com.turbobrowser.downloader.ui.theme.NavyElevated
import com.turbobrowser.downloader.ui.theme.NavySurface
import com.turbobrowser.downloader.ui.theme.OutlineSubtle
import com.turbobrowser.downloader.ui.theme.TextPrimary
import com.turbobrowser.downloader.ui.theme.TextSecondary
import kotlinx.coroutines.flow.SharedFlow

private data class SpeedDialShortcut(val name: String, val url: String, val badgeColor: Color)

private val DEFAULT_SHORTCUTS = listOf(
    SpeedDialShortcut("Google", "https://www.google.com", Color(0xFF4285F4)),
    SpeedDialShortcut("GitHub", "https://github.com", Color(0xFF6366F1)),
    SpeedDialShortcut("Archive.org", "https://archive.org", Color(0xFF0EA5E9)),
    SpeedDialShortcut("Wikipedia", "https://www.wikipedia.org", Color(0xFF14B8A6)),
    SpeedDialShortcut("DuckDuckGo", "https://duckduckgo.com", Color(0xFFF97316)),
    SpeedDialShortcut("Ubuntu ISO", "https://releases.ubuntu.com", Color(0xFFEC4899))
)

private val DOWNLOADABLE_EXTENSIONS = setOf(
    "zip", "rar", "7z", "tar", "gz", "bz2", "xz",
    "apk", "xapk", "iso", "img", "bin", "dmg", "exe", "msi",
    "mp4", "mkv", "avi", "mov", "webm", "flv",
    "mp3", "m4a", "flac", "ogg", "wav",
    "pdf", "epub", "docx", "xlsx"
)

private fun looksLikeDirectDownload(url: String): Boolean {
    val clean = url.substringBefore('?').substringBefore('#').lowercase()
    val ext = clean.substringAfterLast('.', "")
    return ext.isNotEmpty() && ext in DOWNLOADABLE_EXTENSIONS
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    tabs: List<BrowserTab>,
    activeTabId: String,
    bookmarks: List<BookmarkEntity>,
    downloads: List<DownloadWithSegments>,
    refreshMode: RefreshModeState?,
    desktopUserAgent: Boolean,
    defaultConnections: Int,
    pendingNavCommand: SharedFlow<Pair<String, String>>,
    onNavigate: (String) -> Unit,
    onNewTab: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onGoHome: () -> Unit,
    onToggleDesktopUa: () -> Unit,
    onToggleBookmark: (title: String, url: String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onUpdateTabMeta: (tabId: String, url: String?, title: String?, isLoading: Boolean?, progress: Int?) -> Unit,
    onDownloadIntercepted: (url: String, ua: String?, disposition: String?, mimeType: String?, length: Long, pageUrl: String?) -> Unit,
    onCancelRefreshMode: () -> Unit,
    onJumpToDownloads: () -> Unit
) {
    val context = LocalContext.current
    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    val isHome = activeTab.url == BrowserTab.HOME_URL
    var addressText by remember(activeTab.id, activeTab.url) {
        mutableStateOf(if (isHome) "" else activeTab.url)
    }
    var showTabSwitcher by remember { mutableStateOf(false) }

    val webViews = remember { mutableStateMapOf<String, WebView>() }
    val expiredDownloads = remember(downloads) { downloads.filter { it.task.status == DownloadStatus.EXPIRED } }
    val isBookmarked = remember(bookmarks, activeTab.url) { bookmarks.any { it.url == activeTab.url } }

    fun currentUa(): String = if (desktopUserAgent) {
        HttpClientProvider.DEFAULT_DESKTOP_USER_AGENT
    } else {
        HttpClientProvider.DEFAULT_MOBILE_USER_AGENT
    }

    fun getOrCreateWebView(tabId: String): WebView {
        return webViews.getOrPut(tabId) {
            WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString = currentUa()
                    setSupportMultipleWindows(false)
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val target = request?.url?.toString() ?: return false
                        val scheme = request.url.scheme?.lowercase()
                        if (scheme != "http" && scheme != "https") {
                            return true
                        }
                        if (looksLikeDirectDownload(target) && request.isForMainFrame) {
                            onDownloadIntercepted(
                                target,
                                view?.settings?.userAgentString,
                                null,
                                null,
                                -1L,
                                view?.url
                            )
                            return true
                        }
                        return false
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        onUpdateTabMeta(tabId, url, null, true, 10)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        onUpdateTabMeta(tabId, url, view?.title, false, 100)
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onUpdateTabMeta(tabId, null, null, newProgress < 100, newProgress)
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        onUpdateTabMeta(tabId, null, title, null, null)
                    }
                }

                setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, contentLength ->
                    onDownloadIntercepted(
                        downloadUrl,
                        userAgent,
                        contentDisposition,
                        mimetype,
                        contentLength,
                        this.url
                    )
                }
            }
        }
    }

    // Apply UA change live across open tabs.
    LaunchedEffect(desktopUserAgent) {
        val ua = currentUa()
        webViews.values.forEach { wv ->
            wv.settings.userAgentString = ua
        }
    }

    // Execute navigation commands emitted by ViewModel (including Refresh in Browser).
    LaunchedEffect(pendingNavCommand) {
        pendingNavCommand.collect { (tabId, targetUrl) ->
            if (targetUrl != BrowserTab.HOME_URL) {
                getOrCreateWebView(tabId).loadUrl(targetUrl)
            }
        }
    }

    // Clean up closed tab WebViews.
    LaunchedEffect(tabs) {
        val liveIds = tabs.map { it.id }.toSet()
        val staleIds = webViews.keys.filter { it !in liveIds }
        staleIds.forEach { id ->
            webViews.remove(id)?.destroy()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViews.values.forEach { it.destroy() }
            webViews.clear()
        }
    }

    val activeWebView = if (!isHome) webViews[activeTab.id] else null
    BackHandler(enabled = activeWebView?.canGoBack() == true) {
        activeWebView?.goBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep)
    ) {
        // Pinned Link Refresh Mode Banner (UC Browser signature UX!)
        if (refreshMode != null) {
            Surface(
                color = AmberExpired.copy(alpha = 0.18f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = AmberExpired,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Refreshing link (${refreshMode.downloadedPercent}% saved)",
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberExpired,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tap the download button for ${refreshMode.fileName} to capture a fresh link",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onCancelRefreshMode, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel refresh", tint = AmberExpired)
                    }
                }
            }
        }

        // Top Omnibox Toolbar
        Surface(
            color = NavySurface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onGoHome, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Home, contentDescription = "Home", tint = TextSecondary)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(NavyElevated)
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        if (addressText.isEmpty()) {
                            Text(
                                text = "Search or enter URL",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        BasicTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                            cursorBrush = SolidColor(CyanTurbo),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (addressText.isNotBlank()) {
                                        onNavigate(addressText)
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (!isHome) {
                        IconButton(
                            onClick = { onToggleBookmark(activeTab.title, activeTab.url) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Bookmark",
                                tint = if (isBookmarked) CyanTurbo else TextSecondary
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleDesktopUa,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (desktopUserAgent) Icons.Rounded.DesktopWindows else Icons.Rounded.Smartphone,
                            contentDescription = "Toggle Desktop Mode",
                            tint = if (desktopUserAgent) CyanTurbo else TextSecondary
                        )
                    }

                    // Multi-tab count button
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(NavyCard)
                            .clickable { showTabSwitcher = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${tabs.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanTurbo
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }

                if (activeTab.isLoading && !isHome) {
                    LinearProgressIndicator(
                        progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = CyanTurbo,
                        trackColor = NavyElevated
                    )
                }
            }
        }

        // Main Browser Viewport or Speed Dial Home
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (isHome) {
                SpeedDialHome(
                    defaultConnections = defaultConnections,
                    bookmarks = bookmarks,
                    expiredCount = expiredDownloads.size,
                    onOpenUrl = onNavigate,
                    onDeleteBookmark = onDeleteBookmark,
                    onJumpToDownloads = onJumpToDownloads
                )
            } else {
                androidx.compose.runtime.key(activeTab.id) {
                    val webView = getOrCreateWebView(activeTab.id)
                    LaunchedEffect(activeTab.id, activeTab.url) {
                        if (webView.url.isNullOrBlank() && activeTab.url != BrowserTab.HOME_URL) {
                            webView.loadUrl(activeTab.url)
                        }
                    }
                    AndroidView(
                        factory = {
                            (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                            webView
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Compact Navigation Footer Bar
        Surface(color = NavySurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { webViews[activeTab.id]?.goBack() },
                    enabled = !isHome && webViews[activeTab.id]?.canGoBack() == true
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                IconButton(
                    onClick = { webViews[activeTab.id]?.goForward() },
                    enabled = !isHome && webViews[activeTab.id]?.canGoForward() == true
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
                }
                IconButton(
                    onClick = {
                        if (isHome) return@IconButton
                        webViews[activeTab.id]?.reload()
                    },
                    enabled = !isHome
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload")
                }
                IconButton(onClick = onNewTab) {
                    Icon(Icons.Rounded.Add, contentDescription = "New Tab")
                }
            }
        }
    }

    if (showTabSwitcher) {
        AlertDialog(
            containerColor = NavyCard,
            onDismissRequest = { showTabSwitcher = false },
            title = { Text("Open Tabs (${tabs.size})") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tabs, key = { it.id }) { tab ->
                        val isCurrent = tab.id == activeTabId
                        Surface(
                            color = if (isCurrent) CyanTurbo.copy(alpha = 0.16f) else NavyElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectTab(tab.id)
                                    showTabSwitcher = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = if (isCurrent) CyanTurbo else TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        tab.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        if (tab.url == BrowserTab.HOME_URL) "Speed Dial" else tab.url,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                IconButton(
                                    onClick = { onCloseTab(tab.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close tab", tint = TextSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onNewTab()
                        showTabSwitcher = false
                    }
                ) { Text("New Tab", color = CyanTurbo) }
            },
            dismissButton = {
                TextButton(onClick = { showTabSwitcher = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SpeedDialHome(
    defaultConnections: Int,
    bookmarks: List<BookmarkEntity>,
    expiredCount: Int,
    onOpenUrl: (String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onJumpToDownloads: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NavyCard),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(CyanTurbo.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = CyanTurbo, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("TurboBrowser", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Up to $defaultConnections parallel connections • Resume expired links",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyanTurbo
                        )
                    }
                }
            }
        }

        if (expiredCount > 0) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = AmberExpired.copy(alpha = 0.15f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onJumpToDownloads() }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberExpired)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "$expiredCount expired download${if (expiredCount > 1) "s" else ""}",
                                style = MaterialTheme.typography.titleMedium,
                                color = AmberExpired
                            )
                            Text(
                                "Tap to refresh link & resume from saved progress",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        item {
            Text("Speed Dial", style = MaterialTheme.typography.titleMedium, color = TextSecondary)
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.height(180.dp)) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    userScrollEnabled = false
                ) {
                    items(DEFAULT_SHORTCUTS) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = NavyCard),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.clickable { onOpenUrl(item.url) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(item.badgeColor.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        item.name.first().toString(),
                                        color = item.badgeColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    item.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (bookmarks.isNotEmpty()) {
            item {
                Text("Bookmarks", style = MaterialTheme.typography.titleMedium, color = TextSecondary)
            }
            items(bookmarks, key = { it.id }) { bm ->
                Surface(
                    color = NavyCard,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenUrl(bm.url) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = CyanTurbo, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            Text(bm.url, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { onDeleteBookmark(bm.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete bookmark", tint = TextSecondary)
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NavySurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("How expired link resume works", style = MaterialTheme.typography.titleMedium, color = CyanTurbo)
                    Text(
                        "1. TurboBrowser saves the source page URL, cookies, ETag, and every parallel segment's exact byte offset.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "2. When a download link expires (HTTP 403/410 or HTML error page), all progress is kept safe instead of discarded.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "3. Tap 'Refresh in Browser' or 'Paste New Link' to verify the fresh link and resume right where it stopped!",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
