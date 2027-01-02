package com.turbobrowser.downloader.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.speech.RecognizerIntent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.turbobrowser.downloader.browser.AdBlocker
import com.turbobrowser.downloader.browser.DesktopModePolicy
import com.turbobrowser.downloader.browser.NewsArticle
import com.turbobrowser.downloader.browser.NewsLanguage
import com.turbobrowser.downloader.browser.RedirectGuard
import com.turbobrowser.downloader.browser.SuggestionKind
import com.turbobrowser.downloader.browser.UrlSuggestionEngine
import com.turbobrowser.downloader.data.model.BookmarkEntity
import com.turbobrowser.downloader.data.model.DownloadStatus
import com.turbobrowser.downloader.data.model.DownloadWithSegments
import com.turbobrowser.downloader.data.model.HistoryEntity
import com.turbobrowser.downloader.data.model.SearchHistoryEntity
import com.turbobrowser.downloader.data.model.SpeedDialEntity
import com.turbobrowser.downloader.engine.GoogleDriveResolver
import com.turbobrowser.downloader.engine.HttpClientProvider
import com.turbobrowser.downloader.ui.BrowserTab
import com.turbobrowser.downloader.ui.RefreshModeState
import com.turbobrowser.downloader.ui.components.HistoryDialog
import com.turbobrowser.downloader.ui.components.SpeedDialEditorDialog
import com.turbobrowser.downloader.ui.components.TabHistoryEntry
import com.turbobrowser.downloader.ui.components.UcMenuDrawer
import com.turbobrowser.downloader.ui.components.UcTabSwitcher
import com.turbobrowser.downloader.ui.theme.AmberExpired
import com.turbobrowser.downloader.ui.theme.CoralError
import com.turbobrowser.downloader.ui.theme.EmeraldDone
import com.turbobrowser.downloader.ui.theme.LocalTurboPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap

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
    if (ext.isNotEmpty() && ext in DOWNLOADABLE_EXTENSIONS) return true
    val lower = url.lowercase()
    return lower.contains("drive.usercontent.google.com/download") ||
        (lower.contains("drive.google.com/uc") && lower.contains("export=download"))
}

private data class GridTile(
    val speedDial: SpeedDialEntity? = null,
    val specialKind: SpecialTileKind? = null
)

private enum class SpecialTileKind { DOWNLOAD, ALL_SITES }

