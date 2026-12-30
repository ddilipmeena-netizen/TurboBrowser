package com.turbobrowser.downloader.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.turbobrowser.downloader.ads.AdMobConfig
import com.turbobrowser.downloader.ads.StartupAdFormat
import com.turbobrowser.downloader.browser.DesktopModePolicy
import com.turbobrowser.downloader.browser.NewsLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "turbo_settings")

enum class SearchEngine(val displayName: String, val searchUrlTemplate: String) {
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "https://www.bing.com/search?q=%s")
}

data class AppSettings(
    val defaultConnections: Int = 16,
    val maxConcurrentDownloads: Int = 3,
    val dynamicWorkStealing: Boolean = true,
    val maxRetries: Int = 5,
    val wifiOnly: Boolean = false,
    val desktopUserAgent: Boolean = false,
    val desktopModeDomains: Set<String> = emptySet(),
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val autoResumeOnExactRefresh: Boolean = true,
    val promptRefreshOnExpire: Boolean = true,
    val adBlockEnabled: Boolean = true,
    val customBlockedDomains: Set<String> = emptySet(),
    val redirectGuardEnabled: Boolean = true,
    val nightMode: Boolean = false,
    val autoSaveToPublicDownloads: Boolean = true,
    val downloadFolderUri: String? = null,
    val downloadFolderLabel: String = "Downloads/TurboBrowser",
    val newsEnabled: Boolean = true,
    val newsLanguage: NewsLanguage = NewsLanguage.ENGLISH,
    val startupAdEnabled: Boolean = false,
    val adMobUseTestAds: Boolean = true,
    val adMobFormat: StartupAdFormat = StartupAdFormat.INTERSTITIAL,
    val adMobAdUnitId: String = AdMobConfig.DEFAULT_LIVE_AD_UNIT_ID,
    val adSenseClientId: String = "",
    val adSenseSlotId: String = "",
    val startupAdPageUrl: String = ""
) {
    val resolvedAdMobUnitId: String
        get() = AdMobConfig.resolveUnitId(adMobAdUnitId, adMobFormat, adMobUseTestAds)

    val hasStartupAdConfig: Boolean
        get() = adMobUseTestAds || AdMobConfig.isValidUnitId(adMobAdUnitId)
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_CONNECTIONS = intPreferencesKey("default_connections")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        val DYNAMIC_STEALING = booleanPreferencesKey("dynamic_work_stealing")
        val MAX_RETRIES = intPreferencesKey("max_retries")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val DESKTOP_UA = booleanPreferencesKey("desktop_user_agent")
        val DESKTOP_MODE_DOMAINS = stringSetPreferencesKey("desktop_mode_domains")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val AUTO_RESUME_REFRESH = booleanPreferencesKey("auto_resume_on_refresh")
        val PROMPT_REFRESH_ON_EXPIRE = booleanPreferencesKey("prompt_refresh_on_expire")
        val AD_BLOCK_ENABLED = booleanPreferencesKey("ad_block_enabled")
        val CUSTOM_BLOCKED_DOMAINS = stringSetPreferencesKey("custom_blocked_domains")
        val REDIRECT_GUARD_ENABLED = booleanPreferencesKey("redirect_guard_enabled")
        val NIGHT_MODE = booleanPreferencesKey("night_mode")
        val AUTO_SAVE_PUBLIC = booleanPreferencesKey("auto_save_public_downloads")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val DOWNLOAD_FOLDER_LABEL = stringPreferencesKey("download_folder_label")
        val NEWS_ENABLED = booleanPreferencesKey("news_enabled")
        val NEWS_LANGUAGE = stringPreferencesKey("news_language")
        val STARTUP_AD_ENABLED = booleanPreferencesKey("startup_ad_enabled")
        val ADMOB_USE_TEST_ADS = booleanPreferencesKey("admob_use_test_ads")
        val ADMOB_FORMAT = stringPreferencesKey("admob_format")
        val ADMOB_AD_UNIT_ID = stringPreferencesKey("admob_ad_unit_id")
        val ADSENSE_CLIENT_ID = stringPreferencesKey("adsense_client_id")
        val ADSENSE_SLOT_ID = stringPreferencesKey("adsense_slot_id")
        val STARTUP_AD_PAGE_URL = stringPreferencesKey("startup_ad_page_url")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val engineName = prefs[Keys.SEARCH_ENGINE] ?: SearchEngine.GOOGLE.name
        val engine = runCatching { SearchEngine.valueOf(engineName) }.getOrDefault(SearchEngine.GOOGLE)
        val langName = prefs[Keys.NEWS_LANGUAGE] ?: NewsLanguage.ENGLISH.name
        val newsLang = runCatching { NewsLanguage.valueOf(langName) }.getOrDefault(NewsLanguage.ENGLISH)
        val adFormat = StartupAdFormat.fromStored(prefs[Keys.ADMOB_FORMAT])
        AppSettings(
            defaultConnections = (prefs[Keys.DEFAULT_CONNECTIONS] ?: 16).coerceIn(1, 32),
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 3).coerceIn(1, 6),
            dynamicWorkStealing = prefs[Keys.DYNAMIC_STEALING] ?: true,
            maxRetries = (prefs[Keys.MAX_RETRIES] ?: 5).coerceIn(0, 10),
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            desktopUserAgent = prefs[Keys.DESKTOP_UA] ?: false,
            desktopModeDomains = prefs[Keys.DESKTOP_MODE_DOMAINS] ?: emptySet(),
            searchEngine = engine,
            autoResumeOnExactRefresh = prefs[Keys.AUTO_RESUME_REFRESH] ?: true,
            promptRefreshOnExpire = prefs[Keys.PROMPT_REFRESH_ON_EXPIRE] ?: true,
            adBlockEnabled = prefs[Keys.AD_BLOCK_ENABLED] ?: true,
            customBlockedDomains = prefs[Keys.CUSTOM_BLOCKED_DOMAINS] ?: emptySet(),
            redirectGuardEnabled = prefs[Keys.REDIRECT_GUARD_ENABLED] ?: true,
            nightMode = prefs[Keys.NIGHT_MODE] ?: false,
            autoSaveToPublicDownloads = prefs[Keys.AUTO_SAVE_PUBLIC] ?: true,
            downloadFolderUri = prefs[Keys.DOWNLOAD_FOLDER_URI]?.takeIf { it.isNotBlank() },
            downloadFolderLabel = prefs[Keys.DOWNLOAD_FOLDER_LABEL]?.takeIf { it.isNotBlank() } ?: "Downloads/TurboBrowser",
            newsEnabled = prefs[Keys.NEWS_ENABLED] ?: true,
            newsLanguage = newsLang,
            startupAdEnabled = prefs[Keys.STARTUP_AD_ENABLED] ?: false,
            adMobUseTestAds = prefs[Keys.ADMOB_USE_TEST_ADS] ?: true,
            adMobFormat = adFormat,
            adMobAdUnitId = prefs[Keys.ADMOB_AD_UNIT_ID]?.takeIf { it.isNotBlank() }
                ?: AdMobConfig.DEFAULT_LIVE_AD_UNIT_ID,
            adSenseClientId = prefs[Keys.ADSENSE_CLIENT_ID].orEmpty(),
            adSenseSlotId = prefs[Keys.ADSENSE_SLOT_ID].orEmpty(),
            startupAdPageUrl = prefs[Keys.STARTUP_AD_PAGE_URL].orEmpty()
        )
    }

    suspend fun getCurrent(): AppSettings = settingsFlow.first()

    suspend fun setDefaultConnections(value: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_CONNECTIONS] = value.coerceIn(1, 32) }
    }

    suspend fun setMaxConcurrentDownloads(value: Int) {
        context.dataStore.edit { it[Keys.MAX_CONCURRENT] = value.coerceIn(1, 6) }
    }

    suspend fun setDynamicWorkStealing(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_STEALING] = enabled }
    }

    suspend fun setMaxRetries(value: Int) {
        context.dataStore.edit { it[Keys.MAX_RETRIES] = value.coerceIn(0, 10) }
    }

    suspend fun setWifiOnly(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setDesktopUserAgent(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DESKTOP_UA] = enabled }
    }

    suspend fun addDesktopModeDomain(domain: String) {
        val cleaned = DesktopModePolicy.normalizeDomain(domain) ?: return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.DESKTOP_MODE_DOMAINS] ?: emptySet()
            prefs[Keys.DESKTOP_MODE_DOMAINS] = current + cleaned
        }
    }

    suspend fun removeDesktopModeDomain(domain: String) {
        val cleaned = DesktopModePolicy.normalizeDomain(domain) ?: domain.trim().lowercase()
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.DESKTOP_MODE_DOMAINS] ?: emptySet()
            prefs[Keys.DESKTOP_MODE_DOMAINS] = current - cleaned
        }
    }

    suspend fun toggleDesktopModeDomain(urlOrDomain: String): Boolean {
        val cleaned = DesktopModePolicy.normalizeDomain(urlOrDomain) ?: return false
        var nowEnabled = false
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.DESKTOP_MODE_DOMAINS] ?: emptySet()
            if (cleaned in current) {
                prefs[Keys.DESKTOP_MODE_DOMAINS] = current - cleaned
                nowEnabled = false
            } else {
                prefs[Keys.DESKTOP_MODE_DOMAINS] = current + cleaned
                nowEnabled = true
            }
        }
        return nowEnabled
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.dataStore.edit { it[Keys.SEARCH_ENGINE] = engine.name }
    }

    suspend fun setAutoResumeOnExactRefresh(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_RESUME_REFRESH] = enabled }
    }

    suspend fun setPromptRefreshOnExpire(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PROMPT_REFRESH_ON_EXPIRE] = enabled }
    }

    suspend fun setAdBlockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AD_BLOCK_ENABLED] = enabled }
    }

    suspend fun setRedirectGuardEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDIRECT_GUARD_ENABLED] = enabled }
    }

    suspend fun setNightMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NIGHT_MODE] = enabled }
    }

    suspend fun setAutoSaveToPublicDownloads(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SAVE_PUBLIC] = enabled }
    }

    suspend fun setDownloadFolder(uri: String?, label: String) {
        context.dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.DOWNLOAD_FOLDER_URI)
            } else {
                prefs[Keys.DOWNLOAD_FOLDER_URI] = uri
            }
            prefs[Keys.DOWNLOAD_FOLDER_LABEL] = label.ifBlank { "Downloads/TurboBrowser" }
        }
    }

    suspend fun setNewsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NEWS_ENABLED] = enabled }
    }

    suspend fun setNewsLanguage(language: NewsLanguage) {
        context.dataStore.edit { it[Keys.NEWS_LANGUAGE] = language.name }
    }

    suspend fun setAdMobConfig(
        enabled: Boolean,
        useTestAds: Boolean,
        format: StartupAdFormat,
        adUnitId: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STARTUP_AD_ENABLED] = enabled
            prefs[Keys.ADMOB_USE_TEST_ADS] = useTestAds
            prefs[Keys.ADMOB_FORMAT] = format.name
            prefs[Keys.ADMOB_AD_UNIT_ID] = adUnitId.trim()
        }
    }

    suspend fun setStartupAdConfig(
        enabled: Boolean,
        clientId: String,
        slotId: String,
        pageUrl: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STARTUP_AD_ENABLED] = enabled
            prefs[Keys.ADSENSE_CLIENT_ID] = clientId.trim()
            prefs[Keys.ADSENSE_SLOT_ID] = slotId.trim()
            prefs[Keys.STARTUP_AD_PAGE_URL] = pageUrl.trim()
        }
    }

    suspend fun addCustomBlockedDomain(domain: String) {
        val cleaned = normalizeDomain(domain) ?: return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_BLOCKED_DOMAINS] ?: emptySet()
            prefs[Keys.CUSTOM_BLOCKED_DOMAINS] = current + cleaned
        }
    }

    suspend fun removeCustomBlockedDomain(domain: String) {
        val cleaned = domain.trim().lowercase()
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_BLOCKED_DOMAINS] ?: emptySet()
            prefs[Keys.CUSTOM_BLOCKED_DOMAINS] = current - cleaned
        }
    }

    private fun normalizeDomain(raw: String): String? {
        val trimmed = raw.trim().lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .removePrefix("www.")
            .trim('.')
        return trimmed.takeIf { it.contains('.') && !it.contains(' ') }
    }
}

