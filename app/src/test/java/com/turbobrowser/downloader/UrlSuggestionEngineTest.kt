package com.turbobrowser.downloader

import com.turbobrowser.downloader.browser.SuggestionKind
import com.turbobrowser.downloader.browser.UrlSuggestionEngine
import com.turbobrowser.downloader.data.model.BookmarkEntity
import com.turbobrowser.downloader.data.model.HistoryEntity
import com.turbobrowser.downloader.data.model.SearchHistoryEntity
import com.turbobrowser.downloader.data.model.SpeedDialEntity
import com.turbobrowser.downloader.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlSuggestionEngineTest {

    private val searches = listOf(
        SearchHistoryEntity(id = 1, query = "bollywood movies 2026"),
        SearchHistoryEntity(id = 2, query = "ubuntu iso download")
    )
    private val history = listOf(
        HistoryEntity(id = 10, title = "Desiremovies", url = "https://1desiremovies.beer/", domain = "1desiremovies.beer"),
        HistoryEntity(id = 11, title = "Ubuntu Releases", url = "https://releases.ubuntu.com/", domain = "releases.ubuntu.com")
    )
    private val bookmarks = listOf(
        BookmarkEntity(id = 20, title = "GitHub TurboBrowser", url = "https://github.com/ddilipmeena-netizen/TurboBrowser")
    )
    private val speedDial = listOf(
        SpeedDialEntity(id = 30, title = "Google", url = "https://www.google.com", colorHex = 0xFF4285F4L)
    )

    @Test
    fun `empty query mixes recent search history and browsing history`() {
        val list = UrlSuggestionEngine.buildSuggestions(
            rawQuery = "",
            searchHistory = searches,
            browsingHistory = history,
            bookmarks = bookmarks,
            speedDial = speedDial,
            searchEngineName = "Google"
        )
        assertTrue(list.any { it.kind == SuggestionKind.SEARCH_HISTORY })
        assertTrue(list.any { it.kind == SuggestionKind.BROWSING_HISTORY })
        assertEquals(SuggestionKind.SEARCH_HISTORY, list.first().kind)
    }

    @Test
    fun `typing keyword ranks search history, browsing history, and direct search action`() {
        val list = UrlSuggestionEngine.buildSuggestions(
            rawQuery = "ubuntu",
            searchHistory = searches,
            browsingHistory = history,
            bookmarks = bookmarks,
            speedDial = speedDial,
            searchEngineName = "Google"
        )
        assertEquals(SuggestionKind.WEB_SEARCH, list.first().kind)
        assertTrue(list.any { it.kind == SuggestionKind.SEARCH_HISTORY && it.primaryText == "ubuntu iso download" })
        assertTrue(list.any { it.kind == SuggestionKind.BROWSING_HISTORY && it.primaryText == "Ubuntu Releases" })
    }

    @Test
    fun `typing domain produces direct URL suggestion at top`() {
        val list = UrlSuggestionEngine.buildSuggestions(
            rawQuery = "github.com",
            searchHistory = searches,
            browsingHistory = history,
            bookmarks = bookmarks,
            speedDial = speedDial,
            searchEngineName = "Google"
        )
        assertEquals(SuggestionKind.DIRECT_URL, list.first().kind)
        assertEquals("https://github.com", list.first().targetInput)
        assertTrue(list.any { it.kind == SuggestionKind.BOOKMARK })
    }

    @Test
    fun `looksLikeDirectUrl distinguishes queries from URLs`() {
        assertTrue(MainViewModel.looksLikeDirectUrl("1desiremovies.beer"))
        assertTrue(MainViewModel.looksLikeDirectUrl("https://google.com"))
        assertFalse(MainViewModel.looksLikeDirectUrl("latest movies 2026"))
        assertFalse(MainViewModel.looksLikeDirectUrl(""))
    }
}
