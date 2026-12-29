package com.turbobrowser.downloader

import com.turbobrowser.downloader.browser.RedirectGuard
import com.turbobrowser.downloader.ui.BrowserTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedirectGuardTest {

    @Test
    fun `extracts base domains and treats subdomains as same site`() {
        assertEquals("1desiremovies.beer", RedirectGuard.baseDomain("https://1desiremovies.beer/movies"))
        assertEquals("1desiremovies.beer", RedirectGuard.baseDomain("https://cdn.1desiremovies.beer/static/app.js"))
        assertTrue(
            RedirectGuard.isSameSite(
                "https://1desiremovies.beer/post/123",
                "https://www.1desiremovies.beer/page/2"
            )
        )
        assertFalse(
            RedirectGuard.isSameSite(
                "https://1desiremovies.beer/post/123",
                "https://random-ad-redirect.xyz/go?id=9"
            )
        )
        assertEquals("example.co.in", RedirectGuard.baseDomain("https://sub.example.co.in/home"))
    }

    @Test
    fun `blocks known ad redirect domains and custom blocked domains`() {
        val d1 = RedirectGuard.evaluateNavigation(
            currentUrl = "https://1desiremovies.beer/movie",
            targetUrl = "https://popads.net/pop",
            isHttpRedirect = false,
            adBlockEnabled = true,
            redirectGuardEnabled = true,
            customBlockedDomains = emptySet()
        )
        assertTrue(d1.shouldBlock)

        val d2 = RedirectGuard.evaluateNavigation(
            currentUrl = "https://1desiremovies.beer/movie",
            targetUrl = "https://new-popup-trap.top/click",
            isHttpRedirect = true,
            adBlockEnabled = true,
            redirectGuardEnabled = true,
            customBlockedDomains = setOf("new-popup-trap.top")
        )
        assertTrue(d2.shouldBlock)
    }

    @Test
    fun `blocks suspicious cross-site clickid and popunder redirects`() {
        val d = RedirectGuard.evaluateNavigation(
            currentUrl = "https://1desiremovies.beer/movie",
            targetUrl = "https://some-fresh-tracker.com/click.php?clickid=abc123&zoneid=99",
            isHttpRedirect = false,
            adBlockEnabled = true,
            redirectGuardEnabled = true,
            customBlockedDomains = emptySet()
        )
        assertTrue(d.shouldBlock)
    }

    @Test
    fun `allows normal same-site navigation and clean external links`() {
        val sameSite = RedirectGuard.evaluateNavigation(
            currentUrl = "https://1desiremovies.beer/",
            targetUrl = "https://1desiremovies.beer/movie/page-2",
            isHttpRedirect = false,
            adBlockEnabled = true,
            redirectGuardEnabled = true,
            customBlockedDomains = emptySet()
        )
        assertFalse(sameSite.shouldBlock)

        val externalClean = RedirectGuard.evaluateNavigation(
            currentUrl = "https://1desiremovies.beer/movie",
            targetUrl = "https://drive.google.com/file/d/abc123/view",
            isHttpRedirect = false,
            adBlockEnabled = true,
            redirectGuardEnabled = true,
            customBlockedDomains = emptySet()
        )
        assertFalse(externalClean.shouldBlock)
    }

    @Test
    fun `detects when tab has left its pinned main site`() {
        val onMain = BrowserTab(
            url = "https://1desiremovies.beer/movie/1",
            mainSiteUrl = "https://1desiremovies.beer/movie/1",
            mainSiteDomain = "1desiremovies.beer"
        )
        assertFalse(onMain.isAwayFromMainSite)

        val redirectedAway = onMain.copy(url = "https://other-redirect-hop.xyz/step2")
        assertTrue(redirectedAway.isAwayFromMainSite)
    }
}
