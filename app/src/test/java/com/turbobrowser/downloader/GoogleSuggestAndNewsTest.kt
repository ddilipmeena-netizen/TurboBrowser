package com.turbobrowser.downloader

import com.turbobrowser.downloader.browser.GoogleSuggestClient
import com.turbobrowser.downloader.browser.NewsFeedClient
import com.turbobrowser.downloader.browser.NewsLanguage
import com.turbobrowser.downloader.browser.SuggestionKind
import com.turbobrowser.downloader.browser.UrlSuggestionEngine
import com.turbobrowser.downloader.data.model.BookmarkEntity
import com.turbobrowser.downloader.data.model.HistoryEntity
import com.turbobrowser.downloader.data.model.SearchHistoryEntity
import com.turbobrowser.downloader.data.model.SpeedDialEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSuggestAndNewsTest {

    @Test
    fun parseGoogleSuggestStandardAndEscaped() {
        val json = """["turbo",["turbo browser","turbo \"fast\" download","turbo\\speed","हिंदी समाचार"],[],{"google:suggestsubtypes":[[512]]}]"""
        val results = GoogleSuggestClient.parseResponse(json, maxResults = 6)
        assertEquals(
            listOf(
                "turbo browser",
                "turbo \"fast\" download",
                "turbo\\speed",
                "हिंदी समाचार"
            ),
            results
        )
    }

    @Test
    fun parseGoogleSuggestUnicodeEscapesAndLimit() {
        val json = """["hi",["\u0928\u092e\u0938\u094d\u0924\u0947","hindi news","history","hills"]]"""
        val results = GoogleSuggestClient.parseResponse(json, maxResults = 2)
        assertEquals(listOf("नमस्ते", "hindi news"), results)
    }

    @Test
    fun parseGoogleSuggestMalformedOrEmptyReturnsEmpty() {
        assertTrue(GoogleSuggestClient.parseResponse("").isEmpty())
        assertTrue(GoogleSuggestClient.parseResponse("not json").isEmpty())
        assertTrue(GoogleSuggestClient.parseResponse("""["only one element"]""").isEmpty())
        assertTrue(GoogleSuggestClient.parseResponse("""["q",[]]""").isEmpty())
    }

    @Test
    fun parseRssEnglishAndHindiStripsSourceAndDecodesEntities() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel>
              <item>
                <title>India&#39;s Tech &amp; Space Update - The Hindu</title>
                <link>https://news.google.com/rss/articles/abc123</link>
                <pubDate>Tue, 29 Dec 2026 07:10:00 GMT</pubDate>
                <source url="https://www.thehindu.com">The Hindu</source>
              </item>
              <item>
                <title><![CDATA[ताज़ा ख़बर: मौसम अपडेट - दैनिक भास्कर]]></title>
                <link>https://news.google.com/rss/articles/def456</link>
                <pubDate>Tue, 29 Dec 2026 06:45:00 GMT</pubDate>
                <source url="https://www.bhaskar.com">दैनिक भास्कर</source>
              </item>
              <item>
                <title>Duplicate Link Should Be Skipped - Source</title>
                <link>https://news.google.com/rss/articles/abc123</link>
              </item>
              <item>
                <title>Unsafe Link</title>
                <link>javascript:alert(1)</link>
              </item>
            </channel></rss>
        """.trimIndent()

        val articles = NewsFeedClient.parseRss(xml, maxItems = 10)
        assertEquals(2, articles.size)

        assertEquals("India's Tech & Space Update", articles[0].title)
        assertEquals("The Hindu", articles[0].source)
        assertEquals("29 Dec, 07:10", articles[0].publishedAt)

        assertEquals("ताज़ा ख़बर: मौसम अपडेट", articles[1].title)
        assertEquals("दैनिक भास्कर", articles[1].source)
        assertEquals("29 Dec, 06:45", articles[1].publishedAt)
    }

    @Test
    fun newsLanguageFeedsUseIndiaLocales() {
        assertTrue(NewsLanguage.ENGLISH.rssUrl.contains("hl=en-IN"))
        assertTrue(NewsLanguage.HINDI.rssUrl.contains("hl=hi"))
    }

    @Test
    fun urlSuggestionEngineMixesGoogleSuggestAndDedupesSearchHistory() {
        val searchHistory = listOf(
            SearchHistoryEntity(id = 1L, query = "android studio")
        )
        val history = listOf(
            HistoryEntity(
                id = 2L,
                title = "Android Developers",
                url = "https://developer.android.com/",
                domain = "developer.android.com"
            )
        )
        val bookmarks = emptyList<BookmarkEntity>()
        val speedDial = emptyList<SpeedDialEntity>()

        val suggestions = UrlSuggestionEngine.buildSuggestions(
            rawQuery = "android",
            searchHistory = searchHistory,
            browsingHistory = history,
            bookmarks = bookmarks,
            speedDial = speedDial,
            searchEngineName = "Google",
            googleSuggestions = listOf("android", "android studio", "android 16 release", "android emulator")
        )

        // Direct web search action stays first
        assertEquals(SuggestionKind.WEB_SEARCH, suggestions.first().kind)
        // Exact match search history stays, duplicate from Google Suggest is deduped
        val studioMatches = suggestions.filter { it.primaryText.equals("android studio", ignoreCase = true) }
        assertEquals(1, studioMatches.size)
        assertEquals(SuggestionKind.SEARCH_HISTORY, studioMatches.first().kind)

        // Unique Google Suggest entries appear mixed with browsing history
        assertTrue(suggestions.any { it.kind == SuggestionKind.GOOGLE_SUGGEST && it.primaryText == "android 16 release" })
        assertTrue(suggestions.any { it.kind == SuggestionKind.BROWSING_HISTORY && it.primaryText == "Android Developers" })
        // Exact echo of typed query is excluded from GOOGLE_SUGGEST
        assertFalse(suggestions.any { it.kind == SuggestionKind.GOOGLE_SUGGEST && it.primaryText.equals("android", ignoreCase = true) })
    }
}
