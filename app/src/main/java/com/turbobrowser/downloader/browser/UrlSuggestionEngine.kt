package com.turbobrowser.downloader.browser

import com.turbobrowser.downloader.data.model.BookmarkEntity
import com.turbobrowser.downloader.data.model.HistoryEntity
import com.turbobrowser.downloader.data.model.SearchHistoryEntity
import com.turbobrowser.downloader.data.model.SpeedDialEntity

enum class SuggestionKind {
    SEARCH_HISTORY,
    GOOGLE_SUGGEST,
    BROWSING_HISTORY,
    BOOKMARK,
    SPEED_DIAL,
    DIRECT_URL,
    WEB_SEARCH
}

data class UrlSuggestion(
    val id: String,
    val kind: SuggestionKind,
    val primaryText: String,
    val secondaryText: String? = null,
    val targetInput: String,
    val insertText: String,
    val deletableSearchId: Long? = null,
    val deletableHistoryId: Long? = null,
    val colorHex: Long? = null
)

/**
 * Builds a mixed, ranked list of omnibox suggestions from:
 * - Search history
 * - Live Google Search autocomplete suggestions
 * - Browsing history
 * - Bookmarks
 * - Speed Dial shortcuts
 * - Direct URL / web search action
 */
object UrlSuggestionEngine {

