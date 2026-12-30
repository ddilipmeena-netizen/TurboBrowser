package com.turbobrowser.downloader.ui

import android.app.Application
import android.content.Context
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.turbobrowser.downloader.TurboBrowserApp
import com.turbobrowser.downloader.ads.AdMobConfig
import com.turbobrowser.downloader.ads.StartupAdFormat
import com.turbobrowser.downloader.browser.GoogleSuggestClient
import com.turbobrowser.downloader.browser.NewsArticle
import com.turbobrowser.downloader.browser.NewsFeedClient
import com.turbobrowser.downloader.browser.NewsLanguage
import com.turbobrowser.downloader.browser.PersistedTab
import com.turbobrowser.downloader.browser.RedirectGuard
import com.turbobrowser.downloader.browser.TabStateCodec
import com.turbobrowser.downloader.data.model.BookmarkEntity
import com.turbobrowser.downloader.data.model.DefaultSpeedDial
import com.turbobrowser.downloader.data.model.DownloadTaskEntity
import com.turbobrowser.downloader.data.model.DownloadWithSegments
import com.turbobrowser.downloader.data.model.HistoryEntity
import com.turbobrowser.downloader.data.model.SearchHistoryEntity
import com.turbobrowser.downloader.data.model.SpeedDialEntity
import com.turbobrowser.downloader.data.preferences.AppSettings
import com.turbobrowser.downloader.data.preferences.SearchEngine
import com.turbobrowser.downloader.engine.CoordinatorEvent
import com.turbobrowser.downloader.engine.ExpiredLinkRetryPolicy
import com.turbobrowser.downloader.engine.HttpClientProvider
import com.turbobrowser.downloader.engine.NewDownloadRequest
import com.turbobrowser.downloader.engine.ProbeResult
import com.turbobrowser.downloader.engine.RefreshValidationResult
import com.turbobrowser.downloader.engine.UrlProber
import com.turbobrowser.downloader.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.UUID

enum class MainTab { BROWSER, DOWNLOADS, SETTINGS }

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Speed Dial",
    val url: String = HOME_URL,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val isIncognito: Boolean = false,
    val blockedAdsCount: Int = 0,
    val mainSiteUrl: String? = null,
    val mainSiteDomain: String? = null
) {
    val isAwayFromMainSite: Boolean
        get() {
            if (url == HOME_URL || mainSiteDomain.isNullOrBlank()) return false
            val currentDomain = RedirectGuard.baseDomain(url) ?: return false
            return currentDomain != mainSiteDomain
        }

    companion object {
        const val HOME_URL = "about:turbo-home"
    }
}

data class RefreshModeState(
    val taskId: Long,
    val fileName: String,
    val pageUrl: String,
    val downloadedPercent: Int
)

data class PendingDownloadConfirmation(
    val url: String,
    val suggestedFileName: String,
    val pageUrl: String?,
    val mimeType: String?,
    val contentLength: Long,
    val userAgent: String?,
    val cookies: String?,
    val isResolvingName: Boolean = false
)

data class PendingRefreshDecision(
    val task: DownloadTaskEntity,
    val newUrl: String,
    val cookies: String?,
    val referer: String?,
    val userAgent: String?,
    val validation: RefreshValidationResult
)

data class ExpiredLinkPrompt(
    val taskId: Long,
    val fileName: String,
    val reason: String,
    val sourcePageUrl: String?,
    val downloadedPercent: Int,
    val downloadedLabel: String,
    val retriesAttempted: Int,
    val isHardExpiry: Boolean
)

