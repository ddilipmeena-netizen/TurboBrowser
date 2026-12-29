package com.turbobrowser.downloader

import com.turbobrowser.downloader.browser.DesktopModePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopModePolicyTest {

    @Test
    fun normalizesUrlsAndDomainsProperly() {
        assertEquals("drive.google.com", DesktopModePolicy.normalizeDomain("https://drive.google.com/drive/folders/abc123"))
        assertEquals("youtube.com", DesktopModePolicy.normalizeDomain("https://www.youtube.com/watch?v=123"))
        assertEquals("example.com", DesktopModePolicy.normalizeDomain("  www.Example.COM/path  "))
        assertNull(DesktopModePolicy.normalizeDomain(""))
        assertNull(DesktopModePolicy.normalizeDomain("not a domain"))
    }

    @Test
    fun subdomainRuleDoesNotAffectSiblingSites() {
        val rules = setOf("drive.google.com")
        assertTrue(DesktopModePolicy.isDesktopEnabled("https://drive.google.com/drive/my-drive", false, rules))
        assertTrue(DesktopModePolicy.isDesktopEnabled("https://drive.google.com/drive/folders/xyz", false, rules))
        assertFalse(DesktopModePolicy.isDesktopEnabled("https://www.google.com/search?q=test", false, rules))
        assertFalse(DesktopModePolicy.isDesktopEnabled("https://docs.google.com/document/d/1", false, rules))
    }

    @Test
    fun parentDomainRuleCoversSubdomainsAndGlobalOverridesAll() {
        val rules = setOf("google.com")
        assertTrue(DesktopModePolicy.isDesktopEnabled("https://drive.google.com/drive/my-drive", false, rules))
        assertTrue(DesktopModePolicy.isDesktopEnabled("https://docs.google.com/spreadsheets/d/1", false, rules))
        assertFalse(DesktopModePolicy.isDesktopEnabled("https://github.com/", false, rules))
        assertTrue(DesktopModePolicy.isDesktopEnabled("https://github.com/", globalDesktop = true, emptySet()))
    }
}