    fun buildSuggestions(
        rawQuery: String,
        searchHistory: List<SearchHistoryEntity>,
        browsingHistory: List<HistoryEntity>,
        bookmarks: List<BookmarkEntity>,
        speedDial: List<SpeedDialEntity>,
        searchEngineName: String,
        googleSuggestions: List<String> = emptyList(),
        maxResults: Int = 12
    ): List<UrlSuggestion> {
        val query = rawQuery.trim()
        val q = query.lowercase()
        val results = ArrayList<UrlSuggestion>(maxResults + 2)
        val seenKeys = HashSet<String>()

        fun addUnique(key: String, item: UrlSuggestion): Boolean {
            if (results.size >= maxResults) return false
            if (!seenKeys.add(key.lowercase())) return false
            results.add(item)
            return true
        }

        if (q.isEmpty()) {
            // Mix latest search queries + recent browsing history
            val maxSearch = 4
            val maxHist = 5
            var sIdx = 0
            var hIdx = 0
            while (results.size < maxResults && (sIdx < minOf(maxSearch, searchHistory.size) || hIdx < minOf(maxHist, browsingHistory.size))) {
                if (sIdx < minOf(maxSearch, searchHistory.size)) {
                    val s = searchHistory[sIdx++]
                    addUnique(
                        "q:${s.query}",
                        UrlSuggestion(
                            id = "sh_${s.id}",
                            kind = SuggestionKind.SEARCH_HISTORY,
                            primaryText = s.query,
                            secondaryText = "Search history",
                            targetInput = s.query,
                            insertText = s.query,
                            deletableSearchId = s.id
                        )
                    )
                }
                if (hIdx < minOf(maxHist, browsingHistory.size)) {
                    val h = browsingHistory[hIdx++]
                    addUnique(
                        "u:${h.url}",
                        UrlSuggestion(
                            id = "bh_${h.id}",
                            kind = SuggestionKind.BROWSING_HISTORY,
                            primaryText = h.title.ifBlank { h.domain },
                            secondaryText = h.url,
                            targetInput = h.url,
                            insertText = h.url,
                            deletableHistoryId = h.id
                        )
                    )
                }
            }
            return results
        }

        // 1. Direct Go-to URL / Web Search suggestion at top
        val looksLikeUrl = !query.contains(' ') && (query.contains('.') || query.startsWith("http://", true) || query.startsWith("https://", true) || query.startsWith("localhost", true))
        if (looksLikeUrl) {
            val normalizedUrl = if (query.startsWith("http://", true) || query.startsWith("https://", true)) query else "https://$query"
            addUnique(
                "action:$normalizedUrl",
                UrlSuggestion(
                    id = "act_url",
                    kind = SuggestionKind.DIRECT_URL,
                    primaryText = normalizedUrl,
                    secondaryText = "Open website",
                    targetInput = normalizedUrl,
                    insertText = normalizedUrl
                )
            )
        } else {
            addUnique(
                "action:search:$q",
                UrlSuggestion(
                    id = "act_search",
                    kind = SuggestionKind.WEB_SEARCH,
                    primaryText = query,
                    secondaryText = "Search $searchEngineName",
                    targetInput = query,
                    insertText = query
                )
            )
        }

        // 2. Prefix-ranked matches across Search History, Browsing History, Bookmarks, Speed Dial, and Google Suggest
        val ranked = mutableListOf<Pair<Int, UrlSuggestion>>()

        searchHistory.forEach { s ->
            val low = s.query.lowercase()
            val score = when {
                low == q -> 100
                low.startsWith(q) -> 85
                low.contains(q) -> 60
                else -> 0
            }
            if (score > 0) {
                ranked.add(
                    score to UrlSuggestion(
                        id = "sh_${s.id}",
                        kind = SuggestionKind.SEARCH_HISTORY,
                        primaryText = s.query,
                        secondaryText = "Search history",
                        targetInput = s.query,
                        insertText = s.query,
                        deletableSearchId = s.id
                    )
                )
            }
        }

        browsingHistory.forEach { h ->
            val lowTitle = h.title.lowercase()
            val lowUrl = h.url.lowercase()
            val lowDomain = h.domain.lowercase()
            val score = when {
                lowDomain.startsWith(q) -> 90
                lowTitle.startsWith(q) -> 82
                lowUrl.contains(q) || lowTitle.contains(q) || lowDomain.contains(q) -> 62
                else -> 0
            }
            if (score > 0) {
                ranked.add(
                    score to UrlSuggestion(
                        id = "bh_${h.id}",
                        kind = SuggestionKind.BROWSING_HISTORY,
                        primaryText = h.title.ifBlank { h.domain },
                        secondaryText = h.url,
                        targetInput = h.url,
                        insertText = h.url,
                        deletableHistoryId = h.id
                    )
                )
            }
        }

        bookmarks.forEach { b ->
            val lowTitle = b.title.lowercase()
            val lowUrl = b.url.lowercase()
            val score = when {
                lowTitle.startsWith(q) -> 88
                lowUrl.contains(q) || lowTitle.contains(q) -> 65
                else -> 0
            }
            if (score > 0) {
                ranked.add(
                    score to UrlSuggestion(
                        id = "bm_${b.id}",
                        kind = SuggestionKind.BOOKMARK,
                        primaryText = b.title.ifBlank { b.url },
                        secondaryText = b.url,
                        targetInput = b.url,
                        insertText = b.url
                    )
                )
            }
        }

        speedDial.forEach { sd ->
            val lowTitle = sd.title.lowercase()
            val lowUrl = sd.url.lowercase()
            val score = when {
                lowTitle.startsWith(q) -> 89
                lowUrl.contains(q) || lowTitle.contains(q) -> 64
                else -> 0
            }
            if (score > 0) {
                ranked.add(
                    score to UrlSuggestion(
                        id = "sd_${sd.id}",
                        kind = SuggestionKind.SPEED_DIAL,
                        primaryText = sd.title,
                        secondaryText = sd.url,
                        targetInput = sd.url,
                        insertText = sd.url,
                        colorHex = sd.colorHex
                    )
                )
            }
        }

        // Google Search live autocomplete suggestions
        googleSuggestions.forEachIndexed { idx, text ->
            val trimmed = text.trim()
            if (trimmed.isNotEmpty() && trimmed.lowercase() != q) {
                val score = (80 - idx * 2).coerceAtLeast(50)
                ranked.add(
                    score to UrlSuggestion(
                        id = "gs_${idx}_${trimmed.hashCode()}",
                        kind = SuggestionKind.GOOGLE_SUGGEST,
                        primaryText = trimmed,
                        secondaryText = "Google suggestion",
                        targetInput = trimmed,
                        insertText = trimmed
                    )
                )
            }
        }

        ranked.sortedByDescending { it.first }.forEach { (_, suggestion) ->
            val key = when (suggestion.kind) {
                SuggestionKind.SEARCH_HISTORY, SuggestionKind.GOOGLE_SUGGEST -> "q:${suggestion.primaryText}"
                else -> "u:${suggestion.targetInput}"
            }
            addUnique(key, suggestion)
        }

        return results
    }
}
