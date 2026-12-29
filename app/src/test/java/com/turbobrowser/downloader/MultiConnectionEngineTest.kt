package com.turbobrowser.downloader

import com.turbobrowser.downloader.data.model.DownloadSegmentEntity
import com.turbobrowser.downloader.data.model.DownloadTaskEntity
import com.turbobrowser.downloader.data.model.SegmentStatus
import com.turbobrowser.downloader.engine.EngineConfig
import com.turbobrowser.downloader.engine.EngineResult
import com.turbobrowser.downloader.engine.HttpClientProvider
import com.turbobrowser.downloader.engine.MultiConnectionEngine
import com.turbobrowser.downloader.engine.RefreshValidationResult
import com.turbobrowser.downloader.engine.RefreshValidator
import com.turbobrowser.downloader.engine.SegmentPersistence
import com.turbobrowser.downloader.engine.UrlProber
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Random
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class MultiConnectionEngineTest {

    private lateinit var server: MockWebServer
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        tempDir = Files.createTempDirectory("turbo_dl_test").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempDir.deleteRecursively()
    }

    private class InMemoryPersistence(private val onSegmentDone: () -> Unit = {}) : SegmentPersistence {
        private val nextId = AtomicLong(1L)
        val segments = ConcurrentHashMap<Long, DownloadSegmentEntity>()
        val taskDownloaded = ConcurrentHashMap<Long, Long>()

        override suspend fun replaceSegments(downloadId: Long, segments: List<DownloadSegmentEntity>): List<Long> {
            this.segments.entries.removeIf { it.value.downloadId == downloadId }
            return segments.map { seg ->
                val id = nextId.getAndIncrement()
                this.segments[id] = seg.copy(id = id)
                id
            }
        }

        override suspend fun insertSegment(segment: DownloadSegmentEntity): Long {
            val id = nextId.getAndIncrement()
            segments[id] = segment.copy(id = id)
            return id
        }

        override suspend fun updateSegment(segment: DownloadSegmentEntity) {
            segments[segment.id] = segment
        }

        override suspend fun updateSegmentProgress(
            segmentId: Long,
            currentByte: Long,
            status: SegmentStatus,
            lastError: String?
        ) {
            segments.computeIfPresent(segmentId) { _, old ->
                old.copy(currentByte = currentByte, status = status, lastError = lastError)
            }
            if (status == SegmentStatus.COMPLETED) onSegmentDone()
        }

        override suspend fun updateTaskDownloaded(taskId: Long, downloadedBytes: Long) {
            taskDownloaded[taskId] = downloadedBytes
        }

        fun getForTask(taskId: Long): List<DownloadSegmentEntity> =
            segments.values.filter { it.downloadId == taskId }.sortedBy { it.segmentIndex }
    }

    private fun generatePayload(size: Int, seed: Long = 42L): ByteArray {
        val bytes = ByteArray(size)
        Random(seed).nextBytes(bytes)
        return bytes
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun rangeResponse(payload: ByteArray, rangeHeader: String?, eTag: String = "\"v1-etag\""): MockResponse {
        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            val spec = rangeHeader.removePrefix("bytes=").split("-")
            val start = spec[0].toInt()
            val end = if (spec.size > 1 && spec[1].isNotBlank()) spec[1].toInt() else payload.size - 1
            val safeEnd = end.coerceAtMost(payload.size - 1)
            val slice = payload.copyOfRange(start, safeEnd + 1)
            return MockResponse()
                .setResponseCode(206)
                .setHeader("Accept-Ranges", "bytes")
                .setHeader("Content-Type", "application/octet-stream")
                .setHeader("Content-Range", "bytes $start-$safeEnd/${payload.size}")
                .setHeader("Content-Length", slice.size)
                .setHeader("ETag", eTag)
                .setBody(Buffer().write(slice))
        }
        return MockResponse()
            .setResponseCode(200)
            .setHeader("Accept-Ranges", "bytes")
            .setHeader("Content-Type", "application/octet-stream")
            .setHeader("Content-Length", payload.size)
            .setHeader("ETag", eTag)
            .setBody(Buffer().write(payload))
    }

    @Test
    fun `downloads file identically using 16 parallel connections`() = runBlocking {
        val payload = generatePayload(1_500_000) // ~1.5 MB
        val rangeRequestCount = AtomicLong(0L)

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.method == "HEAD") {
                    return MockResponse()
                        .setResponseCode(200)
                        .setHeader("Accept-Ranges", "bytes")
                        .setHeader("Content-Length", payload.size)
                        .setHeader("Content-Type", "application/octet-stream")
                        .setHeader("ETag", "\"etag-16\"")
                }
                if (request.getHeader("Range") != null) rangeRequestCount.incrementAndGet()
                return rangeResponse(payload, request.getHeader("Range"), "\"etag-16\"")
            }
        }

        val url = server.url("/files/archive.bin").toString()
        val client = HttpClientProvider.createClient()
        val probe = UrlProber(client).probe(url)
        assertTrue(probe.supportsRanges)
        assertEquals(payload.size.toLong(), probe.totalBytes)

        val persistence = InMemoryPersistence()
        val outFile = File(tempDir, "archive.bin")
        val task = DownloadTaskEntity(
            id = 10L,
            fileName = "archive.bin",
            downloadUrl = url,
            filePath = outFile.absolutePath,
            mimeType = "application/octet-stream",
            totalBytes = probe.totalBytes,
            supportsRanges = probe.supportsRanges,
            eTag = probe.eTag,
            maxConnections = 16
        )

        val engine = MultiConnectionEngine(
            client = client,
            persistence = persistence,
            config = EngineConfig(
                dynamicWorkStealing = true,
                minMultiSegmentFileSize = 64L * 1024L,
                minSplitRemainingBytes = 128L * 1024L
            )
        )

        val result = engine.download(task, emptyList(), outFile)
        assertTrue("Expected Completed, got $result", result is EngineResult.Completed)
        assertTrue("Expected multiple range requests", rangeRequestCount.get() >= 16)
        assertEquals(sha256(payload), sha256(outFile.readBytes()))
    }

    @Test
    fun `preserves partial progress on 403 link expire and resumes seamlessly with new signed link`() = runBlocking {
        val payload = generatePayload(1_200_000) // ~1.2 MB
        val firstThreeCompleted = CountDownLatch(3)
        val oldRequestsServed = AtomicLong(0L)
        val bytesServedByNewLink = AtomicLong(0L)

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path ?: ""
                if (path.startsWith("/v1/video.mp4")) {
                    // Serve 3 segments, then wait until they finish persisting before expiring the token with HTTP 403.
                    val served = oldRequestsServed.incrementAndGet()
                    if (served > 3) {
                        firstThreeCompleted.await(5, TimeUnit.SECONDS)
                        return MockResponse()
                            .setResponseCode(403)
                            .setHeader("Content-Type", "text/plain")
                            .setBody("Signed URL expired")
                    }
                    return rangeResponse(payload, request.getHeader("Range"), "\"video-etag\"")
                }

                if (path.startsWith("/v2/video.mp4")) {
                    if (request.method == "HEAD") {
                        return MockResponse()
                            .setResponseCode(200)
                            .setHeader("Accept-Ranges", "bytes")
                            .setHeader("Content-Length", payload.size)
                            .setHeader("Content-Type", "video/mp4")
                            .setHeader("ETag", "\"video-etag\"")
                    }
                    val resp = rangeResponse(payload, request.getHeader("Range"), "\"video-etag\"")
                    bytesServedByNewLink.addAndGet(resp.headers["Content-Length"]?.toLongOrNull() ?: 0L)
                    return resp
                }

                return MockResponse().setResponseCode(404)
            }
        }

        val oldUrl = server.url("/v1/video.mp4?token=expired_soon").toString()
        val newUrl = server.url("/v2/video.mp4?token=fresh_token").toString()
        val client = HttpClientProvider.createClient()
        val persistence = InMemoryPersistence(onSegmentDone = { firstThreeCompleted.countDown() })
        val outFile = File(tempDir, "video.mp4")

        val task = DownloadTaskEntity(
            id = 20L,
            fileName = "video.mp4",
            downloadUrl = oldUrl,
            pageUrl = "https://example.com/videos/20",
            filePath = outFile.absolutePath,
            mimeType = "video/mp4",
            totalBytes = payload.size.toLong(),
            supportsRanges = true,
            eTag = "\"video-etag\"",
            maxConnections = 8
        )

        val engine = MultiConnectionEngine(
            client = client,
            persistence = persistence,
            config = EngineConfig(
                dynamicWorkStealing = false,
                maxRetries = 0,
                minMultiSegmentFileSize = 64L * 1024L
            )
        )

        // Phase 1: Old link expires partway through
        val firstResult = engine.download(task, emptyList(), outFile)
        assertTrue("Expected Expired result, got $firstResult", firstResult is EngineResult.Expired)
        val expiredResult = firstResult as EngineResult.Expired
        assertEquals(403, expiredResult.httpCode)
        assertTrue("Expected partial bytes saved (>0)", expiredResult.downloadedBytes > 0L)
        assertTrue("Expected file not yet complete", expiredResult.downloadedBytes < payload.size.toLong())

        val savedSegments = persistence.getForTask(task.id)
        assertTrue(savedSegments.isNotEmpty())

        // Phase 2: Validate new signed URL
        val probe = UrlProber(client).probe(newUrl, expectedMimeType = "video/mp4")
        val validation = RefreshValidator.validate(
            task.copy(downloadedBytes = expiredResult.downloadedBytes),
            probe
        )
        assertTrue("Expected Compatible validation, got $validation", validation is RefreshValidationResult.Compatible)
        assertTrue((validation as RefreshValidationResult.Compatible).exactMatch)

        // Phase 3: Resume using the EXACT saved segment offsets & new URL
        val refreshedTask = task.copy(
            downloadUrl = newUrl,
            downloadedBytes = expiredResult.downloadedBytes,
            refreshCount = 1
        )
        val resumeResult = engine.download(refreshedTask, savedSegments, outFile)
        assertTrue("Expected Completed after refresh, got $resumeResult", resumeResult is EngineResult.Completed)

        // Verify we did NOT re-download the already fetched bytes!
        val expectedRemaining = payload.size.toLong() - expiredResult.downloadedBytes
        assertEquals(
            "New link should only serve remaining bytes",
            expectedRemaining,
            bytesServedByNewLink.get()
        )
        // Verify 100% byte-for-byte integrity across old + new link!
        assertEquals(sha256(payload), sha256(outFile.readBytes()))
    }

    @Test
    fun `detects HTML error page mid-download as expired link without corrupting file`() = runBlocking {
        val outFile = File(tempDir, "movie.mp4")
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "text/html; charset=utf-8")
                    .setBody("<html><body>Your download session has expired.</body></html>")
            }
        }

        val task = DownloadTaskEntity(
            id = 30L,
            fileName = "movie.mp4",
            downloadUrl = server.url("/expired-html").toString(),
            filePath = outFile.absolutePath,
            mimeType = "video/mp4",
            totalBytes = 500_000L,
            supportsRanges = true,
            maxConnections = 4
        )
        val engine = MultiConnectionEngine(HttpClientProvider.createClient(), InMemoryPersistence())
        val result = engine.download(task, emptyList(), outFile)
        assertTrue("Expected Expired on HTML response, got $result", result is EngineResult.Expired)
    }

    @Test
    fun `downloads single-connection file cleanly when ranges are not supported`() = runBlocking {
        val payload = generatePayload(300_000, seed = 99L)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/octet-stream")
                    .setHeader("Content-Length", payload.size)
                    .setBody(Buffer().write(payload))
            }
        }

        val outFile = File(tempDir, "noranges.bin")
        val task = DownloadTaskEntity(
            id = 40L,
            fileName = "noranges.bin",
            downloadUrl = server.url("/noranges.bin").toString(),
            filePath = outFile.absolutePath,
            mimeType = "application/octet-stream",
            totalBytes = payload.size.toLong(),
            supportsRanges = false,
            maxConnections = 16
        )
        val engine = MultiConnectionEngine(HttpClientProvider.createClient(), InMemoryPersistence())
        val result = engine.download(task, emptyList(), outFile)
        assertTrue("Expected Completed, got $result", result is EngineResult.Completed)
        assertArrayEquals(payload, outFile.readBytes())
    }
}
