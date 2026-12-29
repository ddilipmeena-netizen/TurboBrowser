package com.turbobrowser.downloader.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.turbobrowser.downloader.browser.AdBlocker
import com.turbobrowser.downloader.browser.RedirectGuard
import com.turbobrowser.downloader.data.model.BookmarkEntity
import com.turbobrowser.downloader.data.model.DownloadStatus
import com.turbobrowser.downloader.data.model.DownloadWithSegments
import com.turbobrowser.downloader.data.model.HistoryEntity
import com.turbobrowser.downloader.data.model.SpeedDialEntity
import com.turbobrowser.downloader.engine.HttpClientProvider
import com.turbobrowser.downloader.ui.BrowserTab
import com.turbobrowser.downloader.ui.RefreshModeState
import com.turbobrowser.downloader.ui.components.HistoryDialog
import com.turbobrowser.downloader.ui.components.SpeedDialEditorDialog
import com.turbobrowser.downloader.ui.components.TabHistoryEntry
import com.turbobrowser.downloader.ui.theme.AmberExpired
import com.turbobrowser.downloader.ui.theme.CoralError
import com.turbobrowser.downloader.ui.theme.CyanTurbo
import com.turbobrowser.downloader.ui.theme.EmeraldDone
import com.turbobrowser.downloader.ui.theme.NavyCard
import com.turbobrowser.downloader.ui.theme.NavyDeep
import com.turbobrowser.downloader.ui.theme.NavyElevated
import com.turbobrowser.downloader.ui.theme.NavySurface
import com.turbobrowser.downloader.ui.theme.OutlineSubtle
import com.turbobrowser.downloader.ui.theme.TextPrimary
import com.turbobrowser.downloader.ui.theme.TextSecondary
import kotlinx.coroutines.flow.SharedFlow
import java.io.ByteArrayInputStream

private val IncognitoBg = Color(0xFF140D24)
private val IncognitoSurface = Color(0xFF1E1336)
private val IncognitoCard = Color(0xFF271A45)
private val IncognitoAccent = Color(0xFFC084FC)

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

