package com.turbobrowser.downloader

import com.turbobrowser.downloader.browser.RedirectGuard
import com.turbobrowser.downloader.engine.GoogleDriveResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleDriveResolverTest {

    @Test
    fun `extracts file id from all Google Drive URL formats`() {
        assertEquals(
            "1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345",
            GoogleDriveResolver.extractFileId("https://drive.google.com/file/d/1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345/view?usp=sharing")
        )
        assertEquals(
            "1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345",
            GoogleDriveResolver.extractFileId("https://drive.google.com/open?id=1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345")
        )
        assertEquals(
            "1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345",
            GoogleDriveResolver.extractFileId("https://drive.usercontent.google.com/download?id=1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345&export=download")
        )
        assertNull(GoogleDriveResolver.extractFileId("https://example.com/file/123"))
    }

    @Test
    fun `converts share URLs to direct usercontent download URLs`() {
        val direct = GoogleDriveResolver.toDirectDownloadUrl(
            "https://drive.google.com/file/d/1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345/view?usp=drive_link"
        )
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345&export=download&confirm=t",
            direct
        )
        // Non-Drive URL stays unchanged
        assertEquals("https://example.com/movie.mp4", GoogleDriveResolver.toDirectDownloadUrl("https://example.com/movie.mp4"))
    }

    @Test
    fun `parses modern Google Drive virus scan confirmation form`() {
        val html = """
            <html><body>
              <form id="download-form" action="https://drive.usercontent.google.com/download" method="get">
                <input type="hidden" name="id" value="1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345">
                <input type="hidden" name="export" value="download">
                <input type="hidden" name="confirm" value="t">
                <input type="hidden" name="uuid" value="abcd-1234-efgh">
              </form>
            </body></html>
        """.trimIndent()
        val parsed = GoogleDriveResolver.parseConfirmationUrl(
            html,
            "https://drive.google.com/uc?id=1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345&export=download"
        )
        assertNotNull(parsed)
        assertTrue(parsed!!.startsWith("https://drive.usercontent.google.com/download?"))
        assertTrue(parsed.contains("id=1aBcDeFgHiJkLmNoPqRsTuVwXyZ012345"))
        assertTrue(parsed.contains("confirm=t"))
        assertTrue(parsed.contains("uuid=abcd-1234-efgh"))
    }

    @Test
    fun `RedirectGuard trusts Google Drive and parses intent fallback URL`() {
        assertTrue(RedirectGuard.isTrustedDownloadHost("https://drive.google.com/file/d/123456789012/view"))
        assertTrue(RedirectGuard.isTrustedDownloadHost("https://drive.usercontent.google.com/download?id=123"))

        val decision = RedirectGuard.evaluateNavigation(
            currentUrl = "https://1desiremovies.beer/movie",
            targetUrl = "https://drive.usercontent.google.com/download?id=123&export=download&confirm=t",
            isHttpRedirect = true,
            adBlockEnabled = true,
            redirectGuardEnabled = true,
            customBlockedDomains = emptySet()
        )
        assertFalse("Must never block Google Drive download redirects", decision.shouldBlock)

        val fallback = RedirectGuard.parseIntentFallbackUrl(
            "intent://example.com/dl#Intent;scheme=https;S.browser_fallback_url=https%3A%2F%2Fdrive.google.com%2Ffile%2Fd%2Fabc1234567890%2Fview;end"
        )
        assertEquals("https://drive.google.com/file/d/abc1234567890/view", fallback)
    }
}
