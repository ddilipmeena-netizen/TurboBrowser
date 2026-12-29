package com.turbobrowser.downloader.ui

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.turbobrowser.downloader.TurboBrowserApp
import com.turbobrowser.downloader.data.model.BookmarkEntity
import com.turbobrowser.downloader.data.model.DownloadTaskEntity
import com.turbobrowser.downloader.data.model.DownloadWithSegments
import com.turbobrowser.downloader.data.preferences.AppSettings
import com.turbobrowser.downloader.data.preferences.SearchEngine
import com.turbobrowser.downloader.engine.CoordinatorEvent
import com.turbobrowser.downloader.engine.NewDownloadRequest
import com.turbobrowser.downloader.engine.ProbeResult
import com.turbobrowser.downloader.engine.RefreshValidationResult
import com.turbobrowser.downloader.engine.UrlProber
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.util.UUID

enum class MainTab { BROWSER, DOWNLOADS, SETTINGS }

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Speed Dial",
    val url: String = HOME_URL,
    val isLoading: Boolean = false,
    val progress: Int = 0
) {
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
    val cookies: String?
)

data class PendingRefreshDecision(
    val task: DownloadTaskEntity,
    val newUrl: String,
    val cookies: String?,
    val referer: String?,
    val userAgent: String?,
    val validation: RefreshValidationResult
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TurboBrowserApp
    val coordinator = app.coordinator
    private val settingsRepo = app.settingsRepository
    private val bookmarkDao = app.database.bookmarkDao()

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

    private val _selectedTab = MutableStateFlow(MainTab.BROWSER)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _browserTabs = MutableStateFlow(listOf(BrowserTab()))
    val browserTabs: StateFlow<List<BrowserTab>> = _browserTabs.asStateFlow()

    private val _activeBrowserTabId = MutableStateFlow(_browserTabs.value.first().id)
    val activeBrowserTabId: StateFlow<String> = _activeBrowserTabId.asStateFlow()

    private val _pendingNavCommand = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 8)
    val pendingNavCommand: SharedFlow<Pair<String, String>> = _pendingNavCommand.asSharedFlow()

    private val _refreshMode = MutableStateFlow<RefreshModeState?>(null)
    val refreshMode: StateFlow<RefreshModeState?> = _refreshMode.asStateFlow()

    private val _pendingDownload = MutableStateFlow<PendingDownloadConfirmation?>(null)
    val pendingDownload: StateFlow<PendingDownloadConfirmation?> = _pendingDownload.asStateFlow()

    private val _pendingRefreshDecision = MutableStateFlow<PendingRefreshDecision?>(null)
    val pendingRefreshDecision: StateFlow<PendingRefreshDecision?> = _pendingRefreshDecision.asStateFlow()

    private val _validatingRefresh = MutableStateFlow(false)
    val validatingRefresh: StateFlow<Boolean> = _validatingRefresh.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

    init {
        viewModelScope.launch {
            coordinator.events.collect { event ->
                when (event) {
                    is CoordinatorEvent.Toast -> _uiMessages.emit(event.message)
                    is CoordinatorEvent.DownloadCompleted -> _uiMessages.emit("Completed: ${event.fileName}")
                    is CoordinatorEvent.DownloadExpired -> _uiMessages.emit("Link expired: ${event.fileName}")
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun openExternalUrl(url: String) {
        _selectedTab.value = MainTab.BROWSER
        navigateActiveTab(url)
    }

    fun newBrowserTab(url: String = BrowserTab.HOME_URL) {
        val tab = BrowserTab(url = url, title = if (url == BrowserTab.HOME_URL) "Speed Dial" else url)
        _browserTabs.update { it + tab }
        _activeBrowserTabId.value = tab.id
        if (url != BrowserTab.HOME_URL) {
            _pendingNavCommand.tryEmit(tab.id to url)
        }
    }

    fun selectBrowserTab(id: String) {
        _activeBrowserTabId.value = id
    }

    fun closeBrowserTab(id: String) {
        val current = _browserTabs.value
        if (current.size <= 1) {
            val replacement = BrowserTab()
            _browserTabs.value = listOf(replacement)
            _activeBrowserTabId.value = replacement.id
            return
        }
        val remaining = current.filterNot { it.id == id }
        _browserTabs.value = remaining
        if (_activeBrowserTabId.value == id) {
            _activeBrowserTabId.value = remaining.last().id
        }
    }

    fun navigateActiveTab(input: String) {
        val resolved = resolveUrlOrSearch(input, settings.value.searchEngine)
        val tabId = _activeBrowserTabId.value
        _browserTabs.update { list ->
            list.map { if (it.id == tabId) it.copy(url = resolved) else it }
        }
        _pendingNavCommand.tryEmit(tabId to resolved)
    }

    fun updateBrowserTabMeta(tabId: String, url: String? = null, title: String? = null, isLoading: Boolean? = null, progress: Int? = null) {
        _browserTabs.update { list ->
            list.map { tab ->
                if (tab.id != tabId) tab
                else tab.copy(
                    url = url ?: tab.url,
                    title = title?.takeIf { it.isNotBlank() } ?: tab.title,
                    isLoading = isLoading ?: tab.isLoading,
                    progress = progress ?: tab.progress
                )
            }
        }
    }

    fun goHome() {
        val tabId = _activeBrowserTabId.value
        _browserTabs.update { list ->
            list.map { if (it.id == tabId) it.copy(url = BrowserTab.HOME_URL, title = "Speed Dial", isLoading = false, progress = 0) else it }
        }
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
        val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        val refresh = _refreshMode.value
        if (refresh != null) {
            // In UC Browser Link Refresh Mode: validate and bind this fresh link to the expired download!
            val targetTask = downloads.value.firstOrNull { it.task.id == refresh.taskId }?.task
            if (targetTask != null) {
                validateAndHandleRefresh(
                    task = targetTask,
                    newUrl = url,
                    referer = pageUrl ?: refresh.pageUrl,
                    cookies = cookies,
                    userAgent = userAgent,
                    fromBrowser = true
                )
                return
            }
        }

        val fileName = UrlProber.guessFileName(url, contentDisposition, mimeType)
        _pendingDownload.value = PendingDownloadConfirmation(
            url = url,
            suggestedFileName = fileName,
            pageUrl = pageUrl?.takeIf { it != BrowserTab.HOME_URL },
            mimeType = mimeType,
            contentLength = contentLength,
            userAgent = userAgent,
            cookies = cookies
        )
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

    // Settings mutations
    fun setDefaultConnections(value: Int) = viewModelScope.launch { settingsRepo.setDefaultConnections(value) }
    fun setMaxConcurrentDownloads(value: Int) = viewModelScope.launch { settingsRepo.setMaxConcurrentDownloads(value) }
    fun setDynamicWorkStealing(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDynamicWorkStealing(enabled) }
    fun setMaxRetries(value: Int) = viewModelScope.launch { settingsRepo.setMaxRetries(value) }
    fun setWifiOnly(enabled: Boolean) = viewModelScope.launch { settingsRepo.setWifiOnly(enabled) }
    fun setDesktopUserAgent(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDesktopUserAgent(enabled) }
    fun setSearchEngine(engine: SearchEngine) = viewModelScope.launch { settingsRepo.setSearchEngine(engine) }
    fun setAutoResumeOnExactRefresh(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoResumeOnExactRefresh(enabled) }

    companion object {
        fun resolveUrlOrSearch(raw: String, engine: SearchEngine): String {
            val input = raw.trim()
            if (input.isEmpty()) return BrowserTab.HOME_URL
            if (input.startsWith("http://", true) || input.startsWith("https://", true)) return input
            if (input.startsWith("about:", true)) return input
            val looksLikeUrl = !input.contains(' ') && (input.contains('.') || input.startsWith("localhost"))
            return if (looksLikeUrl) {
                "https://$input"
            } else {
                val encoded = URLEncoder.encode(input, "UTF-8")
                engine.searchUrlTemplate.format(encoded)
            }
        }
    }
}
