package com.turbobrowser.downloader

import com.turbobrowser.downloader.data.model.DownloadTaskEntity
import com.turbobrowser.downloader.engine.LinkExpirationDetector
import com.turbobrowser.downloader.engine.ProbeResult
import com.turbobrowser.downloader.engine.RefreshValidationResult
import com.turbobrowser.downloader.engine.RefreshValidator
import com.turbobrowser.downloader.engine.UrlProber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkExpirationAndRefreshTest {

    private fun sampleTask(totalBytes: Long = 5_000_000L, eTag: String? = "\"abc123\"") = DownloadTaskEntity(
        id = 1L,
        fileName = "movie.mp4",
        downloadUrl = "https://cdn.example.com/v1/movie.mp4?expires=1000",
        pageUrl = "https://example.com/download-page",
        filePath = "/tmp/movie.mp4",
        mimeType = "video/mp4",
        totalBytes = totalBytes,
        downloadedBytes = 2_000_000L,
        supportsRanges = true,
        eTag = eTag
    )

    @Test
    fun `detects HTTP 401 403 410 as expired`() {
        for (code in listOf(401, 403, 410, 451)) {
            val v = LinkExpirationDetector.evaluate(code, "video/mp4", "video/mp4", true)
            assertTrue("Expected $code to be treated as expired", v.isExpired)
            assertEquals(code, v.httpCode)
        }
    }

    @Test
    fun `detects HTML error page returned for binary download as expired`() {
        val v = LinkExpirationDetector.evaluate(200, "text/html; charset=utf-8", "video/mp4", true)
        assertTrue(v.isExpired)
    }

    @Test
    fun `does not flag normal 206 binary response as expired`() {
        val v = LinkExpirationDetector.evaluate(206, "application/octet-stream", "video/mp4", true)
        assertFalse(v.isExpired)
    }

    @Test
    fun `validator confirms compatible replacement link with matching size and ETag`() {
        val probe = ProbeResult(
            finalUrl = "https://cdn2.example.com/v2/movie.mp4?expires=9999",
            fileName = "movie.mp4",
            mimeType = "video/mp4",
            totalBytes = 5_000_000L,
            supportsRanges = true,
            eTag = "\"abc123\"",
            lastModified = null,
            httpCode = 206
        )
        val result = RefreshValidator.validate(sampleTask(), probe)
        assertTrue(result is RefreshValidationResult.Compatible)
        assertTrue((result as RefreshValidationResult.Compatible).exactMatch)
    }

    @Test
    fun `validator flags size mismatch so partial file is not corrupted`() {
        val probe = ProbeResult(
            finalUrl = "https://cdn2.example.com/v2/other.mp4",
            fileName = "other.mp4",
            mimeType = "video/mp4",
            totalBytes = 7_500_000L,
            supportsRanges = true,
            eTag = "\"xyz\"",
            lastModified = null,
            httpCode = 206
        )
        val result = RefreshValidator.validate(sampleTask(), probe)
        assertTrue(result is RefreshValidationResult.Mismatch)
    }

    @Test
    fun `validator reports missing range support on new link`() {
        val probe = ProbeResult(
            finalUrl = "https://cdn2.example.com/no-range/movie.mp4",
            fileName = "movie.mp4",
            mimeType = "video/mp4",
            totalBytes = 5_000_000L,
            supportsRanges = false,
            eTag = "\"abc123\"",
            lastModified = null,
            httpCode = 200
        )
        val result = RefreshValidator.validate(sampleTask(), probe)
        assertTrue(result is RefreshValidationResult.NoRangeSupport)
    }

    @Test
    fun `parses Content-Range and RFC5987 filename accurately`() {
        assertEquals(1234567L, UrlProber.parseTotalFromContentRange("bytes 0-0/1234567"))
        assertEquals(
            "My Video File.mp4",
            UrlProber.guessFileName(
                url = "https://cdn.example.com/dl?id=9",
                contentDisposition = "attachment; filename*=UTF-8''My%20Video%20File.mp4",
                mimeType = "video/mp4"
            )
        )
    }
}