@OptIn(ExperimentalFoundationApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    isBrowserVisible: Boolean = true,
    tabs: List<BrowserTab>,
    activeTabId: String,
    lastClosedTab: BrowserTab?,
    speedDialItems: List<SpeedDialEntity>,
    bookmarks: List<BookmarkEntity>,
    historyItems: List<HistoryEntity>,
    searchHistoryItems: List<SearchHistoryEntity>,
    searchEngineName: String,
    googleSuggestions: List<String>,
    newsEnabled: Boolean,
    newsLanguage: NewsLanguage,
    newsArticles: List<NewsArticle>,
    newsLoading: Boolean,
    newsError: String?,
    downloads: List<DownloadWithSegments>,
    refreshMode: RefreshModeState?,
    desktopUserAgent: Boolean,
    desktopModeDomains: Set<String>,
    nightMode: Boolean,
    adBlockEnabled: Boolean,
    redirectGuardEnabled: Boolean,
    totalBlockedAds: Int,
    customBlockedDomains: Set<String>,
    defaultConnections: Int,
    pendingNavCommand: SharedFlow<Pair<String, String>>,
    onAddressQueryChanged: (String, Boolean) -> Unit,
    onClearGoogleSuggestions: () -> Unit,
    onNewsLanguageChange: (NewsLanguage) -> Unit,
    onRefreshNews: () -> Unit,
    onNavigate: (String) -> Unit,
    onNewTab: (incognito: Boolean) -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseAllIncognito: () -> Unit,
    onCloseAllTabs: () -> Unit,
    onUndoCloseTab: () -> Unit,
    onGoHome: () -> Unit,
    onToggleDesktopUa: () -> Unit,
    onToggleDesktopForSite: (String) -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleAdBlock: () -> Unit,
    onToggleRedirectGuard: () -> Unit,
    onBlockDomain: (String) -> Unit,
    onPinCurrentSiteAsMain: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onToggleBookmark: (title: String, url: String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onDeleteHistoryEntry: (Long) -> Unit,
    onClearAllHistory: () -> Unit,
    onDeleteSearchHistoryEntry: (Long) -> Unit,
    onClearSearchHistory: () -> Unit,
    onAddSpeedDial: (title: String, url: String, colorHex: Long) -> Unit,
    onUpdateSpeedDial: (SpeedDialEntity, String, String, Long) -> Unit,
    onDeleteSpeedDial: (Long) -> Unit,
    onMoveSpeedDial: (Long, Int) -> Unit,
    onResetSpeedDial: () -> Unit,
    onUpdateTabMeta: (tabId: String, url: String?, title: String?, isLoading: Boolean?, progress: Int?, resetBlockedCount: Boolean) -> Unit,
    onBlockedAd: (tabId: String) -> Unit,
    onDownloadIntercepted: (url: String, ua: String?, disposition: String?, mimeType: String?, length: Long, pageUrl: String?) -> Unit,
    onCancelRefreshMode: () -> Unit,
    onJumpToDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestExit: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val palette = LocalTurboPalette.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    val isHome = activeTab.url == BrowserTab.HOME_URL
    val isIncognito = activeTab.isIncognito

    var addressText by remember(activeTab.id, activeTab.url) {
        mutableStateOf(if (isHome) "" else activeTab.url)
    }
    var isAddressFocused by remember { mutableStateOf(false) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    var showTabSwitcher by remember { mutableStateOf(false) }
    var showMenuDrawer by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var showToolsDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var historyInitialThisTab by remember { mutableStateOf(false) }
    var editingSpeedDial by remember { mutableStateOf<SpeedDialEntity?>(null) }
    var showAddSpeedDial by remember { mutableStateOf(false) }
    var prefillSpeedDial by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showManageCardsDialog by remember { mutableStateOf(false) }

    val urlSuggestions = remember(
        isAddressFocused,
        addressText,
        searchHistoryItems,
        historyItems,
        bookmarks,
        speedDialItems,
        searchEngineName,
        googleSuggestions,
        isIncognito
    ) {
        if (!isAddressFocused) emptyList()
        else UrlSuggestionEngine.buildSuggestions(
            rawQuery = addressText,
            searchHistory = searchHistoryItems,
            browsingHistory = historyItems,
            bookmarks = bookmarks,
            speedDial = speedDialItems,
            searchEngineName = searchEngineName,
            googleSuggestions = if (isIncognito) emptyList() else googleSuggestions,
            maxResults = 12
        )
    }

    val adBlockState by rememberUpdatedState(adBlockEnabled)
    val redirectGuardState by rememberUpdatedState(redirectGuardEnabled)
    val customDomainsState by rememberUpdatedState(customBlockedDomains)
    val globalDesktopState by rememberUpdatedState(desktopUserAgent)
    val desktopModeDomainsState by rememberUpdatedState(desktopModeDomains)

    val webViews = remember { mutableStateMapOf<String, WebView>() }
    val swipeLayouts = remember { mutableStateMapOf<String, SwipeRefreshLayout>() }
    val webViewIncognitoFlags = remember { mutableStateMapOf<String, Boolean>() }
    val pageVisualReady = remember { mutableStateMapOf<String, Boolean>() }
    val keepVisibleOnReload = remember { ConcurrentHashMap<String, Boolean>() }
    val tabPreviews = remember { mutableStateMapOf<String, Bitmap>() }
    val tabLastUrls = remember { ConcurrentHashMap<String, String>() }

    fun stopSwipeSpinner(id: String) {
        mainHandler.post {
            swipeLayouts[id]?.isRefreshing = false
        }
    }

    val expiredDownloads = remember(downloads) { downloads.filter { it.task.status == DownloadStatus.EXPIRED } }
    val activeDownloadsCount = remember(downloads) { downloads.count { it.task.status.isActive } }
    val totalDownloadedBytes = remember(downloads) { downloads.sumOf { it.downloadedBytes.coerceAtLeast(0L) } }
    val isBookmarked = remember(bookmarks, activeTab.url) { bookmarks.any { it.url == activeTab.url } }
    val incognitoCount = remember(tabs) { tabs.count { it.isIncognito } }

    val screenBg = if (isIncognito) palette.incognitoBg else palette.background
    val barSurface = if (isIncognito) palette.incognitoSurface else palette.surface
    val cardBg = if (isIncognito) palette.incognitoCard else palette.card
    val accent = if (isIncognito) palette.incognitoAccent else palette.primary

    val voiceSearchLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            addressText = spoken
            onNavigate(spoken)
        }
    }

    fun launchVoiceSearch() {
        runCatching {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
            }
            voiceSearchLauncher.launch(intent)
        }.onFailure {
            onShowMessage("Voice search is not available on this device")
        }
    }

    fun uaForUrl(url: String?): String =
        if (DesktopModePolicy.isDesktopEnabled(url, globalDesktopState, desktopModeDomainsState)) {
            HttpClientProvider.DEFAULT_DESKTOP_USER_AGENT
        } else {
            HttpClientProvider.DEFAULT_MOBILE_USER_AGENT
        }

    fun currentUa(): String = uaForUrl(activeTab.url)

    fun applyDesktopModeForUrl(wv: WebView?, url: String?) {
        if (wv == null) return
        val desiredUa = uaForUrl(url)
        if (wv.settings.userAgentString != desiredUa) {
            wv.settings.userAgentString = desiredUa
            wv.settings.useWideViewPort = true
            wv.settings.loadWithOverviewMode = true
            wv.settings.textZoom = 100
            wv.setInitialScale(0)
        }
    }

    fun captureWebViewPreview(id: String, wv: WebView?) {
        if (wv == null || wv.width <= 0 || wv.height <= 0) return
        runCatching {
            val targetW = 360
            val scale = targetW.toFloat() / wv.width.toFloat()
            val targetH = (wv.height * scale).toInt().coerceIn(360, 680)
            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            canvas.translate(-wv.scrollX.toFloat(), -wv.scrollY.toFloat())
            wv.draw(canvas)
            tabPreviews.put(id, bmp)?.let { old ->
                if (!old.isRecycled) old.recycle()
            }
        }
    }

    fun destroyWebView(id: String) {
        val sr = swipeLayouts.remove(id)
        if (sr != null) {
            runCatching {
                sr.isRefreshing = false
                sr.removeAllViews()
                (sr.parent as? ViewGroup)?.removeView(sr)
            }
        }
        val wv = webViews.remove(id) ?: return
        val wasIncognito = webViewIncognitoFlags.remove(id) == true
        pageVisualReady.remove(id)
        keepVisibleOnReload.remove(id)
        tabLastUrls.remove(id)
        tabPreviews.remove(id)?.let { old ->
            if (!old.isRecycled) old.recycle()
        }
        if (wasIncognito) {
            runCatching {
                wv.clearHistory()
                wv.clearFormData()
                wv.clearCache(true)
            }
        }
        runCatching {
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
    }

    fun safeReloadTab(tabId: String, showOverlay: Boolean = false) {
        val wv = webViews[tabId] ?: run {
            stopSwipeSpinner(tabId)
            return
        }
        val fallbackUrl = tabLastUrls[tabId] ?: tabs.firstOrNull { it.id == tabId }?.url
        if (showOverlay) {
            keepVisibleOnReload.remove(tabId)
            pageVisualReady[tabId] = false
        } else {
            keepVisibleOnReload[tabId] = true
            pageVisualReady[tabId] = true
        }
        onUpdateTabMeta(tabId, null, null, true, 12, false)
        // Stop any stalled load before reloading to prevent WebView hanging at 99%
        runCatching { wv.stopLoading() }
        val currentUrl = wv.url
        if (!currentUrl.isNullOrBlank() && currentUrl != "about:blank") {
            wv.reload()
        } else if (!fallbackUrl.isNullOrBlank() && fallbackUrl != BrowserTab.HOME_URL) {
            wv.loadUrl(fallbackUrl)
        } else {
            pageVisualReady[tabId] = true
            keepVisibleOnReload.remove(tabId)
            stopSwipeSpinner(tabId)
            onUpdateTabMeta(tabId, null, null, false, 100, false)
        }
        // Safety cap: never leave the pull-to-refresh spinner spinning forever
        mainHandler.postDelayed({
            if (swipeLayouts[tabId]?.isRefreshing == true) {
                swipeLayouts[tabId]?.isRefreshing = false
                pageVisualReady[tabId] = true
                keepVisibleOnReload.remove(tabId)
            }
        }, 5500L)
    }

    fun getOrCreateWebView(tab: BrowserTab): WebView {
        return webViews.getOrPut(tab.id) {
            webViewIncognitoFlags[tab.id] = tab.isIncognito
            tabLastUrls[tab.id] = tab.url
            val initialBg = if (tab.isIncognito) palette.incognitoBg else palette.background
            val initialUa = uaForUrl(tab.url)
            WebView(context).apply {
                setBackgroundColor(initialBg.toArgb())
                setInitialScale(0)
                settings.apply {
                    javaScriptEnabled = true
                    javaScriptCanOpenWindowsAutomatically = true
                    setSupportMultipleWindows(true)
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    textZoom = 100
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        safeBrowsingEnabled = true
                    }
                    userAgentString = initialUa
                    // Google Drive & modern SPA download pages require DOM storage & DB in both mobile and desktop mode.
                    domStorageEnabled = true
                    databaseEnabled = true
                    cacheMode = if (tab.isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                    if (tab.isIncognito) {
                        @Suppress("DEPRECATION")
                        saveFormData = false
                    }
                }
                CookieManager.getInstance().setAcceptCookie(true)
                // Always allow third-party cookies for Google Drive / usercontent.google.com folder & download handshakes
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        if (adBlockState && request != null) {
                            val reqUrl = request.url?.toString().orEmpty()
                            val currentPage = tabLastUrls[tab.id]
                            val referer = request.requestHeaders?.get("Referer")
                                ?: request.requestHeaders?.get("referer")
                            // Skip AdBlocker completely on trusted Google/cloud sites (prevents Drive Desktop Mode white screen!)
                            val isTrustedContext = RedirectGuard.isTrustedDownloadHost(reqUrl) ||
                                RedirectGuard.isTrustedDownloadHost(currentPage) ||
                                RedirectGuard.isTrustedDownloadHost(referer)
                            if (!isTrustedContext &&
                                AdBlocker.shouldBlock(reqUrl, request.isForMainFrame, customDomainsState)
                            ) {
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

                        // Handle Android intent:// URLs cleanly using browser_fallback_url (fixes many download buttons!)
                        if (scheme == "intent") {
                            val fallback = RedirectGuard.parseIntentFallbackUrl(target)
                            if (fallback != null) {
                                view?.loadUrl(fallback)
                            }
                            return true
                        }
                        // Allow internal browser schemes needed by Google Drive iframes/previews/workers.
                        if (scheme == "about" || scheme == "blob" || scheme == "data" || scheme == "javascript") {
                            return false
                        }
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
                            tabLastUrls[tab.id] = target
                            applyDesktopModeForUrl(view, target)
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
                        if (url.isNullOrBlank() || url == "about:blank") return
                        val prevUrl = tabLastUrls[tab.id]
                        tabLastUrls[tab.id] = url
                        val isSameUrlLateStart = prevUrl == url && (view?.progress ?: 0) >= 85
                        val keepVisible = keepVisibleOnReload[tab.id] == true
                        if (keepVisible || isSameUrlLateStart) {
                            pageVisualReady[tab.id] = true
                        } else {
                            pageVisualReady[tab.id] = false
                        }
                        if (!isSameUrlLateStart) {
                            onUpdateTabMeta(tab.id, url, null, true, 12, prevUrl != url)
                        }
                    }

                    override fun onPageCommitVisible(view: WebView?, url: String?) {
                        super.onPageCommitVisible(view, url)
                        pageVisualReady[tab.id] = true
                        keepVisibleOnReload.remove(tab.id)
                        stopSwipeSpinner(tab.id)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (!url.isNullOrBlank()) {
                            tabLastUrls[tab.id] = url
                        }
                        pageVisualReady[tab.id] = true
                        keepVisibleOnReload.remove(tab.id)
                        stopSwipeSpinner(tab.id)
                        runCatching { CookieManager.getInstance().flush() }
                        onUpdateTabMeta(tab.id, url, view?.title, false, 100, false)
                        if (adBlockState && !RedirectGuard.isTrustedDownloadHost(url)) {
                            view?.evaluateJavascript(AdBlocker.COSMETIC_FILTER_JS, null)
                        }
                        if (redirectGuardState && !RedirectGuard.isTrustedDownloadHost(url)) {
                            view?.evaluateJavascript(RedirectGuard.POPUP_AND_REDIRECT_GUARD_JS, null)
                        }
                        view?.postDelayed({ captureWebViewPreview(tab.id, view) }, 250L)
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request?.isForMainFrame == true) {
                            pageVisualReady[tab.id] = true
                            keepVisibleOnReload.remove(tab.id)
                            stopSwipeSpinner(tab.id)
                            onUpdateTabMeta(tab.id, null, null, false, 100, false)
                        }
                    }

                    override fun onReceivedSslError(
                        view: WebView?,
                        handler: SslErrorHandler?,
                        error: SslError?
                    ) {
                        pageVisualReady[tab.id] = true
                        keepVisibleOnReload.remove(tab.id)
                        stopSwipeSpinner(tab.id)
                        onUpdateTabMeta(tab.id, null, null, false, 100, false)
                        handler?.cancel()
                    }

                    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                        val lastUrl = tabLastUrls[tab.id] ?: tab.url
                        mainHandler.post {
                            destroyWebView(tab.id)
                            if (lastUrl.startsWith("http", true)) {
                                onShowMessage("Page renderer reset — reloading...")
                                onNavigate(lastUrl)
                            }
                        }
                        return true
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        view?.url?.takeIf { it.isNotBlank() }?.let { tabLastUrls[tab.id] = it }
                        if (newProgress >= 65) {
                            pageVisualReady[tab.id] = true
                        }
                        if (newProgress >= 90) {
                            keepVisibleOnReload.remove(tab.id)
                            stopSwipeSpinner(tab.id)
                        }
                        onUpdateTabMeta(tab.id, null, null, newProgress < 100, newProgress, false)
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        onUpdateTabMeta(tab.id, null, title, null, null, false)
                    }

                    // Key fix for Google Drive, MediaFire & modern Download buttons that open a new window/tab!
                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?
                    ): Boolean {
                        if (!isUserGesture || resultMsg == null) return false
                        val tempWebView = WebView(context).apply {
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    popupView: WebView?,
                                    popupRequest: WebResourceRequest?
                                ): Boolean {
                                    val popupUrl = popupRequest?.url?.toString() ?: return true
                                    val decision = RedirectGuard.evaluateNavigation(
                                        currentUrl = view?.url,
                                        targetUrl = popupUrl,
                                        isHttpRedirect = false,
                                        adBlockEnabled = adBlockState,
                                        redirectGuardEnabled = redirectGuardState,
                                        customBlockedDomains = customDomainsState
                                    )
                                    if (decision.shouldBlock) {
                                        mainHandler.post {
                                            onBlockedAd(tab.id)
                                            decision.reason?.let { onShowMessage(it) }
                                        }
                                    } else if (looksLikeDirectDownload(popupUrl)) {
                                        onDownloadIntercepted(
                                            popupUrl,
                                            view?.settings?.userAgentString,
                                            null,
                                            null,
                                            -1L,
                                            view?.url
                                        )
                                    } else {
                                        // Open legitimate popup/download window in current tab (fixes Google Drive!)
                                        view?.loadUrl(popupUrl)
                                    }
                                    runCatching { popupView?.destroy() }
                                    return true
                                }
                            }
                        }
                        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                        transport.webView = tempWebView
                        resultMsg.sendToTarget()
                        return true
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

    fun getOrCreateSwipeContainer(tab: BrowserTab): SwipeRefreshLayout {
        val wv = getOrCreateWebView(tab)
        return swipeLayouts.getOrPut(tab.id) {
            SwipeRefreshLayout(context).apply {
                val bgColor = (if (tab.isIncognito) palette.incognitoSurface else palette.surface).toArgb()
                setProgressBackgroundColorSchemeColor(bgColor)
                setColorSchemeColors(
                    (if (tab.isIncognito) palette.incognitoAccent else palette.primary).toArgb(),
                    0xFFFF9800.toInt()
                )
                setOnChildScrollUpCallback { _, _ ->
                    wv.canScrollVertically(-1) || wv.scrollY > 0
                }
                setOnRefreshListener {
                    safeReloadTab(tab.id, showOverlay = false)
                }
                (wv.parent as? ViewGroup)?.removeView(wv)
                addView(
                    wv,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
        }.also { sr ->
            if (wv.parent !== sr) {
                (wv.parent as? ViewGroup)?.removeView(wv)
                sr.removeAllViews()
                sr.addView(
                    wv,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
        }
    }

    LaunchedEffect(desktopUserAgent, desktopModeDomains) {
        webViews.forEach { (id, wv) ->
            val tabUrl = tabLastUrls[id] ?: tabs.firstOrNull { it.id == id }?.url
            val prevUa = wv.settings.userAgentString
            applyDesktopModeForUrl(wv, tabUrl)
            if (id == activeTabId && !tabUrl.isNullOrBlank() && tabUrl != BrowserTab.HOME_URL && prevUa != wv.settings.userAgentString) {
                safeReloadTab(id, showOverlay = false)
            }
        }
    }

    LaunchedEffect(nightMode, palette.background, palette.incognitoBg) {
        webViews.forEach { (id, wv) ->
            val isInc = webViewIncognitoFlags[id] == true
            val bg = if (isInc) palette.incognitoBg else palette.background
            wv.setBackgroundColor(bg.toArgb())
            swipeLayouts[id]?.setProgressBackgroundColorSchemeColor(
                (if (isInc) palette.incognitoSurface else palette.surface).toArgb()
            )
        }
    }

    LaunchedEffect(pendingNavCommand) {
        pendingNavCommand.collect { (tabId, targetUrl) ->
            if (targetUrl != BrowserTab.HOME_URL) {
                pageVisualReady[tabId] = false
                tabLastUrls[tabId] = targetUrl
                val targetTab = tabs.firstOrNull { it.id == tabId } ?: activeTab
                val wv = getOrCreateWebView(targetTab)
                applyDesktopModeForUrl(wv, targetUrl)
                wv.loadUrl(targetUrl)
            }
        }
    }

    LaunchedEffect(tabs) {
        val liveIds = tabs.map { it.id }.toSet()
        webViews.keys.filter { it !in liveIds }.forEach { destroyWebView(it) }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViews.keys.toList().forEach { destroyWebView(it) }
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
        if (!fallbackUrl.isNullOrBlank()) onNavigate(fallbackUrl)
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

    fun shareCurrentPage() {
        if (isHome) return
        runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, activeTab.title)
                putExtra(Intent.EXTRA_TEXT, activeTab.url)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share link"))
        }
    }

    LaunchedEffect(isBrowserVisible) {
        if (!isBrowserVisible) {
            isAddressFocused = false
            onClearGoogleSuggestions()
            focusManager.clearFocus(force = true)
        }
        webViews.values.forEach { wv ->
            wv.visibility = if (isBrowserVisible) View.VISIBLE else View.INVISIBLE
            wv.isEnabled = isBrowserVisible
        }
        swipeLayouts.values.forEach { sr ->
            sr.visibility = if (isBrowserVisible) View.VISIBLE else View.INVISIBLE
            sr.isEnabled = isBrowserVisible
        }
    }

    val activeWebView = if (!isHome) webViews[activeTab.id] else null
    BackHandler(enabled = isBrowserVisible) {
        when {
            isAddressFocused -> {
                isAddressFocused = false
                onClearGoogleSuggestions()
                focusManager.clearFocus()
            }
            showMenuDrawer -> showMenuDrawer = false
            editingSpeedDial != null -> editingSpeedDial = null
            showAddSpeedDial -> {
                showAddSpeedDial = false
                prefillSpeedDial = null
            }
            showManageCardsDialog -> showManageCardsDialog = false
            showBookmarksDialog -> showBookmarksDialog = false
            showToolsDialog -> showToolsDialog = false
            showHistoryDialog -> showHistoryDialog = false
            showTabSwitcher -> showTabSwitcher = false
            !isHome && activeWebView?.canGoBack() == true -> activeWebView.goBack()
            !isHome -> onGoHome()
            tabs.size > 1 -> onCloseTab(activeTab.id)
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs < 2000L) {
                    onRequestExit()
                } else {
                    lastBackPressMs = now
                    onShowMessage("Press Back again to exit")
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(screenBg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Link Refresh Mode Banner (UC Browser expired-link resume!)
            if (refreshMode != null) {
                Surface(color = AmberExpired.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, tint = AmberExpired, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Refreshing link (${refreshMode.downloadedPercent}% saved)",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberExpired,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Tap Download for ${refreshMode.fileName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isIncognito) Color.White else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onCancelRefreshMode, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = AmberExpired)
                        }
                    }
                }
            }

            // Top Search / URL Bar (matches screenshot #1 cleanly on Home, compact omnibox when browsing!)
            Surface(color = barSurface, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isHome) {
                            // Live Ad Block Shield button when browsing
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        onToggleAdBlock()
                                        safeReloadTab(activeTab.id, showOverlay = false)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Shield,
                                    contentDescription = "Ad Block",
                                    tint = if (adBlockEnabled) EmeraldDone else palette.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                if (adBlockEnabled && activeTab.blockedAdsCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 1.dp, y = 2.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldDone)
                                            .padding(horizontal = 3.dp)
                                    ) {
                                        Text(
                                            if (activeTab.blockedAdsCount > 99) "99+" else "${activeTab.blockedAdsCount}",
                                            color = Color.White,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                        }

                        // Rounded pill search box (Screenshot #1 style!)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(if (isIncognito) palette.incognitoCard else palette.surface)
                                .border(1.2.dp, if (isIncognito) palette.incognitoAccent.copy(alpha = 0.5f) else palette.outline, RoundedCornerShape(24.dp))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Colored Google-style G monogram (or incognito eye)
                            if (isIncognito) {
                                Icon(
                                    Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    tint = palette.incognitoAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Text(
                                    text = "G",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF4285F4)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (addressText.isEmpty()) {
                                    Text(
                                        text = if (isIncognito) "Search privately or URL" else "Search or Enter URL",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isIncognito) palette.incognitoAccent.copy(alpha = 0.8f) else palette.textPrimary.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = addressText,
                                    onValueChange = {
                                        addressText = it
                                        onAddressQueryChanged(it, isIncognito)
                                    },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = if (isIncognito) Color.White else palette.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    cursorBrush = SolidColor(accent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            if (addressText.isNotBlank()) {
                                                isAddressFocused = false
                                                onClearGoogleSuggestions()
                                                focusManager.clearFocus()
                                                onNavigate(addressText)
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { isAddressFocused = it.isFocused }
                                )
                            }
                            if (addressText.isNotEmpty() && (!isHome || isAddressFocused)) {
                                IconButton(
                                    onClick = {
                                        addressText = ""
                                        onClearGoogleSuggestions()
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                                }
                            } else {
                                IconButton(onClick = { launchVoiceSearch() }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        Icons.Rounded.Mic,
                                        contentDescription = "Voice search",
                                        tint = if (isIncognito) palette.incognitoAccent else palette.textPrimary.copy(alpha = 0.75f),
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (activeTab.isLoading && !isHome) {
                        LinearProgressIndicator(
                            progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(2.5.dp),
                            color = accent,
                            trackColor = palette.elevated
                        )
                    }

                    // Mixed URL & Search History Suggestions Dropdown
                    if (isAddressFocused && urlSuggestions.isNotEmpty()) {
                        Surface(
                            color = if (isIncognito) palette.incognitoSurface else palette.surface,
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                HorizontalDivider(color = palette.divider)
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((urlSuggestions.size.coerceAtMost(6) * 52).dp)
                                ) {
                                    items(urlSuggestions, key = { it.id }) { suggestion ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    addressText = suggestion.targetInput
                                                    isAddressFocused = false
                                                    onClearGoogleSuggestions()
                                                    focusManager.clearFocus()
                                                    onNavigate(suggestion.targetInput)
                                                }
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            when (suggestion.kind) {
                                                SuggestionKind.SEARCH_HISTORY -> Icon(Icons.Rounded.History, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(19.dp))
                                                SuggestionKind.GOOGLE_SUGGEST -> Icon(Icons.Rounded.Search, contentDescription = null, tint = Color(0xFF4285F4), modifier = Modifier.size(19.dp))
                                                SuggestionKind.BROWSING_HISTORY -> Icon(Icons.Rounded.Language, contentDescription = null, tint = palette.primary, modifier = Modifier.size(19.dp))
                                                SuggestionKind.BOOKMARK -> Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = Color(0xFF00C9A7), modifier = Modifier.size(19.dp))
                                                SuggestionKind.SPEED_DIAL -> Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color(suggestion.colorHex ?: 0xFF2196F3L)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(suggestion.primaryText.firstOrNull()?.uppercase() ?: "?", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                }
                                                SuggestionKind.DIRECT_URL -> Icon(Icons.Rounded.Language, contentDescription = null, tint = EmeraldDone, modifier = Modifier.size(19.dp))
                                                SuggestionKind.WEB_SEARCH -> Icon(Icons.Rounded.Search, contentDescription = null, tint = Color(0xFF4285F4), modifier = Modifier.size(19.dp))
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = suggestion.primaryText,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (isIncognito) Color.White else palette.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                suggestion.secondaryText?.let { sub ->
                                                    Text(
                                                        text = sub,
                                                        fontSize = 11.sp,
                                                        color = palette.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (suggestion.deletableSearchId != null) {
                                                IconButton(
                                                    onClick = { onDeleteSearchHistoryEntry(suggestion.deletableSearchId) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Close, contentDescription = "Remove search", tint = palette.textSecondary, modifier = Modifier.size(15.dp))
                                                }
                                            } else if (suggestion.deletableHistoryId != null) {
                                                IconButton(
                                                    onClick = { onDeleteHistoryEntry(suggestion.deletableHistoryId) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Close, contentDescription = "Remove history", tint = palette.textSecondary, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    addressText = suggestion.insertText
                                                    onAddressQueryChanged(suggestion.insertText, isIncognito)
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Rounded.NorthWest, contentDescription = "Fill into bar", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        HorizontalDivider(color = palette.divider.copy(alpha = 0.5f))
                                    }
                                }
                                if (addressText.isBlank() && searchHistoryItems.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 2.dp),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = onClearSearchHistory) {
                                            Text("Clear search history", fontSize = 11.sp, color = palette.textSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Cross-Site Redirect Recovery Bar (jumps straight past 2-3 redirects to your main site!)
            if (!isHome && activeTab.isAwayFromMainSite && !activeTab.mainSiteDomain.isNullOrBlank()) {
                val currentHost = RedirectGuard.extractHost(activeTab.url) ?: "other site"
                Surface(color = AmberExpired.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberExpired, modifier = Modifier.size(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Left ${activeTab.mainSiteDomain}", style = MaterialTheme.typography.labelSmall, color = AmberExpired, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Now on $currentHost", fontSize = 10.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { jumpBackToMainSite(activeTab) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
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
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text("Stay", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Google Drive 1-Tap Direct Download Helper Bar (always works even when Drive's web button struggles!)
            val driveFileId = if (!isHome) GoogleDriveResolver.extractFileId(activeTab.url) else null
            if (driveFileId != null) {
                Surface(color = Color(0xFF2196F3).copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = Color(0xFF1976D2), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Google Drive file detected",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isIncognito) Color.White else Color(0xFF0D47A1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = {
                                val directUrl = GoogleDriveResolver.toDirectDownloadUrl(activeTab.url)
                                onDownloadIntercepted(
                                    directUrl,
                                    webViews[activeTab.id]?.settings?.userAgentString ?: currentUa(),
                                    null,
                                    null,
                                    -1L,
                                    activeTab.url
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2196F3)),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Fast Download", fontSize = 12.sp, color = Color.White)
                        }
                    }
                }
            }

            // Main Viewport: Clean UC Browser Home OR Live WebView with smooth tab-switch & loading animations
            Box(modifier = Modifier.weight(1f).fillMaxWidth().background(screenBg)) {
                val viewportKey = activeTab.id to isHome
                AnimatedContent(
                    targetState = viewportKey,
                    contentKey = { it },
                    transitionSpec = {
                        val sameTab = initialState.first == targetState.first
                        if (sameTab) {
                            (fadeIn(tween(200)) + scaleIn(
                                initialScale = 0.97f,
                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                            )) togetherWith (fadeOut(tween(150)) + scaleOut(
                                targetScale = 0.97f,
                                animationSpec = tween(180, easing = FastOutSlowInEasing)
                            ))
                        } else {
                            val fromIdx = tabs.indexOfFirst { it.id == initialState.first }
                            val toIdx = tabs.indexOfFirst { it.id == targetState.first }
                            val forward = if (fromIdx >= 0 && toIdx >= 0) toIdx >= fromIdx else true
                            (slideInHorizontally(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                initialOffsetX = { width -> if (forward) width / 5 else -width / 5 }
                            ) + fadeIn(tween(220)) + scaleIn(
                                initialScale = 0.96f,
                                animationSpec = tween(240, easing = FastOutSlowInEasing)
                            )) togetherWith (slideOutHorizontally(
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                targetOffsetX = { width -> if (forward) -width / 5 else width / 5 }
                            ) + fadeOut(tween(160)) + scaleOut(
                                targetScale = 0.96f,
                                animationSpec = tween(200, easing = FastOutSlowInEasing)
                            ))
                        }
                    },
                    label = "tab_viewport_transition",
                    modifier = Modifier.fillMaxSize()
                ) { (tabId, tabIsHome) ->
                    val displayedTab = tabs.firstOrNull { it.id == tabId }
                    val displayedIsIncognito = displayedTab?.isIncognito ?: isIncognito
                    val displayedBg = if (displayedIsIncognito) palette.incognitoBg else palette.background
                    val displayedAccent = if (displayedIsIncognito) palette.incognitoAccent else palette.primary

                    if (displayedTab == null) {
                        Box(modifier = Modifier.fillMaxSize().background(displayedBg))
                    } else if (tabIsHome) {
                        UcHomeScreen(
                            isIncognito = displayedIsIncognito,
                            speedDialItems = speedDialItems,
                            historyItems = historyItems,
                            expiredDownloadsCount = expiredDownloads.size,
                            newsEnabled = newsEnabled,
                            newsLanguage = newsLanguage,
                            newsArticles = newsArticles,
                            newsLoading = newsLoading,
                            newsError = newsError,
                            onNewsLanguageChange = onNewsLanguageChange,
                            onRefreshNews = onRefreshNews,
                            onOpenUrl = onNavigate,
                            onOpenDownloads = onJumpToDownloads,
                            onOpenManageCards = { showManageCardsDialog = true },
                            onEditSpeedDial = { editingSpeedDial = it },
                            onClearHistory = onClearAllHistory,
                            onOpenHistoryDialog = {
                                historyInitialThisTab = false
                                showHistoryDialog = true
                            }
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(displayedBg)) {
                            val webView = key(displayedTab.id) {
                                val wv = getOrCreateWebView(displayedTab)
                                val sr = getOrCreateSwipeContainer(displayedTab)
                                LaunchedEffect(displayedTab.id, displayedTab.url) {
                                    if (wv.url.isNullOrBlank() && displayedTab.url != BrowserTab.HOME_URL) {
                                        pageVisualReady[displayedTab.id] = false
                                        wv.loadUrl(displayedTab.url)
                                    }
                                }
                                AndroidView(
                                    factory = {
                                        (sr.parent as? ViewGroup)?.removeView(sr)
                                        wv.setBackgroundColor(displayedBg.toArgb())
                                        wv.visibility = if (isBrowserVisible) View.VISIBLE else View.INVISIBLE
                                        wv.isEnabled = isBrowserVisible
                                        sr.visibility = if (isBrowserVisible) View.VISIBLE else View.INVISIBLE
                                        sr.isEnabled = isBrowserVisible
                                        sr
                                    },
                                    update = {
                                        wv.setBackgroundColor(displayedBg.toArgb())
                                        wv.visibility = if (isBrowserVisible) View.VISIBLE else View.INVISIBLE
                                        wv.isEnabled = isBrowserVisible
                                        it.visibility = if (isBrowserVisible) View.VISIBLE else View.INVISIBLE
                                        it.isEnabled = isBrowserVisible
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                                wv
                            }

                            val showLoadingOverlay = pageVisualReady[displayedTab.id] != true
                            // Watchdog: never trap the user behind the full-screen loading screen
                            LaunchedEffect(displayedTab.id, showLoadingOverlay, displayedTab.progress >= 90) {
                                if (showLoadingOverlay) {
                                    val waitMs = if (displayedTab.progress >= 90) 350L else 4000L
                                    delay(waitMs)
                                    pageVisualReady[displayedTab.id] = true
                                    keepVisibleOnReload.remove(displayedTab.id)
                                    stopSwipeSpinner(displayedTab.id)
                                }
                            }
                            val displayHost = remember(displayedTab.url) {
                                RedirectGuard.extractHost(displayedTab.url)
                                    ?: displayedTab.url.removePrefix("https://").removePrefix("http://").substringBefore('/')
                            }
                            val isSearchPage = displayedTab.url.contains("/search?", ignoreCase = true) ||
                                displayedTab.url.contains("?q=", ignoreCase = true)

                            androidx.compose.animation.AnimatedVisibility(
                                visible = showLoadingOverlay,
                                enter = fadeIn(animationSpec = tween(60)),
                                exit = fadeOut(animationSpec = tween(180)),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(displayedBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(horizontal = 28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(48.dp),
                                                color = displayedAccent,
                                                trackColor = palette.elevated,
                                                strokeWidth = 3.5.dp
                                            )
                                            Icon(
                                                imageVector = if (isSearchPage) Icons.Rounded.Search else Icons.Rounded.Language,
                                                contentDescription = null,
                                                tint = displayedAccent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Text(
                                            text = if (isSearchPage) "Searching $searchEngineName…" else "Loading $displayHost…",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (displayedIsIncognito) Color.White else palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = displayedTab.url,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                        val pct = displayedTab.progress.coerceIn(5, 100)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            LinearProgressIndicator(
                                                progress = { pct / 100f },
                                                modifier = Modifier
                                                    .width(170.dp)
                                                    .height(5.dp)
                                                    .clip(RoundedCornerShape(4.dp)),
                                                color = displayedAccent,
                                                trackColor = palette.elevated
                                            )
                                            Text(
                                                text = "$pct%",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.textSecondary
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                webView.stopLoading()
                                                pageVisualReady[displayedTab.id] = true
                                                onGoHome()
                                            }
                                        ) {
                                            Text("Cancel", color = palette.textSecondary, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Minimalist UC Browser 5-Icon Bottom Bar (Screenshot #1 style!)
            Surface(color = barSurface, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Subtle handle pill above bottom bar
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp, bottom = 2.dp)
                            .width(24.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette.textSecondary.copy(alpha = 0.25f))
                            .clickable { showMenuDrawer = true }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val canGoBack = !isHome && webViews[activeTab.id]?.canGoBack() == true
                        Box(
                            modifier = Modifier
                                .size(42.dp)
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
                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Back",
                                tint = if (canGoBack) (if (isIncognito) Color.White else palette.textPrimary) else palette.textSecondary.copy(alpha = 0.35f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        val canGoForward = !isHome && webViews[activeTab.id]?.canGoForward() == true
                        IconButton(
                            onClick = { webViews[activeTab.id]?.goForward() },
                            enabled = canGoForward
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Forward",
                                tint = if (canGoForward) (if (isIncognito) Color.White else palette.textPrimary) else palette.textSecondary.copy(alpha = 0.35f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        IconButton(onClick = { showMenuDrawer = true }) {
                            Icon(
                                Icons.Rounded.Menu,
                                contentDescription = "Menu",
                                tint = if (isIncognito) Color.White else palette.textPrimary,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                        // Tabs square count box
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.6.dp, if (isIncognito) palette.incognitoAccent else palette.textPrimary, RoundedCornerShape(6.dp))
                                .clickable {
                                    if (!isHome) {
                                        captureWebViewPreview(activeTab.id, webViews[activeTab.id])
                                    }
                                    showTabSwitcher = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${tabs.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isIncognito) palette.incognitoAccent else palette.textPrimary
                            )
                        }
                        IconButton(onClick = onGoHome) {
                            Icon(
                                Icons.Rounded.Home,
                                contentDescription = "Home",
                                tint = if (isIncognito) Color.White else palette.textPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        // Slide-up UC Browser Menu Drawer (Screenshot #2!)
        if (showMenuDrawer) {
            val normalizedCurrentUrl = activeTab.url.trim().trimEnd('/').lowercase()
            val currentHost = if (isHome) null else RedirectGuard.baseDomain(activeTab.url)
            val existingSpeedDial = if (isHome) null else speedDialItems.firstOrNull { item ->
                item.url.trim().trimEnd('/').lowercase() == normalizedCurrentUrl ||
                    (currentHost != null && RedirectGuard.baseDomain(item.url) == currentHost)
            }
            UcMenuDrawer(
                isIncognito = isIncognito,
                isHome = isHome,
                isBookmarked = isBookmarked,
                isInSpeedDial = existingSpeedDial != null,
                nightMode = nightMode,
                adBlockEnabled = adBlockEnabled,
                redirectGuardEnabled = redirectGuardEnabled,
                currentSiteHost = if (isHome) null else DesktopModePolicy.normalizeDomain(activeTab.url),
                isDesktopForSite = DesktopModePolicy.isDesktopEnabled(activeTab.url, desktopUserAgent, desktopModeDomains),
                totalBlockedAds = totalBlockedAds,
                totalDownloadedBytes = totalDownloadedBytes,
                activeDownloadsCount = activeDownloadsCount,
                expiredDownloadsCount = expiredDownloads.size,
                onDismiss = { showMenuDrawer = false },
                onOpenBookmarks = { showBookmarksDialog = true },
                onOpenHistory = {
                    historyInitialThisTab = !isHome
                    showHistoryDialog = true
                },
                onOpenDownloads = onJumpToDownloads,
                onOpenIncognito = { onNewTab(true) },
                onOpenTools = { showToolsDialog = true },
                onToggleBookmark = { onToggleBookmark(activeTab.title, activeTab.url) },
                onAddToSpeedDial = {
                    if (!isHome) {
                        if (existingSpeedDial != null) {
                            editingSpeedDial = existingSpeedDial
                        } else {
                            val suggestedTitle = activeTab.title
                                .takeIf { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }
                                ?.take(24)
                                ?: (RedirectGuard.extractHost(activeTab.url) ?: "Website")
                                    .removePrefix("www.")
                                    .substringBefore('.')
                                    .replaceFirstChar { it.uppercase() }
                            prefillSpeedDial = suggestedTitle to activeTab.url
                            showAddSpeedDial = true
                        }
                    }
                },
                onToggleNightMode = onToggleNightMode,
                onToggleDesktopForSite = {
                    if (!isHome) onToggleDesktopForSite(activeTab.url)
                },
                onRefresh = {
                    if (!isHome) safeReloadTab(activeTab.id, showOverlay = false)
                },
                onToggleAdBlock = {
                    onToggleAdBlock()
                    if (!isHome) safeReloadTab(activeTab.id, showOverlay = false)
                },
                onShare = { shareCurrentPage() },
                onOpenSettings = onOpenSettings,
                onClearIncognitoOrExit = {
                    if (isIncognito) {
                        onCloseAllIncognito()
                    } else {
                        if (incognitoCount > 0) onCloseAllIncognito()
                        onRequestExit()
                    }
                }
            )
        }

        // Full-screen UC Browser Tab Switcher Card Carousel
        androidx.compose.animation.AnimatedVisibility(
            visible = showTabSwitcher,
            enter = fadeIn(animationSpec = tween(200)) + scaleIn(
                initialScale = 1.07f,
                animationSpec = tween(240, easing = FastOutSlowInEasing)
            ),
            exit = fadeOut(animationSpec = tween(160)) + scaleOut(
                targetScale = 1.07f,
                animationSpec = tween(200, easing = FastOutSlowInEasing)
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            UcTabSwitcher(
                tabs = tabs,
                activeTabId = activeTabId,
                speedDialItems = speedDialItems,
                tabPreviews = tabPreviews,
                lastClosedTab = lastClosedTab,
                onSelectTab = onSelectTab,
                onCloseTab = onCloseTab,
                onNewTab = onNewTab,
                onCloseAllIncognito = onCloseAllIncognito,
                onCloseAllTabs = onCloseAllTabs,
                onUndoCloseTab = onUndoCloseTab,
                onDismiss = { showTabSwitcher = false }
            )
        }
    }

    // Manage Cards / Customize Speed Dial Dialog
    if (showManageCardsDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showManageCardsDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Manage Speed Dial", color = palette.textPrimary)
                    TextButton(onClick = onResetSpeedDial) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Reset")
                    }
                }
            },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(speedDialItems, key = { it.id }) { item ->
                        val idx = speedDialItems.indexOfFirst { it.id == item.id }
                        Surface(color = palette.card, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(item.colorHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(item.title.firstOrNull()?.uppercase() ?: "?", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.url, fontSize = 10.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { onMoveSpeedDial(item.id, -1) }, enabled = idx > 0, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Up", modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { onMoveSpeedDial(item.id, 1) }, enabled = idx < speedDialItems.lastIndex, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Down", modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { editingSpeedDial = item }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { onDeleteSpeedDial(item.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = CoralError, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showAddSpeedDial = true }, colors = ButtonDefaults.buttonColors(containerColor = palette.primary)) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Website")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManageCardsDialog = false }) { Text("Done") }
            }
        )
    }

    // Bookmarks Dialog
    if (showBookmarksDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showBookmarksDialog = false },
            title = { Text("Bookmarks (${bookmarks.size})", color = palette.textPrimary) },
            text = {
                if (bookmarks.isEmpty()) {
                    Text("No bookmarks saved yet. Open Menu → Add Bookmark on any page.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(bookmarks, key = { it.id }) { bm ->
                            Surface(
                                color = palette.card,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    onNavigate(bm.url)
                                    showBookmarksDialog = false
                                }
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = Color(0xFF00C9A7), modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bm.title, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(bm.url, fontSize = 10.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onDeleteBookmark(bm.id) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBookmarksDialog = false }) { Text("Close") } }
        )
    }

    // Quick Tools Dialog (from UC Menu Drawer "Tools")
    if (showToolsDialog) {
        AlertDialog(
            containerColor = palette.surface,
            onDismissRequest = { showToolsDialog = false },
            title = { Text("Quick Tools", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Ad Blocker", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text("Blocks ads & trackers", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        Switch(checked = adBlockEnabled, onCheckedChange = { onToggleAdBlock() })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Redirect Guard", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text("Blocks popups & ad hijacks", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        Switch(checked = redirectGuardEnabled, onCheckedChange = { onToggleRedirectGuard() })
                    }
                    if (!isHome) {
                        val siteHost = DesktopModePolicy.normalizeDomain(activeTab.url)
                        if (siteHost != null) {
                            val siteDesktopOn = DesktopModePolicy.isDesktopEnabled(activeTab.url, desktopUserAgent, desktopModeDomains)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text("Desktop (This Site)", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                    Text(siteHost, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Switch(checked = siteDesktopOn, onCheckedChange = { onToggleDesktopForSite(activeTab.url) })
                            }
                        }
                    }
                    if (!isHome) {
                        val normalizedCurrentUrl = activeTab.url.trim().trimEnd('/').lowercase()
                        val currentHost = RedirectGuard.baseDomain(activeTab.url)
                        val existingSd = speedDialItems.firstOrNull { item ->
                            item.url.trim().trimEnd('/').lowercase() == normalizedCurrentUrl ||
                                (currentHost != null && RedirectGuard.baseDomain(item.url) == currentHost)
                        }
                        OutlinedButton(
                            onClick = {
                                showToolsDialog = false
                                if (existingSd != null) {
                                    editingSpeedDial = existingSd
                                } else {
                                    val suggestedTitle = activeTab.title
                                        .takeIf { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }
                                        ?.take(24)
                                        ?: (RedirectGuard.extractHost(activeTab.url) ?: "Website")
                                            .removePrefix("www.")
                                            .substringBefore('.')
                                            .replaceFirstChar { it.uppercase() }
                                    prefillSpeedDial = suggestedTitle to activeTab.url
                                    showAddSpeedDial = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (existingSd != null) "Edit Speed Dial Card" else "Add to Speed Dial")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Desktop Site (All Sites)", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text("Request desktop pages everywhere", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        Switch(checked = desktopUserAgent, onCheckedChange = { onToggleDesktopUa() })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showToolsDialog = false }) { Text("Done") } }
        )
    }

    if (showAddSpeedDial) {
        SpeedDialEditorDialog(
            existing = null,
            initialTitle = prefillSpeedDial?.first.orEmpty(),
            initialUrl = prefillSpeedDial?.second.orEmpty(),
            onDismiss = {
                showAddSpeedDial = false
                prefillSpeedDial = null
            },
            onSave = { title, url, colorHex ->
                showAddSpeedDial = false
                prefillSpeedDial = null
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun UcHomeScreen(
    isIncognito: Boolean,
    speedDialItems: List<SpeedDialEntity>,
    historyItems: List<HistoryEntity>,
    expiredDownloadsCount: Int,
    newsEnabled: Boolean,
    newsLanguage: NewsLanguage,
    newsArticles: List<NewsArticle>,
    newsLoading: Boolean,
    newsError: String?,
    onNewsLanguageChange: (NewsLanguage) -> Unit,
    onRefreshNews: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenManageCards: () -> Unit,
    onEditSpeedDial: (SpeedDialEntity) -> Unit,
    onClearHistory: () -> Unit,
    onOpenHistoryDialog: () -> Unit
) {
    val palette = LocalTurboPalette.current
    val textColor = if (isIncognito) Color.White else palette.textPrimary
    val mutedColor = if (isIncognito) Color.White.copy(alpha = 0.65f) else palette.textSecondary
    var showMostVisitedMenu by remember { mutableStateOf(false) }
    var manualPullRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(manualPullRefreshing, newsLoading) {
        if (manualPullRefreshing) {
            delay(650L)
            if (!newsLoading) {
                manualPullRefreshing = false
            }
        }
    }

    // Build compact 6-column grid tiles with Download & All Sites always accessible (matches Screenshot #1!)
    val tiles: List<GridTile> = remember(speedDialItems) {
        speedDialItems.map { GridTile(speedDial = it) } +
            GridTile(specialKind = SpecialTileKind.DOWNLOAD) +
            GridTile(specialKind = SpecialTileKind.ALL_SITES)
    }
    val rows = tiles.chunked(6)

    PullToRefreshBox(
        isRefreshing = manualPullRefreshing || (newsEnabled && newsLoading),
        onRefresh = {
            manualPullRefreshing = true
            onRefreshNews()
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        // 6-column rounded-square Speed Dial icon grid
        items(rows.size) { rowIdx ->
            val row = rows[rowIdx]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                for (col in 0 until 6) {
                    if (col < row.size) {
                        val tile = row[col]
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .combinedClickable(
                                    onClick = {
                                        when (tile.specialKind) {
                                            SpecialTileKind.DOWNLOAD -> onOpenDownloads()
                                            SpecialTileKind.ALL_SITES -> onOpenManageCards()
                                            null -> tile.speedDial?.let { onOpenUrl(it.url) }
                                        }
                                    },
                                    onLongClick = {
                                        tile.speedDial?.let { onEditSpeedDial(it) }
                                    }
                                )
                                .padding(horizontal = 2.dp, vertical = 2.dp)
                        ) {
                            when (tile.specialKind) {
                                SpecialTileKind.DOWNLOAD -> {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Brush.linearGradient(listOf(Color(0xFF42A5F5), Color(0xFF1E88E5)))),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = "Download", tint = Color.White, modifier = Modifier.size(26.dp))
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text("Download", fontSize = 11.sp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                SpecialTileKind.ALL_SITES -> {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isIncognito) palette.incognitoCard else palette.card),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Apps, contentDescription = "All Sites", tint = Color(0xFF2196F3), modifier = Modifier.size(28.dp))
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text("All Sites", fontSize = 11.sp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                null -> {
                                    val sd = tile.speedDial!!
                                    val tileColor = Color(sd.colorHex)
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(tileColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            sd.title.firstOrNull()?.uppercase() ?: "?",
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(sd.title, fontSize = 11.sp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // Expired downloads compact alert pill if any
        if (!isIncognito && expiredDownloadsCount > 0) {
            item {
                Surface(
                    color = AmberExpired.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenDownloads() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberExpired, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "$expiredDownloadsCount expired download${if (expiredDownloadsCount > 1) "s" else ""} — tap to refresh & resume",
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberExpired
                        )
                    }
                }
            }
        }

        // Most Visited Section (exact UC Browser visual style from Screenshot #1!)
        if (!isIncognito) {
            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(16.dp)
                                .rotate(14f)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0xFFFFC107))
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Most Visited",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            color = textColor
                        )
                    }
                    Box {
                        IconButton(onClick = { showMostVisitedMenu = true }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = mutedColor)
                        }
                        DropdownMenu(
                            expanded = showMostVisitedMenu,
                            onDismissRequest = { showMostVisitedMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("View all history") },
                                onClick = { showMostVisitedMenu = false; onOpenHistoryDialog() }
                            )
                            DropdownMenuItem(
                                text = { Text("Clear history") },
                                onClick = { showMostVisitedMenu = false; onClearHistory() }
                            )
                        }
                    }
                }
            }

            if (historyItems.isEmpty()) {
                item {
                    Text(
                        "Sites you visit will appear here for quick access past redirects.",
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                    )
                }
            } else {
                val recent = historyItems.take(6)
                items(recent, key = { it.id }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenUrl(entry.url) }
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val badgeLetter = entry.domain.take(2).replaceFirstChar { it.uppercase() }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .border(1.dp, palette.outline, CircleShape)
                                .background(palette.card),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(badgeLetter, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = textColor)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = entry.title.ifBlank { entry.url },
                            fontSize = 14.sp,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = palette.divider.copy(alpha = 0.6f))
                }
            }
        } else {
            item {
                Surface(
                    color = palette.incognitoCard,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("You're in Incognito Mode", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            "History, form data, and cache are cleared automatically when you close this tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
            }
        }

        // Centered "Manage Cards" Pill Button (Screenshot #1!)
        item {
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onOpenManageCards() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = textColor.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Manage Cards", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = textColor.copy(alpha = 0.85f))
                }
            }
        }

        // Latest News section (English / Hindi toggle)
        if (!isIncognito && newsEnabled) {
            item {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(16.dp)
                                .rotate(14f)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.primary)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Latest News",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            color = textColor
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NewsLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = newsLanguage == lang,
                                onClick = { if (newsLanguage != lang) onNewsLanguageChange(lang) },
                                label = { Text(lang.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.primary.copy(alpha = 0.16f),
                                    selectedLabelColor = palette.primary
                                ),
                                modifier = Modifier.height(30.dp)
                            )
                        }
                        IconButton(
                            onClick = onRefreshNews,
                            enabled = !newsLoading,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Refresh news",
                                tint = mutedColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            when {
                newsLoading && newsArticles.isEmpty() -> {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp, color = palette.primary)
                        }
                    }
                }
                newsError != null && newsArticles.isEmpty() -> {
                    item {
                        Surface(
                            color = palette.card,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = newsError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = mutedColor,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRefreshNews) {
                                    Text("Retry", color = palette.primary)
                                }
                            }
                        }
                    }
                }
                else -> {
                    items(newsArticles, key = { it.url }) { article ->
                        Surface(
                            color = palette.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, palette.outline.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .clickable { onOpenUrl(article.url) }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = article.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = textColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 19.sp
                                )
                                val meta = if (article.publishedAt.isNotBlank()) {
                                    "${article.source} • ${article.publishedAt}"
                                } else {
                                    article.source
                                }
                                Text(
                                    text = meta,
                                    fontSize = 11.sp,
                                    color = mutedColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    item { Spacer(Modifier.height(10.dp)) }
                }
            }
        }
    }
    }
}
