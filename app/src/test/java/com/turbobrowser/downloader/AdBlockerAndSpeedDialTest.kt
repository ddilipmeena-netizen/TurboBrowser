package com.turbobrowser.downloader

import com.turbobrowser.downloader.browser.AdBlocker
import com.turbobrowser.downloader.data.model.DefaultSpeedDial
import com.turbobrowser.downloader.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockerAndSpeedDialTest {

    @Test
    fun `blocks known ad network domains and subdomains`() {
        assertTrue(AdBlocker.shouldBlock("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(AdBlocker.shouldBlock("https://securepubads.g.doubleclick.net/gampad/ads"))
        assertTrue(AdBlocker.shouldBlock("https://ads.popads.net/pop.js"))
        assertTrue(AdBlocker.shouldBlock("https://www.google-analytics.com/analytics.js"))
    }

    @Test
    fun `blocks custom user domains and subdomains`() {
        val custom = setOf("annoyingads.example")
        assertTrue(AdBlocker.shouldBlock("https://cdn.annoyingads.example/banner.js", isMainFrame = false, customBlockedDomains = custom))
        assertTrue(AdBlocker.shouldBlock("https://annoyingads.example/redirect", isMainFrame = true, customBlockedDomains = custom))
    }

    @Test
    fun `blocks sub-resource ad path markers without blocking normal pages`() {
        assertTrue(AdBlocker.shouldBlock("https://news.example.com/static/adsbygoogle.js", isMainFrame = false))
        assertFalse(AdBlocker.shouldBlock("https://news.example.com/article/adsbygoogle.js", isMainFrame = true))
        assertFalse(AdBlocker.shouldBlock("https://github.com/ddilipmeena-netizen/TurboBrowser", isMainFrame = true))
        assertFalse(AdBlocker.shouldBlock("https://releases.ubuntu.com/24.04/ubuntu.iso", isMainFrame = false))
    }

    @Test
    fun `ignores non-http schemes safely`() {
        assertFalse(AdBlocker.shouldBlock("about:turbo-home"))
        assertFalse(AdBlocker.shouldBlock("data:text/html,<h1>Hi</h1>"))
        assertFalse(AdBlocker.shouldBlock(""))
    }

    @Test
    fun `normalizes speed dial URLs properly`() {
        assertEquals("https://youtube.com", MainViewModel.normalizeShortcutUrl("youtube.com"))
        assertEquals("http://example.org/files", MainViewModel.normalizeShortcutUrl("  http://example.org/files  "))
        assertEquals("https://github.com", MainViewModel.normalizeShortcutUrl("https://github.com"))
        assertNull(MainViewModel.normalizeShortcutUrl(""))
        assertNull(MainViewModel.normalizeShortcutUrl("not a url"))
    }

    @Test
    fun `default speed dial items are valid and uniquely ordered`() {
        val defaults = DefaultSpeedDial.items()
        assertTrue(defaults.isNotEmpty())
        val orders = defaults.map { it.sortOrder }
        assertEquals(orders.distinct().size, orders.size)
        defaults.forEach { item ->
            assertTrue(item.title.isNotBlank())
            assertTrue(item.url.startsWith("https://"))
        }
    }
}
