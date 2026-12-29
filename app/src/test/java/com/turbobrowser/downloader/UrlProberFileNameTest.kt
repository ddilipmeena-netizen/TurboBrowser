package com.turbobrowser.downloader

import com.turbobrowser.downloader.engine.UrlProber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlProberFileNameTest {

    @Test
    fun extractsRfc5987AndStandardContentDispositionNames() {
        val rfcWithLang = "attachment; filename*=utf-8'en'Avengers%202026%201080p.mkv"
        assertEquals(
            "Avengers 2026 1080p.mkv",
            UrlProber.guessFileName("https://drive.usercontent.google.com/download?id=abc", rfcWithLang, "video/x-matroska")
        )

        val encodedStandard = "attachment; filename=\"My%20File%20Name.mp4\""
        assertEquals(
            "My File Name.mp4",
            UrlProber.guessFileName("https://cdn.example.com/download?token=xyz", encodedStandard, "video/mp4")
        )

        val unquoted = "attachment; filename=archive_v2.zip"
        assertEquals(
            "archive_v2.zip",
            UrlProber.guessFileName("https://cdn.example.com/download", unquoted, "application/zip")
        )
    }

    @Test
    fun extractsRealNameFromResponseContentDispositionAndQueryParams() {
        val signedS3 = "https://bucket.example.com/download?X-Amz-Signature=123&response-content-disposition=attachment%3B%20filename%3D%22Report_2026.pdf%22"
        assertEquals(
            "Report_2026.pdf",
            UrlProber.guessFileName(signedS3, null, "application/pdf")
        )

        val fileQuery = "https://cdn.example.com/get?id=55&file=Episode_01.mp4"
        assertEquals(
            "Episode_01.mp4",
            UrlProber.guessFileName(fileQuery, null, "video/mp4")
        )
    }

    @Test
    fun detectsGenericDownloadPlaceholdersAndChoosesBestName() {
        assertTrue(UrlProber.isGenericFileName("download"))
        assertTrue(UrlProber.isGenericFileName("download.bin"))
        assertTrue(UrlProber.isGenericFileName("download_1735480000.mp4"))
        assertTrue(UrlProber.isGenericFileName("uc"))
        assertFalse(UrlProber.isGenericFileName("Movie.2026.1080p.mkv"))

        // Upgrade generic task name with real probed name
        assertEquals(
            "Movie.2026.1080p.mkv",
            UrlProber.chooseBestFileName("download", "Movie.2026.1080p.mkv", "video/x-matroska")
        )
        // Never overwrite a real name with generic "download"
        assertEquals(
            "Movie.2026.1080p.mkv",
            UrlProber.chooseBestFileName("Movie.2026.1080p.mkv", "download", "video/x-matroska")
        )
        // Append extension if missing and MIME type is known
        assertEquals(
            "HolidayVideo.mp4",
            UrlProber.chooseBestFileName("download", "HolidayVideo", "video/mp4")
        )
    }
}