@OptIn(ExperimentalFoundationApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    tabs: List<BrowserTab>,
    activeTabId: String,
    speedDialItems: List<SpeedDialEntity>,
    bookmarks: List<BookmarkEntity>,
    historyItems: List<HistoryEntity>,
    downloads: List<DownloadWithSegments>,
    refreshMode: RefreshModeState?,
    desktopUserAgent: Boolean,
    adBlockEnabled: Boolean,
    redirectGuardEnabled: Boolean,
    customBlockedDomains: Set<String>,
    defaultConnections: Int,
    pendingNavCommand: SharedFlow<Pair<String, String>>,
    onNavigate: (String) -> Unit,
    onNewTab: (incognito: Boolean) -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseAllIncognito: () -> Unit,
    onGoHome: () -> Unit,
    onToggleDesktopUa: () -> Unit,
    onToggleAdBlock: () -> Unit,
    onBlockDomain: (String) -> Unit,
    onPinCurrentSiteAsMain: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onToggleBookmark: (title: String, url: String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onDeleteHistoryEntry: (Long) -> Unit,
    onClearAllHistory: () -> Unit,
    onAddSpeedDial: (title: String, url: String, colorHex: Long) -> Unit,
    onUpdateSpeedDial: (SpeedDialEntity, String, String, Long) -> Unit,
    onDeleteSpeedDial: (Long) -> Unit,
    onMoveSpeedDial: (Long, Int) -> Unit,
    onResetSpeedDial: () -> Unit,
    onUpdateTabMeta: (tabId: String, url: String?, title: String?, isLoading: Boolean?, progress: Int?, resetBlockedCount: Boolean) -> Unit,
    onBlockedAd: (tabId: String) -> Unit,
    onDownloadIntercepted: (url: String, ua: String?, disposition: String?, mimeType: String?, length: Long, pageUrl: String?) -> Unit,
    onCancelRefreshMode: () -> Unit,
    onJumpToDownloads: () -> Unit
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    val isHome = activeTab.url == BrowserTab.HOME_URL
    val isIncognito = activeTab.isIncognito

    var addressText by remember(activeTab.id, activeTab.url) {
        mutableStateOf(if (isHome) "" else activeTab.url)
    }
    var showTabSwitcher by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var historyInitialThisTab by remember { mutableStateOf(false) }
    var editingSpeedDial by remember { mutableStateOf<SpeedDialEntity?>(null) }
    var showAddSpeedDial by remember { mutableStateOf(false) }
    var speedDialEditMode by remember { mutableStateOf(false) }

    // Keep latest Ad Block / Redirect Guard config readable from background WebView threads.
    val adBlockState by rememberUpdatedState(adBlockEnabled)
    val redirectGuardState by rememberUpdatedState(redirectGuardEnabled)
    val customDomainsState by rememberUpdatedState(customBlockedDomains)

    val webViews = remember { mutableStateMapOf<String, WebView>() }
    val webViewIncognitoFlags = remember { mutableStateMapOf<String, Boolean>() }
    val expiredDownloads = remember(downloads) { downloads.filter { it.task.status == DownloadStatus.EXPIRED } }
    val isBookmarked = remember(bookmarks, activeTab.url) { bookmarks.any { it.url == activeTab.url } }
    val incognitoCount = remember(tabs) { tabs.count { it.isIncognito } }

    val screenBg = if (isIncognito) IncognitoBg else NavyDeep
    val toolbarSurface = if (isIncognito) IncognitoSurface else NavySurface
    val cardBg = if (isIncognito) IncognitoCard else NavyCard
    val accent = if (isIncognito) IncognitoAccent else CyanTurbo

    fun currentUa(): String = if (desktopUserAgent) {
        HttpClientProvider.DEFAULT_DESKTOP_USER_AGENT
    } else {
        HttpClientProvider.DEFAULT_MOBILE_USER_AGENT
    }

    fun destroyWebView(id: String) {
        val wv = webViews.remove(id) ?: return
        val wasIncognito = webViewIncognitoFlags.remove(id) == true
        if (wasIncognito) {
            runCatching {
                wv.clearHistory()
                wv.clearFormData()
                wv.clearCache(true)
            }
        }
        runCatching { wv.destroy() }
    }

    fun getOrCreateWebView(tab: BrowserTab): WebView {
        return webViews.getOrPut(tab.id) {
            webViewIncognitoFlags[tab.id] = tab.isIncognito
            WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString = currentUa()
                    setSupportMultipleWindows(false)
                    if (tab.isIncognito) {
                        cacheMode = WebSettings.LOAD_NO_CACHE
                        domStorageEnabled = false
                        databaseEnabled = false
                        @Suppress("DEPRECATION")
                        saveFormData = false
                    } else {
                        domStorageEnabled = true
                        databaseEnabled = true
                    }
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, !tab.isIncognito)

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        if (adBlockState && request != null) {
                            val reqUrl = request.url?.toString().orEmpty()
                            if (AdBlocker.shouldBlock(reqUrl, request.isForMainFrame, customDomainsState)) {
                                mainHandler.post { onBlockedAd(tab.id) }
                                return WebResourceResponse(
                                    "text/plain",
                                    "utf-8",
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val target = request?.url?.toString() ?: return false
                        val scheme = request.url.scheme?.lowercase()
                        if (scheme != "http" && scheme != "https") {
                            return true
                        }
                        if (request.isForMainFrame) {
                            val decision = RedirectGuard.evaluateNavigation(
                                currentUrl = view?.url,
                                targetUrl = target,
                                isHttpRedirect = request.isRedirect,
                                adBlockEnabled = adBlockState,
                                redirectGuardEnabled = redirectGuardState,
                                customBlockedDomains = customDomainsState
                            )
                            if (decision.shouldBlock) {
                                mainHandler.post {
                                    onBlockedAd(tab.id)
                                    decision.reason?.let { onShowMessage(it) }
                                }
                                return true
                            }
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
                        onUpdateTabMeta(tab.id, url, null, true, 10, true)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        onUpdateTabMeta(tab.id, url, view?.title, false, 100, false)
                        if (adBlockState) {
                            view?.evaluateJavascript(AdBlocker.COSMETIC_FILTER_JS, null)
                        }
                        if (redirectGuardState) {
                            view?.evaluateJavascript(RedirectGuard.POPUP_AND_REDIRECT_GUARD_JS, null)
                        }
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onUpdateTabMeta(tab.id, null, null, newProgress < 100, newProgress, false)
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        onUpdateTabMeta(tab.id, null, title, null, null, false)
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
                val targetTab = tabs.firstOrNull { it.id == tabId } ?: activeTab
                getOrCreateWebView(targetTab).loadUrl(targetUrl)
            }
        }
    }

    // Clean up closed tab WebViews (and wipe incognito cache/history/form data).
    LaunchedEffect(tabs) {
        val liveIds = tabs.map { it.id }.toSet()
        val staleIds = webViews.keys.filter { it !in liveIds }
        staleIds.forEach { id -> destroyWebView(id) }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViews.keys.toList().forEach { id -> destroyWebView(id) }
        }
    }

    fun jumpBackToMainSite(tab: BrowserTab) {
        val mainDomain = tab.mainSiteDomain ?: return
        val fallbackUrl = tab.mainSiteUrl
        val wv = webViews[tab.id]
        if (wv != null) {
            val list = wv.copyBackForwardList()
            for (i in list.currentIndex - 1 downTo 0) {
                val itemUrl = list.getItemAtIndex(i).url
                if (RedirectGuard.baseDomain(itemUrl) == mainDomain) {
                    wv.goBackOrForward(i - list.currentIndex)
                    onShowMessage("Returned to $mainDomain")
                    return
                }
            }
            if (!fallbackUrl.isNullOrBlank()) {
                wv.loadUrl(fallbackUrl)
                onShowMessage("Returned to $mainDomain")
                return
            }
        }
        if (!fallbackUrl.isNullOrBlank()) {
            onNavigate(fallbackUrl)
        }
    }

    fun buildTabHistoryEntries(tab: BrowserTab): List<TabHistoryEntry> {
        val wv = webViews[tab.id] ?: return emptyList()
        val list = wv.copyBackForwardList()
        if (list.size == 0) return emptyList()
        val mainDomain = tab.mainSiteDomain
        return (list.size - 1 downTo 0).map { i ->
            val item = list.getItemAtIndex(i)
            val dom = RedirectGuard.baseDomain(item.url)
            TabHistoryEntry(
                index = i,
                title = item.title.orEmpty(),
                url = item.url.orEmpty(),
                domain = dom,
                isCurrent = i == list.currentIndex,
                isMainSite = mainDomain != null && dom == mainDomain
            )
        }
    }

    val activeWebView = if (!isHome) webViews[activeTab.id] else null
    BackHandler(enabled = activeWebView?.canGoBack() == true) {
        activeWebView?.goBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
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
            color = toolbarSurface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onGoHome, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (isIncognito) Icons.Rounded.VisibilityOff else Icons.Rounded.Home,
                            contentDescription = "Home",
                            tint = if (isIncognito) IncognitoAccent else TextSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (isIncognito) IncognitoCard else NavyElevated)
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        if (addressText.isEmpty()) {
                            Text(
                                text = if (isIncognito) "Search privately..." else "Search or enter URL",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isIncognito) IncognitoAccent.copy(alpha = 0.7f) else TextSecondary,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                            cursorBrush = SolidColor(accent),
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

                    // Ad Block Shield Toggle + live blocked count badge
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable {
                                onToggleAdBlock()
                                if (!isHome) {
                                    webViews[activeTab.id]?.reload()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Toggle Ad Block",
                            tint = if (adBlockEnabled) EmeraldDone else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        if (adBlockEnabled && activeTab.blockedAdsCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-1).dp, y = 2.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldDone)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (activeTab.blockedAdsCount > 99) "99+" else "${activeTab.blockedAdsCount}",
                                    color = Color(0xFF042611),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Bookmark button (hidden in Incognito to keep browsing private)
                    if (!isHome && !isIncognito) {
                        IconButton(
                            onClick = { onToggleBookmark(activeTab.title, activeTab.url) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Bookmark",
                                tint = if (isBookmarked) CyanTurbo else TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleDesktopUa,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (desktopUserAgent) Icons.Rounded.DesktopWindows else Icons.Rounded.Smartphone,
                            contentDescription = "Toggle Desktop Mode",
                            tint = if (desktopUserAgent) accent else TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // Multi-tab count button
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(cardBg)
                            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable { showTabSwitcher = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${tabs.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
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
                        color = accent,
                        trackColor = NavyElevated
                    )
                }
            }
        }

        // Cross-Site Redirect Recovery Bar: jump straight back to your main website past 2-3 redirect hops!
        if (!isHome && activeTab.isAwayFromMainSite && !activeTab.mainSiteDomain.isNullOrBlank()) {
            val currentHost = RedirectGuard.extractHost(activeTab.url) ?: "other site"
            Surface(
                color = AmberExpired.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = AmberExpired,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Left ${activeTab.mainSiteDomain}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberExpired,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Now on $currentHost",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = { jumpBackToMainSite(activeTab) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Back to Site", color = EmeraldDone, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = {
                            onBlockDomain(currentHost)
                            jumpBackToMainSite(activeTab)
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, tint = CoralError, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Block", color = CoralError, style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(
                        onClick = { onPinCurrentSiteAsMain(activeTab.id) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("Stay", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Main Browser Viewport or Speed Dial Home
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (isHome) {
                SpeedDialHome(
                    isIncognito = isIncognito,
                    defaultConnections = defaultConnections,
                    adBlockEnabled = adBlockEnabled,
                    speedDialItems = speedDialItems,
                    bookmarks = bookmarks,
                    expiredCount = expiredDownloads.size,
                    editMode = speedDialEditMode,
                    onToggleEditMode = { speedDialEditMode = !speedDialEditMode },
                    onAddSpeedDialClick = { showAddSpeedDial = true },
                    onEditSpeedDialClick = { editingSpeedDial = it },
                    onDeleteSpeedDial = onDeleteSpeedDial,
                    onMoveSpeedDial = onMoveSpeedDial,
                    onResetSpeedDial = onResetSpeedDial,
                    onOpenUrl = onNavigate,
                    onDeleteBookmark = onDeleteBookmark,
                    onJumpToDownloads = onJumpToDownloads,
                    onOpenIncognito = { onNewTab(true) }
                )
            } else {
                key(activeTab.id) {
                    val webView = getOrCreateWebView(activeTab)
                    LaunchedEffect(activeTab.id, activeTab.url) {
                        if (webView.url.isNullOrBlank() && activeTab.url != BrowserTab.HOME_URL) {
                            webView.loadUrl(activeTab.url)
                        }
                    }
                    AndroidView(
                        factory = {
                            (webView.parent as? ViewGroup)?.removeView(webView)
                            webView
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Compact Navigation Footer Bar
        Surface(color = toolbarSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Back button: tap = back 1 page, long-press = jump past redirects (This Tab history)
                val canGoBack = !isHome && webViews[activeTab.id]?.canGoBack() == true
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            enabled = canGoBack,
                            onClick = { webViews[activeTab.id]?.goBack() },
                            onLongClick = {
                                historyInitialThisTab = true
                                showHistoryDialog = true
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back (long-press for tab history)",
                        tint = if (canGoBack) TextPrimary else TextSecondary.copy(alpha = 0.4f)
                    )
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
                // History button (This Tab redirect-skipping stack + All History)
                IconButton(onClick = {
                    historyInitialThisTab = !isHome
                    showHistoryDialog = true
                }) {
                    Icon(Icons.Rounded.History, contentDescription = "History")
                }
                // One-tap Incognito Tab shortcut
                IconButton(onClick = { onNewTab(true) }) {
                    Icon(
                        Icons.Rounded.VisibilityOff,
                        contentDescription = "New Incognito Tab",
                        tint = if (isIncognito) IncognitoAccent else TextSecondary
                    )
                }
                IconButton(onClick = { onNewTab(false) }) {
                    Icon(Icons.Rounded.Add, contentDescription = "New Tab")
                }
            }
        }
    }

    // Tab Switcher Dialog (normal + incognito tabs)
    if (showTabSwitcher) {
        AlertDialog(
            containerColor = NavyCard,
            onDismissRequest = { showTabSwitcher = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Open Tabs (${tabs.size})")
                    if (incognitoCount > 0) {
                        TextButton(onClick = {
                            onCloseAllIncognito()
                            showTabSwitcher = false
                        }) {
                            Text("Clear Incognito", color = IncognitoAccent, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tabs, key = { it.id }) { tab ->
                        val isCurrent = tab.id == activeTabId
                        val tabBg = when {
                            tab.isIncognito && isCurrent -> IncognitoAccent.copy(alpha = 0.25f)
                            tab.isIncognito -> IncognitoCard
                            isCurrent -> CyanTurbo.copy(alpha = 0.16f)
                            else -> NavyElevated
                        }
                        val tabTint = if (tab.isIncognito) IncognitoAccent else if (isCurrent) CyanTurbo else TextSecondary
                        Surface(
                            color = tabBg,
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
                                    imageVector = if (tab.isIncognito) Icons.Rounded.VisibilityOff else Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = tabTint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            tab.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (tab.isIncognito) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "PRIVATE",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = IncognitoAccent
                                            )
                                        }
                                    }
                                    Text(
                                        if (tab.url == BrowserTab.HOME_URL) {
                                            if (tab.isIncognito) "Incognito Speed Dial" else "Speed Dial"
                                        } else tab.url,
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
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            onNewTab(true)
                            showTabSwitcher = false
                        }
                    ) { Text("+ Incognito", color = IncognitoAccent) }
                    TextButton(
                        onClick = {
                            onNewTab(false)
                            showTabSwitcher = false
                        }
                    ) { Text("+ Tab", color = CyanTurbo) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showTabSwitcher = false }) { Text("Close") }
            }
        )
    }

    // Add / Edit Speed Dial Dialog
    if (showAddSpeedDial) {
        SpeedDialEditorDialog(
            existing = null,
            onDismiss = { showAddSpeedDial = false },
            onSave = { title, url, colorHex ->
                showAddSpeedDial = false
                onAddSpeedDial(title, url, colorHex)
            }
        )
    }

    editingSpeedDial?.let { item ->
        SpeedDialEditorDialog(
            existing = item,
            onDismiss = { editingSpeedDial = null },
            onSave = { title, url, colorHex ->
                editingSpeedDial = null
                onUpdateSpeedDial(item, title, url, colorHex)
            },
            onDelete = {
                editingSpeedDial = null
                onDeleteSpeedDial(item.id)
            }
        )
    }

    if (showHistoryDialog) {
        val tabEntries = remember(activeTab.id, activeTab.url, showHistoryDialog) {
            buildTabHistoryEntries(activeTab)
        }
        HistoryDialog(
            initialShowThisTab = historyInitialThisTab,
            mainSiteDomain = activeTab.mainSiteDomain,
            tabEntries = tabEntries,
            allHistory = historyItems,
            onDismiss = { showHistoryDialog = false },
            onJumpToTabIndex = { targetIdx ->
                val wv = webViews[activeTab.id]
                if (wv != null) {
                    val list = wv.copyBackForwardList()
                    if (targetIdx in 0 until list.size) {
                        wv.goBackOrForward(targetIdx - list.currentIndex)
                    }
                }
            },
            onOpenUrl = onNavigate,
            onBlockDomain = { host ->
                onBlockDomain(host)
                jumpBackToMainSite(activeTab)
            },
            onDeleteHistoryEntry = onDeleteHistoryEntry,
            onClearAllHistory = onClearAllHistory
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpeedDialHome(
    isIncognito: Boolean,
    defaultConnections: Int,
    adBlockEnabled: Boolean,
    speedDialItems: List<SpeedDialEntity>,
    bookmarks: List<BookmarkEntity>,
    expiredCount: Int,
    editMode: Boolean,
    onToggleEditMode: () -> Unit,
    onAddSpeedDialClick: () -> Unit,
    onEditSpeedDialClick: (SpeedDialEntity) -> Unit,
    onDeleteSpeedDial: (Long) -> Unit,
    onMoveSpeedDial: (Long, Int) -> Unit,
    onResetSpeedDial: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onJumpToDownloads: () -> Unit,
    onOpenIncognito: () -> Unit
) {
    val cardColor = if (isIncognito) IncognitoCard else NavyCard
    val accent = if (isIncognito) IncognitoAccent else CyanTurbo

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = cardColor),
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
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isIncognito) Icons.Rounded.VisibilityOff else Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isIncognito) "Incognito Mode" else "TurboBrowser",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            if (isIncognito) {
                                "Private tab • History, form data & cache cleared on close"
                            } else {
                                "Up to $defaultConnections parallel conn • Ad Block ${if (adBlockEnabled) "ON" else "OFF"}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = accent
                        )
                    }
                }
            }
        }

        if (!isIncognito && expiredCount > 0) {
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

        // Speed Dial Header with Customize / Add / Reset actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Speed Dial", style = MaterialTheme.typography.titleMedium, color = TextSecondary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (editMode) {
                        TextButton(onClick = onResetSpeedDial, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp), tint = TextSecondary)
                            Spacer(Modifier.width(2.dp))
                            Text("Reset", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    TextButton(onClick = onToggleEditMode, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(
                            if (editMode) Icons.Rounded.Close else Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = accent
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            if (editMode) "Done" else "Customize",
                            color = accent,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    TextButton(onClick = onAddSpeedDialClick, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                        Text("Add", color = accent, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Dynamic 3-column Speed Dial grid (rows inside LazyColumn so any count scrolls cleanly!)
        val gridTiles: List<SpeedDialEntity?> = speedDialItems + listOf(null) // null = "+ Add Site" tile
        val rows = gridTiles.chunked(3)
        items(rows.size) { rowIndex ->
            val rowItems = rows[rowIndex]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (slot in 0 until 3) {
                    if (slot < rowItems.size) {
                        val item = rowItems[slot]
                        if (item == null) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = cardColor.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, OutlineSubtle, RoundedCornerShape(14.dp))
                                    .clickable { onAddSpeedDialClick() }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Add site", tint = accent)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Add Site",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accent,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            val badgeColor = Color(item.colorHex)
                            val globalIdx = rowIndex * 3 + slot
                            Card(
                                colors = CardDefaults.cardColors(containerColor = cardColor),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .combinedClickable(
                                        onClick = {
                                            if (editMode) onEditSpeedDialClick(item) else onOpenUrl(item.url)
                                        },
                                        onLongClick = { onEditSpeedDialClick(item) }
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp, bottom = if (editMode) 4.dp else 12.dp, start = 6.dp, end = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            item.title.firstOrNull()?.uppercase() ?: "?",
                                            color = badgeColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (editMode) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = { onMoveSpeedDial(item.id, -1) },
                                                enabled = globalIdx > 0,
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                                    contentDescription = "Move left",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteSpeedDial(item.id) },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete",
                                                    tint = Color(0xFFF87171),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onMoveSpeedDial(item.id, 1) },
                                                enabled = globalIdx < speedDialItems.lastIndex,
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = "Move right",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        if (!isIncognito) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = IncognitoCard.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenIncognito() }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = IncognitoAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Go Incognito", style = MaterialTheme.typography.labelMedium, color = IncognitoAccent)
                        }
                    }
                    Surface(
                        color = NavyCard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (adBlockEnabled) EmeraldDone else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Ad Block ${if (adBlockEnabled) "Active" else "Off"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (adBlockEnabled) EmeraldDone else TextSecondary
                            )
                        }
                    }
                }
            }
        }

        if (!isIncognito && bookmarks.isNotEmpty()) {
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
    }
}
