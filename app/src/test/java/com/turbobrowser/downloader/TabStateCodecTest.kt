package com.turbobrowser.downloader

import com.turbobrowser.downloader.browser.PersistedTab
import com.turbobrowser.downloader.browser.TabStateCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TabStateCodecTest {

    @Test
    fun roundTripsTabsWithUnicodeAndQueryParams() {
        val tabs = listOf(
            PersistedTab(
                id = "tab-1",
                title = "ताज़ा ख़बर & Updates\tSpecial",
                url = "https://news.google.com/search?q=hindi+news&hl=hi",
                mainSiteUrl = "https://news.google.com/",
                mainSiteDomain = "news.google.com"
            ),
            PersistedTab(
                id = "tab-2",
                title = "Speed Dial",
                url = "about:turbo-home",
                mainSiteUrl = null,
                mainSiteDomain = null
            )
        )

        val encoded = TabStateCodec.encode(activeTabId = "tab-2", tabs = tabs)
        val decoded = TabStateCodec.decode(encoded)

        assertNotNull(decoded)
        assertEquals("tab-2", decoded!!.activeTabId)
        assertEquals(2, decoded.tabs.size)
        assertEquals(tabs[0], decoded.tabs[0])
        assertEquals(tabs[1], decoded.tabs[1])
    }

    @Test
    fun decodeFallsBackWhenActiveTabMissingOrMalformed() {
        assertNull(TabStateCodec.decode(null))
        assertNull(TabStateCodec.decode(""))
        assertNull(TabStateCodec.decode("only-header"))

        val tabs = listOf(
            PersistedTab("t1", "Home", "https://example.com", null, null)
        )
        val encoded = TabStateCodec.encode("deleted-id", tabs)
        val decoded = TabStateCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals("t1", decoded!!.activeTabId)
    }
}
