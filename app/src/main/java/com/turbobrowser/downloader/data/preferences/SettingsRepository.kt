package com.turbobrowser.downloader.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val autoResumeOnExactRefresh: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_CONNECTIONS = intPreferencesKey("default_connections")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        val DYNAMIC_STEALING = booleanPreferencesKey("dynamic_work_stealing")
        val MAX_RETRIES = intPreferencesKey("max_retries")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val DESKTOP_UA = booleanPreferencesKey("desktop_user_agent")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val AUTO_RESUME_REFRESH = booleanPreferencesKey("auto_resume_on_refresh")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val engineName = prefs[Keys.SEARCH_ENGINE] ?: SearchEngine.GOOGLE.name
        val engine = runCatching { SearchEngine.valueOf(engineName) }.getOrDefault(SearchEngine.GOOGLE)
        AppSettings(
            defaultConnections = (prefs[Keys.DEFAULT_CONNECTIONS] ?: 16).coerceIn(1, 32),
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 3).coerceIn(1, 6),
            dynamicWorkStealing = prefs[Keys.DYNAMIC_STEALING] ?: true,
            maxRetries = (prefs[Keys.MAX_RETRIES] ?: 5).coerceIn(0, 10),
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            desktopUserAgent = prefs[Keys.DESKTOP_UA] ?: false,
            searchEngine = engine,
            autoResumeOnExactRefresh = prefs[Keys.AUTO_RESUME_REFRESH] ?: true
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

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.dataStore.edit { it[Keys.SEARCH_ENGINE] = engine.name }
    }

    suspend fun setAutoResumeOnExactRefresh(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_RESUME_REFRESH] = enabled }
    }
}