data class StartupAdRequest(
    val id: Long = System.nanoTime(),
    val format: StartupAdFormat,
    val adUnitId: String,
    val isPreview: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TurboBrowserApp
    val coordinator = app.coordinator
    private val settingsRepo = app.settingsRepository
    private val bookmarkDao = app.database.bookmarkDao()
    private val speedDialDao = app.database.speedDialDao()
    private val historyDao = app.database.historyDao()
    private val searchHistoryDao = app.database.searchHistoryDao()

    private val sessionPrefs = application.getSharedPreferences("turbo_session", Context.MODE_PRIVATE)
    private val sharedHttpClient = HttpClientProvider.createClient()
    private val googleSuggestClient = GoogleSuggestClient(sharedHttpClient)
    private val newsFeedClient = NewsFeedClient(sharedHttpClient)
    private var suggestJob: Job? = null
    private var newsJob: Job? = null
    private var lastNewsLoadedAtMs = 0L
    private var lastNewsLanguage: NewsLanguage? = null
    private var startupAdChecked = false

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    val downloads: StateFlow<List<DownloadWithSegments>> = coordinator.downloadsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val bookmarks: StateFlow<List<BookmarkEntity>> = bookmarkDao.observeBookmarks().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val speedDialItems: StateFlow<List<SpeedDialEntity>> = speedDialDao.observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val historyItems: StateFlow<List<HistoryEntity>> = historyDao.observeRecent().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val searchHistoryItems: StateFlow<List<SearchHistoryEntity>> = searchHistoryDao.observeRecent().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _googleSuggestions = MutableStateFlow<List<String>>(emptyList())
    val googleSuggestions: StateFlow<List<String>> = _googleSuggestions.asStateFlow()

    private val _newsArticles = MutableStateFlow<List<NewsArticle>>(emptyList())
    val newsArticles: StateFlow<List<NewsArticle>> = _newsArticles.asStateFlow()

    private val _newsLoading = MutableStateFlow(false)
    val newsLoading: StateFlow<Boolean> = _newsLoading.asStateFlow()

    private val _newsError = MutableStateFlow<String?>(null)
    val newsError: StateFlow<String?> = _newsError.asStateFlow()

    private val _startupAdRequest = MutableStateFlow<StartupAdRequest?>(null)
    val startupAdRequest: StateFlow<StartupAdRequest?> = _startupAdRequest.asStateFlow()

    private val _selectedTab = MutableStateFlow(MainTab.BROWSER)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val restoredSession = TabStateCodec.decode(sessionPrefs.getString(KEY_SAVED_TABS, null))

    private val _browserTabs = MutableStateFlow(
        restoredSession?.tabs?.map { pt ->
            BrowserTab(
                id = pt.id,
                title = pt.title,
                url = pt.url,
                isIncognito = false,
                mainSiteUrl = pt.mainSiteUrl,
                mainSiteDomain = pt.mainSiteDomain
            )
        } ?: listOf(BrowserTab())
    )
    val browserTabs: StateFlow<List<BrowserTab>> = _browserTabs.asStateFlow()

    private val _activeBrowserTabId = MutableStateFlow(
        restoredSession?.activeTabId ?: _browserTabs.value.first().id
    )
    val activeBrowserTabId: StateFlow<String> = _activeBrowserTabId.asStateFlow()

    private val _lastClosedTab = MutableStateFlow<BrowserTab?>(null)
    val lastClosedTab: StateFlow<BrowserTab?> = _lastClosedTab.asStateFlow()

    private val _pendingNavCommand = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 8)
    val pendingNavCommand: SharedFlow<Pair<String, String>> = _pendingNavCommand.asSharedFlow()

    private val _refreshMode = MutableStateFlow<RefreshModeState?>(null)
    val refreshMode: StateFlow<RefreshModeState?> = _refreshMode.asStateFlow()

    private val _pendingDownload = MutableStateFlow<PendingDownloadConfirmation?>(null)
    val pendingDownload: StateFlow<PendingDownloadConfirmation?> = _pendingDownload.asStateFlow()

    private val _pendingRefreshDecision = MutableStateFlow<PendingRefreshDecision?>(null)
    val pendingRefreshDecision: StateFlow<PendingRefreshDecision?> = _pendingRefreshDecision.asStateFlow()

    private val _expiredPromptQueue = MutableStateFlow<List<ExpiredLinkPrompt>>(emptyList())
    val pendingExpiredPrompt: StateFlow<ExpiredLinkPrompt?> = _expiredPromptQueue
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _validatingRefresh = MutableStateFlow(false)
    val validatingRefresh: StateFlow<Boolean> = _validatingRefresh.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

    init {
        viewModelScope.launch {
            if (speedDialDao.count() == 0) {
                speedDialDao.insertAll(DefaultSpeedDial.items())
            }
        }
        viewModelScope.launch {
            val initial = settingsRepo.settingsFlow.first()
            if (initial.newsEnabled) {
                loadNews(initial.newsLanguage)
            }
            if (!startupAdChecked && initial.startupAdEnabled && initial.hasStartupAdConfig) {
                startupAdChecked = true
                _startupAdRequest.value = StartupAdRequest(
                    format = initial.adMobFormat,
                    adUnitId = initial.resolvedAdMobUnitId,
                    isPreview = false
                )
            }
        }
        viewModelScope.launch {
            coordinator.events.collect { event ->
                when (event) {
                    is CoordinatorEvent.Toast -> _uiMessages.emit(event.message)
                    is CoordinatorEvent.DownloadCompleted -> _uiMessages.emit("Completed: ${event.fileName}")
                    is CoordinatorEvent.DownloadExpired -> {
                        val currentSettings = settingsRepo.getCurrent()
                        val showPopup = ExpiredLinkRetryPolicy.shouldShowRedirectPopup(
                            isExpired = event.isHardExpiry,
                            hasSourcePage = !event.pageUrl.isNullOrBlank(),
                            promptEnabled = currentSettings.promptRefreshOnExpire
                        )
                        if (showPopup) {
                            val item = downloads.value.firstOrNull { it.task.id == event.taskId }
                            val pct = item?.progressPercent ?: 0
                            val label = if (item != null && item.downloadedBytes > 0L) {
                                if (item.totalBytes > 0L) {
                                    "${Formatters.formatBytes(item.downloadedBytes)} / ${Formatters.formatBytes(item.totalBytes)}"
                                } else {
                                    Formatters.formatBytes(item.downloadedBytes)
                                }
                            } else ""
                            val prompt = ExpiredLinkPrompt(
                                taskId = event.taskId,
                                fileName = event.fileName,
                                reason = event.reason,
                                sourcePageUrl = event.pageUrl ?: item?.task?.pageUrl,
                                downloadedPercent = pct,
                                downloadedLabel = label,
                                retriesAttempted = event.retriesAttempted,
                                isHardExpiry = event.isHardExpiry
                            )
                            _expiredPromptQueue.update { queue ->
                                if (queue.any { it.taskId == prompt.taskId }) queue else queue + prompt
                            }
                        } else {
                            _uiMessages.emit("Link expired: ${event.fileName}")
                        }
                    }
                }
            }
        }
    }

    fun dismissExpiredPrompt() {
        _expiredPromptQueue.update { it.drop(1) }
    }

    fun openSourceSiteForExpiredPrompt() {
        val prompt = _expiredPromptQueue.value.firstOrNull() ?: return
        dismissExpiredPrompt()
        val item = downloads.value.firstOrNull { it.task.id == prompt.taskId }
        if (item != null) {
            startBrowserLinkRefresh(item)
        } else if (!prompt.sourcePageUrl.isNullOrBlank()) {
            openExternalUrl(prompt.sourcePageUrl)
        }
    }

    fun retryExpiredPrompt() {
        val prompt = _expiredPromptQueue.value.firstOrNull() ?: return
        dismissExpiredPrompt()
        coordinator.resume(prompt.taskId)
    }

    fun findDownloadById(taskId: Long): DownloadWithSegments? =
        downloads.value.firstOrNull { it.task.id == taskId }

    fun dismissStartupAd() {
        _startupAdRequest.value = null
    }

    fun onAddressQueryChanged(query: String, isIncognito: Boolean) {
        suggestJob?.cancel()
        val trimmed = query.trim()
        if (isIncognito || trimmed.length < 2 || looksLikeDirectUrl(trimmed)) {
            _googleSuggestions.value = emptyList()
            return
        }
        val langCode = settings.value.newsLanguage.code
        suggestJob = viewModelScope.launch {
            delay(250L)
            val fetched = withContext(Dispatchers.IO) {
                googleSuggestClient.fetchSuggestions(trimmed, languageCode = langCode, maxResults = 6)
            }
            _googleSuggestions.value = fetched
        }
    }

    fun clearGoogleSuggestions() {
        suggestJob?.cancel()
        _googleSuggestions.value = emptyList()
    }

    fun loadNews(language: NewsLanguage = settings.value.newsLanguage, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force &&
            _newsArticles.value.isNotEmpty() &&
            lastNewsLanguage == language &&
            (now - lastNewsLoadedAtMs) < NEWS_CACHE_TTL_MS
        ) {
            return
        }
        newsJob?.cancel()
        newsJob = viewModelScope.launch {
            _newsLoading.value = true
            _newsError.value = null
            val result = withContext(Dispatchers.IO) {
                runCatching { newsFeedClient.fetchNews(language, maxItems = 15) }
            }
            _newsLoading.value = false
            result.onSuccess { articles ->
                _newsArticles.value = articles
                lastNewsLanguage = language
                lastNewsLoadedAtMs = System.currentTimeMillis()
                if (articles.isEmpty()) {
                    _newsError.value = "No headlines available right now."
                }
            }.onFailure { err ->
                _newsError.value = "Couldn't load news (${err.message ?: "offline"})"
            }
        }
    }

    fun persistSessionNow() {
        val normalTabs = _browserTabs.value.filterNot { it.isIncognito }
        val tabsToSave = if (normalTabs.isEmpty()) listOf(BrowserTab()) else normalTabs
        val currentActive = _activeBrowserTabId.value
        val activeToSave = if (tabsToSave.any { it.id == currentActive }) currentActive else tabsToSave.first().id
        val encoded = TabStateCodec.encode(
            activeTabId = activeToSave,
            tabs = tabsToSave.map {
                PersistedTab(
                    id = it.id,
                    title = it.title,
                    url = it.url,
                    mainSiteUrl = it.mainSiteUrl,
                    mainSiteDomain = it.mainSiteDomain
                )
            }
        )
        sessionPrefs.edit().putString(KEY_SAVED_TABS, encoded).apply()
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun openExternalUrl(url: String) {
        _selectedTab.value = MainTab.BROWSER
        navigateActiveTab(url)
    }

    fun newBrowserTab(url: String = BrowserTab.HOME_URL, incognito: Boolean = false) {
        val defaultTitle = when {
            url != BrowserTab.HOME_URL -> url
            incognito -> "Incognito"
            else -> "Speed Dial"
        }
        val tab = BrowserTab(url = url, title = defaultTitle, isIncognito = incognito)
        _browserTabs.update { it + tab }
        _activeBrowserTabId.value = tab.id
        _selectedTab.value = MainTab.BROWSER
        if (!incognito) persistSessionNow()
        if (url != BrowserTab.HOME_URL) {
            _pendingNavCommand.tryEmit(tab.id to url)
        }
        if (incognito) {
            _uiMessages.tryEmit("Opened Incognito tab (history & form data not saved)")
        }
    }

    fun openIncognitoTab() = newBrowserTab(url = BrowserTab.HOME_URL, incognito = true)

    fun selectBrowserTab(id: String) {
        _activeBrowserTabId.value = id
        persistSessionNow()
    }

    fun closeBrowserTab(id: String) {
        val current = _browserTabs.value
        val closing = current.firstOrNull { it.id == id }
        if (closing != null && !closing.isIncognito && closing.url != BrowserTab.HOME_URL) {
            _lastClosedTab.value = closing
        }
        if (current.size <= 1) {
            val replacement = BrowserTab()
            _browserTabs.value = listOf(replacement)
            _activeBrowserTabId.value = replacement.id
            persistSessionNow()
            return
        }
        val remaining = current.filterNot { it.id == id }
        _browserTabs.value = remaining
        if (_activeBrowserTabId.value == id) {
            _activeBrowserTabId.value = remaining.last().id
        }
        persistSessionNow()
    }

    fun reopenLastClosedTab() {
        val closed = _lastClosedTab.value ?: return
        _lastClosedTab.value = null
        val restored = closed.copy(isLoading = false, progress = 0)
        _browserTabs.update { it + restored }
        _activeBrowserTabId.value = restored.id
        persistSessionNow()
        if (restored.url != BrowserTab.HOME_URL) {
            _pendingNavCommand.tryEmit(restored.id to restored.url)
        }
    }

    fun closeAllTabs() {
        val replacement = BrowserTab()
        _browserTabs.value = listOf(replacement)
        _activeBrowserTabId.value = replacement.id
        _lastClosedTab.value = null
        persistSessionNow()
        _uiMessages.tryEmit("All tabs closed")
    }

    fun closeAllIncognitoTabs() {
        val remaining = _browserTabs.value.filterNot { it.isIncognito }
        if (remaining.isEmpty()) {
            val replacement = BrowserTab()
            _browserTabs.value = listOf(replacement)
            _activeBrowserTabId.value = replacement.id
        } else {
            _browserTabs.value = remaining
            if (remaining.none { it.id == _activeBrowserTabId.value }) {
                _activeBrowserTabId.value = remaining.last().id
            }
        }
        persistSessionNow()
        _uiMessages.tryEmit("Closed all Incognito tabs")
    }

    fun navigateActiveTab(input: String) {
        val resolved = resolveUrlOrSearch(input, settings.value.searchEngine)
        val tabId = _activeBrowserTabId.value
        val base = RedirectGuard.baseDomain(resolved)
        _browserTabs.update { list ->
            list.map {
                if (it.id == tabId) {
                    it.copy(
                        url = resolved,
                        blockedAdsCount = 0,
                        mainSiteUrl = if (resolved.startsWith("http", true)) resolved else it.mainSiteUrl,
                        mainSiteDomain = base ?: it.mainSiteDomain
                    )
                } else it
            }
        }
        persistSessionNow()
        _pendingNavCommand.tryEmit(tabId to resolved)
    }

    fun updateBrowserTabMeta(
        tabId: String,
        url: String? = null,
        title: String? = null,
        isLoading: Boolean? = null,
        progress: Int? = null,
        resetBlockedCount: Boolean = false
    ) {
        var shouldRecord: Triple<String, String, String>? = null
        _browserTabs.update { list ->
            list.map { tab ->
                if (tab.id != tabId) tab
                else {
                    val effectiveUrl = url ?: tab.url
                    val effectiveTitle = title?.takeIf { it.isNotBlank() } ?: tab.title
                    val newDomain = RedirectGuard.baseDomain(effectiveUrl)
                    val isHttp = effectiveUrl.startsWith("http://", true) || effectiveUrl.startsWith("https://", true)

                    // Update mainSiteUrl when still on the same website (or if no main site pinned yet).
                    val pinDomain = tab.mainSiteDomain ?: if (isHttp) newDomain else null
                    val pinUrl = when {
                        !isHttp -> tab.mainSiteUrl
                        tab.mainSiteDomain == null -> effectiveUrl
                        newDomain != null && newDomain == tab.mainSiteDomain -> effectiveUrl
                        else -> tab.mainSiteUrl
                    }

                    // Record browsing history when page finishes loading in non-Incognito mode.
                    if (isLoading == false && isHttp && !tab.isIncognito && newDomain != null) {
                        shouldRecord = Triple(effectiveTitle.ifBlank { effectiveUrl }, effectiveUrl, newDomain)
                    }

                    tab.copy(
                        url = effectiveUrl,
                        title = effectiveTitle,
                        isLoading = isLoading ?: tab.isLoading,
                        progress = progress ?: tab.progress,
                        blockedAdsCount = if (resetBlockedCount) 0 else tab.blockedAdsCount,
                        mainSiteDomain = pinDomain,
                        mainSiteUrl = pinUrl
                    )
                }
            }
        }
        shouldRecord?.let { (hTitle, hUrl, hDomain) ->
            persistSessionNow()
            viewModelScope.launch {
                historyDao.recordVisit(title = hTitle, url = hUrl, domain = hDomain)
            }
        }
    }

    fun pinCurrentSiteAsMain(tabId: String) {
        _browserTabs.update { list ->
            list.map { tab ->
                if (tab.id != tabId) tab
                else {
                    val base = RedirectGuard.baseDomain(tab.url)
                    if (base != null) tab.copy(mainSiteDomain = base, mainSiteUrl = tab.url) else tab
                }
            }
        }
    }

    fun showToast(message: String) {
        _uiMessages.tryEmit(message)
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch { historyDao.deleteById(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyDao.deleteAll()
            _uiMessages.emit("Browsing history cleared")
        }
    }

    fun setRedirectGuardEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setRedirectGuardEnabled(enabled)
        _uiMessages.emit(if (enabled) "Redirect Guard enabled" else "Redirect Guard disabled")
    }

    private val _totalBlockedAds = MutableStateFlow(0)
    val totalBlockedAds: StateFlow<Int> = _totalBlockedAds.asStateFlow()

    fun incrementBlockedAds(tabId: String) {
        _totalBlockedAds.update { it + 1 }
        _browserTabs.update { list ->
            list.map { tab ->
                if (tab.id == tabId) tab.copy(blockedAdsCount = tab.blockedAdsCount + 1) else tab
            }
        }
    }

    fun goHome() {
        val tabId = _activeBrowserTabId.value
        _browserTabs.update { list ->
            list.map {
                if (it.id == tabId) {
                    it.copy(
                        url = BrowserTab.HOME_URL,
                        title = if (it.isIncognito) "Incognito" else "Speed Dial",
                        isLoading = false,
                        progress = 0,
                        blockedAdsCount = 0,
                        mainSiteUrl = null,
                        mainSiteDomain = null
                    )
                } else it
            }
        }
        persistSessionNow()
    }

    fun startBrowserLinkRefresh(item: DownloadWithSegments) {
        val pageUrl = item.task.pageUrl
        if (pageUrl.isNullOrBlank()) {
            _uiMessages.tryEmit("No source page saved for this download. Use 'Paste New Link' instead.")
            return
        }
        _refreshMode.value = RefreshModeState(
            taskId = item.task.id,
            fileName = item.task.fileName,
            pageUrl = pageUrl,
            downloadedPercent = item.progressPercent
        )
        _selectedTab.value = MainTab.BROWSER
        val newTab = BrowserTab(title = "Refresh: ${item.task.fileName}", url = pageUrl)
        _browserTabs.update { it + newTab }
        _activeBrowserTabId.value = newTab.id
        _pendingNavCommand.tryEmit(newTab.id to pageUrl)
    }

    fun cancelRefreshMode() {
        _refreshMode.value = null
    }

    fun onBrowserDownloadIntercepted(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long,
        pageUrl: String?
    ) {
        val cm = runCatching { CookieManager.getInstance() }.getOrNull()
        runCatching { cm?.flush() }
        val resolvedUrl = if (com.turbobrowser.downloader.engine.GoogleDriveResolver.isGoogleDriveUrl(url)) {
            com.turbobrowser.downloader.engine.GoogleDriveResolver.toDirectDownloadUrl(url)
        } else {
            url
        }
        val cookieParts = linkedSetOf<String>()
        listOfNotNull(
            url,
            resolvedUrl,
            pageUrl,
            if (com.turbobrowser.downloader.engine.GoogleDriveResolver.isGoogleDriveUrl(url)) "https://drive.google.com" else null,
            if (com.turbobrowser.downloader.engine.GoogleDriveResolver.isGoogleDriveUrl(url)) "https://drive.usercontent.google.com" else null
        ).forEach { cookieTarget ->
            runCatching { cm?.getCookie(cookieTarget) }
                ?.getOrNull()
                ?.split(';')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.let { cookieParts.addAll(it) }
        }
        val cookies = cookieParts.joinToString("; ").takeIf { it.isNotBlank() }

        val refresh = _refreshMode.value
        if (refresh != null) {
            // In UC Browser Link Refresh Mode: validate and bind this fresh link to the expired download!
            val targetTask = downloads.value.firstOrNull { it.task.id == refresh.taskId }?.task
            if (targetTask != null) {
                validateAndHandleRefresh(
                    task = targetTask,
                    newUrl = resolvedUrl,
                    referer = pageUrl ?: refresh.pageUrl,
                    cookies = cookies,
                    userAgent = userAgent,
                    fromBrowser = true
                )
                return
            }
        }

        val initialName = UrlProber.chooseBestFileName(
            existingName = UrlProber.guessFileName(resolvedUrl, contentDisposition, mimeType),
            probedName = UrlProber.guessFileName(url, contentDisposition, mimeType),
            mimeType = mimeType
        )
        val shouldResolve = UrlProber.isGenericFileName(initialName) || contentLength <= 0L
        val cleanPageUrl = pageUrl?.takeIf { it != BrowserTab.HOME_URL }
        _pendingDownload.value = PendingDownloadConfirmation(
            url = resolvedUrl,
            suggestedFileName = initialName,
            pageUrl = cleanPageUrl,
            mimeType = mimeType,
            contentLength = contentLength,
            userAgent = userAgent,
            cookies = cookies,
            isResolvingName = shouldResolve
        )

        if (shouldResolve) {
            viewModelScope.launch {
                val probe = withContext(Dispatchers.IO) {
                    runCatching {
                        UrlProber(sharedHttpClient).probe(
                            url = resolvedUrl,
                            userAgent = userAgent,
                            referer = cleanPageUrl,
                            cookies = cookies,
                            expectedMimeType = mimeType
                        )
                    }.getOrNull()
                }
                _pendingDownload.update { current ->
                    if (current == null || current.url != resolvedUrl) {
                        current
                    } else if (probe != null && !probe.isExpired) {
                        val bestName = UrlProber.chooseBestFileName(
                            existingName = current.suggestedFileName,
                            probedName = probe.fileName,
                            mimeType = probe.mimeType ?: current.mimeType
                        )
                        current.copy(
                            suggestedFileName = bestName,
                            mimeType = probe.mimeType ?: current.mimeType,
                            contentLength = if (probe.totalBytes > 0L) probe.totalBytes else current.contentLength,
                            isResolvingName = false
                        )
                    } else {
                        current.copy(isResolvingName = false)
                    }
                }
            }
        }
    }

    fun dismissPendingDownload() {
        _pendingDownload.value = null
    }

    fun confirmPendingDownload(fileName: String, connections: Int, sourcePageUrl: String?) {
        val pending = _pendingDownload.value ?: return
        _pendingDownload.value = null
        coordinator.enqueue(
            NewDownloadRequest(
                url = pending.url,
                fileName = fileName,
                pageUrl = sourcePageUrl ?: pending.pageUrl,
                mimeType = pending.mimeType,
                contentLength = pending.contentLength,
                userAgent = pending.userAgent,
                referer = sourcePageUrl ?: pending.pageUrl,
                cookies = pending.cookies,
                connections = connections
            )
        )
        _selectedTab.value = MainTab.DOWNLOADS
    }

    fun addManualDownload(
        url: String,
        fileName: String?,
        pageUrl: String?,
        connections: Int,
        referer: String?,
        cookies: String?
    ) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            _uiMessages.tryEmit("Enter a valid http:// or https:// URL")
            return
        }
        coordinator.enqueue(
            NewDownloadRequest(
                url = cleanUrl,
                fileName = fileName?.takeIf { it.isNotBlank() },
                pageUrl = pageUrl?.takeIf { it.isNotBlank() },
                referer = referer?.takeIf { it.isNotBlank() } ?: pageUrl?.takeIf { it.isNotBlank() },
                cookies = cookies?.takeIf { it.isNotBlank() },
                connections = connections
            )
        )
        _selectedTab.value = MainTab.DOWNLOADS
    }

    fun validateAndHandleRefresh(
        task: DownloadTaskEntity,
        newUrl: String,
        referer: String? = null,
        cookies: String? = null,
        userAgent: String? = null,
        fromBrowser: Boolean = false
    ) {
        viewModelScope.launch {
            _validatingRefresh.value = true
            val validation = coordinator.validateReplacementLink(
                taskId = task.id,
                newUrl = newUrl,
                referer = referer,
                cookies = cookies,
                userAgent = userAgent
            )
            _validatingRefresh.value = false

            if (
                validation is RefreshValidationResult.Compatible &&
                validation.exactMatch &&
                settings.value.autoResumeOnExactRefresh &&
                fromBrowser
            ) {
                coordinator.applyRefreshedLinkAndResume(
                    taskId = task.id,
                    newUrl = newUrl,
                    probe = validation.probe,
                    referer = referer,
                    cookies = cookies,
                    userAgent = userAgent,
                    restartFromZero = false
                )
                _refreshMode.value = null
                _selectedTab.value = MainTab.DOWNLOADS
                return@launch
            }

            _pendingRefreshDecision.value = PendingRefreshDecision(
                task = task,
                newUrl = newUrl,
                cookies = cookies,
                referer = referer,
                userAgent = userAgent,
                validation = validation
            )
        }
    }

    fun applyRefreshDecision(decision: PendingRefreshDecision, probe: ProbeResult, restartFromZero: Boolean) {
        _pendingRefreshDecision.value = null
        _refreshMode.value = null
        coordinator.applyRefreshedLinkAndResume(
            taskId = decision.task.id,
            newUrl = decision.newUrl,
            probe = probe,
            referer = decision.referer,
            cookies = decision.cookies,
            userAgent = decision.userAgent,
            restartFromZero = restartFromZero
        )
        _selectedTab.value = MainTab.DOWNLOADS
    }

    fun dismissRefreshDecision() {
        _pendingRefreshDecision.value = null
    }

    fun toggleBookmark(title: String, url: String) {
        if (url == BrowserTab.HOME_URL || url.isBlank()) return
        viewModelScope.launch {
            val existing = bookmarkDao.findByUrl(url)
            if (existing != null) {
                bookmarkDao.deleteById(existing.id)
                _uiMessages.emit("Bookmark removed")
            } else {
                bookmarkDao.insert(BookmarkEntity(title = title.ifBlank { url }, url = url))
                _uiMessages.emit("Bookmarked $title")
            }
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { bookmarkDao.deleteById(id) }
    }

    fun exportToPublicDownloads(task: DownloadTaskEntity) {
        viewModelScope.launch {
            val ok = coordinator.exportToPublicDownloads(task)
            if (!ok) {
                _uiMessages.emit("Failed to export ${task.fileName}")
            }
        }
    }

    // Speed Dial CRUD
    fun addSpeedDial(title: String, rawUrl: String, colorHex: Long) {
        val cleanUrl = normalizeShortcutUrl(rawUrl) ?: run {
            _uiMessages.tryEmit("Enter a valid website URL")
            return
        }
        val cleanTitle = title.trim().ifBlank {
            cleanUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/')
        }
        viewModelScope.launch {
            val nextOrder = (speedDialItems.value.maxOfOrNull { it.sortOrder } ?: -1) + 1
            speedDialDao.insert(
                SpeedDialEntity(
                    title = cleanTitle.take(40),
                    url = cleanUrl,
                    colorHex = colorHex,
                    sortOrder = nextOrder
                )
            )
            _uiMessages.emit("Added $cleanTitle to Speed Dial")
        }
    }

    fun updateSpeedDial(item: SpeedDialEntity, title: String, rawUrl: String, colorHex: Long) {
        val cleanUrl = normalizeShortcutUrl(rawUrl) ?: run {
            _uiMessages.tryEmit("Enter a valid website URL")
            return
        }
        val cleanTitle = title.trim().ifBlank {
            cleanUrl.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/')
        }
        viewModelScope.launch {
            speedDialDao.update(
                item.copy(
                    title = cleanTitle.take(40),
                    url = cleanUrl,
                    colorHex = colorHex
                )
            )
            _uiMessages.emit("Updated $cleanTitle")
        }
    }

    fun deleteSpeedDial(id: Long) {
        viewModelScope.launch {
            speedDialDao.deleteById(id)
        }
    }

    fun moveSpeedDial(itemId: Long, delta: Int) {
        viewModelScope.launch {
            val sorted = speedDialItems.value.sortedWith(compareBy({ it.sortOrder }, { it.id })).toMutableList()
            val idx = sorted.indexOfFirst { it.id == itemId }
            if (idx < 0) return@launch
            val targetIdx = (idx + delta).coerceIn(0, sorted.lastIndex)
            if (idx == targetIdx) return@launch
            val moved = sorted.removeAt(idx)
            sorted.add(targetIdx, moved)
            sorted.forEachIndexed { index, entity ->
                speedDialDao.update(entity.copy(sortOrder = index))
            }
        }
    }

    fun resetSpeedDialDefaults() {
        viewModelScope.launch {
            speedDialDao.replaceAll(DefaultSpeedDial.items())
            _uiMessages.emit("Speed Dial reset to defaults")
        }
    }

    // Settings mutations
    fun setDefaultConnections(value: Int) = viewModelScope.launch { settingsRepo.setDefaultConnections(value) }
    fun setMaxConcurrentDownloads(value: Int) = viewModelScope.launch { settingsRepo.setMaxConcurrentDownloads(value) }
    fun setDynamicWorkStealing(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDynamicWorkStealing(enabled) }
    fun setMaxRetries(value: Int) = viewModelScope.launch { settingsRepo.setMaxRetries(value) }
    fun setWifiOnly(enabled: Boolean) = viewModelScope.launch { settingsRepo.setWifiOnly(enabled) }
    fun setDesktopUserAgent(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDesktopUserAgent(enabled) }
    fun addDesktopModeDomain(domain: String) = viewModelScope.launch {
        val cleaned = com.turbobrowser.downloader.browser.DesktopModePolicy.normalizeDomain(domain)
        if (cleaned == null) {
            _uiMessages.emit("Enter a valid domain like drive.google.com")
            return@launch
        }
        settingsRepo.addDesktopModeDomain(cleaned)
        _uiMessages.emit("Desktop mode saved for $cleaned")
    }
    fun removeDesktopModeDomain(domain: String) = viewModelScope.launch {
        settingsRepo.removeDesktopModeDomain(domain)
        _uiMessages.emit("Removed Desktop mode for $domain")
    }
    fun toggleDesktopModeForUrl(url: String) = viewModelScope.launch {
        val host = com.turbobrowser.downloader.browser.DesktopModePolicy.normalizeDomain(url) ?: return@launch
        val enabled = settingsRepo.toggleDesktopModeDomain(host)
        if (!enabled && settings.value.desktopUserAgent) {
            _uiMessages.emit("Removed $host rule (All Sites Desktop Mode is still ON)")
        } else {
            _uiMessages.emit(
                if (enabled) "Desktop mode ON for $host"
                else "Mobile mode ON for $host"
            )
        }
    }
    fun setSearchEngine(engine: SearchEngine) = viewModelScope.launch { settingsRepo.setSearchEngine(engine) }
    fun setAutoResumeOnExactRefresh(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoResumeOnExactRefresh(enabled) }
    fun setPromptRefreshOnExpire(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setPromptRefreshOnExpire(enabled)
        _uiMessages.emit(
            if (enabled) "Source site redirect popup enabled"
            else "Source site redirect popup disabled"
        )
    }
    fun setAdBlockEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setAdBlockEnabled(enabled)
        _uiMessages.emit(if (enabled) "Ad Block enabled" else "Ad Block disabled")
    }
    fun setNightMode(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setNightMode(enabled)
    }
    fun setAutoSaveToPublicDownloads(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setAutoSaveToPublicDownloads(enabled)
        _uiMessages.emit(if (enabled) "Auto-save enabled" else "Auto-save disabled")
    }
    fun setDownloadFolder(uri: String?, label: String) = viewModelScope.launch {
        settingsRepo.setDownloadFolder(uri, label)
        _uiMessages.emit("Download folder set to $label")
    }
    fun deleteSearchHistoryEntry(id: Long) = viewModelScope.launch {
        searchHistoryDao.deleteById(id)
    }
    fun clearSearchHistory() = viewModelScope.launch {
        searchHistoryDao.deleteAll()
        _uiMessages.emit("Search history cleared")
    }
    fun addCustomBlockedDomain(domain: String) = viewModelScope.launch {
        settingsRepo.addCustomBlockedDomain(domain)
        _uiMessages.emit("Added custom block rule")
    }
    fun removeCustomBlockedDomain(domain: String) = viewModelScope.launch {
        settingsRepo.removeCustomBlockedDomain(domain)
    }
    fun setNewsEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setNewsEnabled(enabled)
        if (enabled && _newsArticles.value.isEmpty()) {
            loadNews()
        }
        _uiMessages.emit(if (enabled) "Latest News enabled" else "Latest News hidden")
    }
    fun setNewsLanguage(language: NewsLanguage) = viewModelScope.launch {
        settingsRepo.setNewsLanguage(language)
        _newsArticles.value = emptyList()
        loadNews(language, force = true)
        _uiMessages.emit("News language: ${language.label}")
    }
    fun setAdMobConfig(
        enabled: Boolean,
        useTestAds: Boolean,
        format: StartupAdFormat,
        adUnitId: String
    ) = viewModelScope.launch {
        val trimmedUnitId = adUnitId.trim()
        settingsRepo.setAdMobConfig(enabled, useTestAds, format, trimmedUnitId)
        val msg = when {
            !useTestAds && !AdMobConfig.isValidUnitId(trimmedUnitId) ->
                "Saved (enter a valid AdMob Unit ID or enable Test Ads)"
            useTestAds -> "AdMob settings saved (Test Ads active)"
            else -> "AdMob settings saved (${format.label})"
        }
        _uiMessages.emit(msg)
    }

    fun previewAdMob(
        enabled: Boolean,
        useTestAds: Boolean,
        format: StartupAdFormat,
        adUnitId: String
    ) = viewModelScope.launch {
        val trimmedUnitId = adUnitId.trim()
        settingsRepo.setAdMobConfig(enabled, useTestAds, format, trimmedUnitId)
        if (!useTestAds && !AdMobConfig.isValidUnitId(trimmedUnitId)) {
            _uiMessages.emit("Enable Google Test Ads or enter a valid AdMob Unit ID first")
            return@launch
        }
        val resolvedUnitId = AdMobConfig.resolveUnitId(trimmedUnitId, format, useTestAds)
        _startupAdRequest.value = StartupAdRequest(
            format = format,
            adUnitId = resolvedUnitId,
            isPreview = true
        )
    }

    companion object {
        private const val KEY_SAVED_TABS = "saved_tabs_v1"
        private const val NEWS_CACHE_TTL_MS = 15 * 60 * 1000L

        fun looksLikeDirectUrl(raw: String): Boolean {
            val input = raw.trim()
            if (input.isEmpty() || input.contains(' ')) return false
            return input.startsWith("http://", true) ||
                input.startsWith("https://", true) ||
                input.contains('.') ||
                input.startsWith("localhost", true)
        }

        fun normalizeShortcutUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.contains(' ')) return null
            val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
            return withScheme.takeIf { it.contains('.') || it.startsWith("http://localhost", true) }
        }

        fun resolveUrlOrSearch(raw: String, engine: SearchEngine): String {
            val input = raw.trim()
            if (input.isEmpty()) return BrowserTab.HOME_URL
            if (input.startsWith("http://", true) || input.startsWith("https://", true)) return input
            if (input.startsWith("about:", true)) return input
            return if (looksLikeDirectUrl(input)) {
                "https://$input"
            } else {
                val encoded = URLEncoder.encode(input, "UTF-8")
                engine.searchUrlTemplate.format(encoded)
            }
        }
    }
}
