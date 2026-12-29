package com.turbobrowser.downloader.engine

import com.turbobrowser.downloader.data.model.DownloadProgressSnapshot
import com.turbobrowser.downloader.data.model.DownloadSegmentEntity
import com.turbobrowser.downloader.data.model.DownloadTaskEntity
import com.turbobrowser.downloader.data.model.SegmentStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min

interface SegmentPersistence {
    suspend fun replaceSegments(downloadId: Long, segments: List<DownloadSegmentEntity>): List<Long>
    suspend fun insertSegment(segment: DownloadSegmentEntity): Long
    suspend fun updateSegment(segment: DownloadSegmentEntity)
    suspend fun updateSegmentProgress(segmentId: Long, currentByte: Long, status: SegmentStatus, lastError: String? = null)
    suspend fun updateTaskDownloaded(taskId: Long, downloadedBytes: Long)
}

sealed class EngineResult {
    data class Completed(val totalBytes: Long) : EngineResult()
    data class Paused(val downloadedBytes: Long) : EngineResult()
    data class Expired(
        val downloadedBytes: Long,
        val reason: String,
        val httpCode: Int?
    ) : EngineResult()
    data class Failed(
        val downloadedBytes: Long,
        val message: String,
        val httpCode: Int? = null
    ) : EngineResult()
}

data class EngineConfig(
    val dynamicWorkStealing: Boolean = true,
    val maxRetries: Int = 5,
    val bufferSizeBytes: Int = 64 * 1024,
    val checkpointIntervalMs: Long = 500L,
    val progressIntervalMs: Long = 300L,
    val minMultiSegmentFileSize: Long = SegmentPlanner.MIN_MULTI_SEGMENT_FILE_SIZE,
    val minSplitRemainingBytes: Long = SegmentPlanner.MIN_SPLIT_REMAINING_BYTES
)

class MultiConnectionEngine(
    private val client: OkHttpClient,
    private val persistence: SegmentPersistence,
    private val config: EngineConfig = EngineConfig()
) {

    private class MutableSegment(
        var id: Long,
        val downloadId: Long,
        val segmentIndex: Int,
        val startByte: Long,
        @Volatile var endByte: Long,
        @Volatile var currentByte: Long,
        @Volatile var status: SegmentStatus,
        @Volatile var retryCount: Int = 0,
        @Volatile var lastError: String? = null,
        @Volatile var claimed: Boolean = false
    ) {
        val intervalBytes: AtomicLong = AtomicLong(0L)

        fun toEntity(): DownloadSegmentEntity = DownloadSegmentEntity(
            id = id,
            downloadId = downloadId,
            segmentIndex = segmentIndex,
            startByte = startByte,
            endByte = endByte,
            currentByte = currentByte,
            status = status,
            retryCount = retryCount,
            lastError = lastError
        )

        val remainingBytes: Long
            get() = if (endByte >= 0L) (endByte - currentByte + 1L).coerceAtLeast(0L) else -1L

        val isDone: Boolean
            get() = status == SegmentStatus.COMPLETED || (endByte >= 0L && currentByte > endByte)
    }

    suspend fun download(
        task: DownloadTaskEntity,
        existingSegments: List<DownloadSegmentEntity>,
        targetFile: File,
        onProgress: (DownloadProgressSnapshot) -> Unit = {}
    ): EngineResult = withContext(Dispatchers.IO) {
        targetFile.parentFile?.mkdirs()

        // Initialize or reuse existing segments (crucial for resume after pause/expire!).
        val segments: MutableList<MutableSegment> = if (existingSegments.isEmpty()) {
            val planned = SegmentPlanner.planInitialSegments(
                downloadId = task.id,
                totalBytes = task.totalBytes,
                supportsRanges = task.supportsRanges,
                requestedConnections = task.maxConnections,
                minMultiSegmentFileSize = config.minMultiSegmentFileSize
            )
            val ids = persistence.replaceSegments(task.id, planned)
            planned.mapIndexed { idx, seg ->
                MutableSegment(
                    id = ids[idx],
                    downloadId = seg.downloadId,
                    segmentIndex = seg.segmentIndex,
                    startByte = seg.startByte,
                    endByte = seg.endByte,
                    currentByte = seg.currentByte,
                    status = SegmentStatus.PENDING
                )
            }.toMutableList()
        } else {
            existingSegments.sortedBy { it.segmentIndex }.map { seg ->
                val done = seg.endByte >= 0L && seg.currentByte > seg.endByte
                MutableSegment(
                    id = seg.id,
                    downloadId = seg.downloadId,
                    segmentIndex = seg.segmentIndex,
                    startByte = seg.startByte,
                    endByte = seg.endByte,
                    currentByte = seg.currentByte.coerceAtLeast(seg.startByte),
                    status = if (done) SegmentStatus.COMPLETED else SegmentStatus.PENDING,
                    retryCount = 0,
                    lastError = null
                )
            }.toMutableList()
        }

        // Pre-size target file if size is known and file is smaller, avoiding fragmentation.
        val raf = RandomAccessFile(targetFile, "rw")
        val fileChannel = raf.channel
        try {
            if (task.totalBytes > 0L && raf.length() < task.totalBytes) {
                raf.setLength(task.totalBytes)
            }
            // If restarting single non-range download, truncate file cleanly.
            if (!task.supportsRanges && segments.size == 1 && segments[0].currentByte == 0L) {
                raf.setLength(0L)
            }

            val mutex = Mutex()
            val nextSegmentIndex = AtomicInteger((segments.maxOfOrNull { it.segmentIndex } ?: -1) + 1)
            val activeWorkers = AtomicInteger(0)
            val totalWrittenInRun = AtomicLong(0L)
            val expiredRef = AtomicReference<LinkExpirationDetector.ExpirationVerdict?>(null)
            val fatalErrorRef = AtomicReference<Pair<String, Int?>?>(null)
            val stopFlag = AtomicBoolean(false)
            val activeCalls: MutableSet<Call> = Collections.newSetFromMap(ConcurrentHashMap())

            val workerCount = if (task.supportsRanges && task.totalBytes > 0L) {
                task.maxConnections.coerceIn(1, 32)
            } else {
                1
            }

            fun totalDownloadedBytes(): Long {
                return segments.sumOf { (it.currentByte - it.startByte).coerceAtLeast(0L) }
            }

            suspend fun flushCheckpoint(markPaused: Boolean = false) {
                val snapshot = mutex.withLock {
                    segments.map { seg ->
                        val st = when {
                            seg.isDone -> SegmentStatus.COMPLETED
                            markPaused && expiredRef.get() != null -> SegmentStatus.EXPIRED
                            markPaused && fatalErrorRef.get() != null -> SegmentStatus.FAILED
                            markPaused -> SegmentStatus.PAUSED
                            else -> seg.status
                        }
                        seg.toEntity().copy(status = st)
                    }
                }
                for (entity in snapshot) {
                    persistence.updateSegmentProgress(
                        segmentId = entity.id,
                        currentByte = entity.currentByte,
                        status = entity.status,
                        lastError = entity.lastError
                    )
                }
                val total = snapshot.sumOf { (it.currentByte - it.startByte).coerceAtLeast(0L) }
                persistence.updateTaskDownloaded(task.id, total)
            }

            suspend fun acquireNextSegment(): MutableSegment? = mutex.withLock {
                if (stopFlag.get()) return@withLock null

                // 1. Pick any unclaimed incomplete segment first.
                val pending = segments.firstOrNull { !it.claimed && !it.isDone }
                if (pending != null) {
                    pending.claimed = true
                    pending.status = SegmentStatus.DOWNLOADING
                    return@withLock pending
                }

                // 2. Dynamic work-stealing: split the largest active remaining segment in half.
                if (!config.dynamicWorkStealing || !task.supportsRanges || task.totalBytes <= 0L) {
                    return@withLock null
                }

                val donor = segments
                    .filter { it.endByte >= 0L && !it.isDone && it.remainingBytes >= config.minSplitRemainingBytes }
                    .maxByOrNull { it.remainingBytes }
                    ?: return@withLock null

                val splitPoint = SegmentPlanner.computeSplitPoint(
                    currentByte = donor.currentByte,
                    endByte = donor.endByte,
                    minRemainingToSplit = config.minSplitRemainingBytes
                ) ?: return@withLock null

                val originalEnd = donor.endByte
                val stolenStart = splitPoint + 1L
                // Shrink donor end FIRST before exposing new segment.
                donor.endByte = splitPoint
                persistence.updateSegment(donor.toEntity())

                val newSeg = MutableSegment(
                    id = 0L,
                    downloadId = task.id,
                    segmentIndex = nextSegmentIndex.getAndIncrement(),
                    startByte = stolenStart,
                    endByte = originalEnd,
                    currentByte = stolenStart,
                    status = SegmentStatus.DOWNLOADING,
                    claimed = true
                )
                val insertedId = persistence.insertSegment(newSeg.toEntity())
                newSeg.id = insertedId
                segments.add(newSeg)
                newSeg
            }

            fun cancelAllCalls() {
                activeCalls.forEach { runCatching { it.cancel() } }
            }

            try {
                coroutineScope {
                    val tickerJob: Job = launch {
                        var lastTickMs = System.currentTimeMillis()
                        var lastBytes = totalWrittenInRun.get()
                        var lastCheckpointMs = lastTickMs
                        var smoothedSpeed = 0.0

                        while (isActive && !stopFlag.get()) {
                            delay(config.progressIntervalMs)
                            val now = System.currentTimeMillis()
                            val dtSec = ((now - lastTickMs).coerceAtLeast(1L)) / 1000.0
                            val currentBytes = totalWrittenInRun.get()
                            val instantSpeed = ((currentBytes - lastBytes).coerceAtLeast(0L)) / dtSec
                            smoothedSpeed = if (smoothedSpeed == 0.0) {
                                instantSpeed
                            } else {
                                smoothedSpeed * 0.65 + instantSpeed * 0.35
                            }
                            lastTickMs = now
                            lastBytes = currentBytes

                            val segSpeeds = HashMap<Long, Long>(segments.size)
                            segments.forEach { seg ->
                                val d = seg.intervalBytes.getAndSet(0L)
                                segSpeeds[seg.id] = (d / dtSec).toLong()
                            }

                            val downloaded = totalDownloadedBytes()
                            val remaining = if (task.totalBytes > 0L) (task.totalBytes - downloaded).coerceAtLeast(0L) else -1L
                            val speedLong = smoothedSpeed.toLong()
                            val eta = if (remaining >= 0L && speedLong > 0L) remaining / speedLong else null

                            onProgress(
                                DownloadProgressSnapshot(
                                    downloadId = task.id,
                                    speedBytesPerSec = speedLong,
                                    activeConnections = activeWorkers.get(),
                                    segmentSpeeds = segSpeeds,
                                    etaSeconds = eta
                                )
                            )

                            if (now - lastCheckpointMs >= config.checkpointIntervalMs) {
                                lastCheckpointMs = now
                                flushCheckpoint(markPaused = false)
                            }
                        }
                    }

                    val workerJobs = (0 until workerCount).map {
                        async {
                            while (isActive && !stopFlag.get()) {
                                val segment = acquireNextSegment() ?: break
                                activeWorkers.incrementAndGet()
                                try {
                                    executeSegment(
                                        scope = this,
                                        task = task,
                                        segment = segment,
                                        fileChannel = fileChannel,
                                        mutex = mutex,
                                        activeCalls = activeCalls,
                                        stopFlag = stopFlag,
                                        expiredRef = expiredRef,
                                        fatalErrorRef = fatalErrorRef,
                                        totalWrittenInRun = totalWrittenInRun,
                                        cancelAllCalls = ::cancelAllCalls
                                    )
                                } finally {
                                    activeWorkers.decrementAndGet()
                                    segment.claimed = false
                                }
                            }
                        }
                    }

                    workerJobs.awaitAll()
                    stopFlag.set(true)
                    tickerJob.cancel()
                }
            } catch (ce: CancellationException) {
                stopFlag.set(true)
                cancelAllCalls()
                withContext(NonCancellable) {
                    runCatching { fileChannel.force(true) }
                    flushCheckpoint(markPaused = true)
                }
                throw ce
            }

            runCatching { fileChannel.force(true) }
            val finalDownloaded = totalDownloadedBytes()

            val expired = expiredRef.get()
            if (expired != null) {
                flushCheckpoint(markPaused = true)
                return@withContext EngineResult.Expired(
                    downloadedBytes = finalDownloaded,
                    reason = expired.reason ?: "Download link expired",
                    httpCode = expired.httpCode
                )
            }

            val fatal = fatalErrorRef.get()
            if (fatal != null) {
                flushCheckpoint(markPaused = true)
                return@withContext EngineResult.Failed(
                    downloadedBytes = finalDownloaded,
                    message = fatal.first,
                    httpCode = fatal.second
                )
            }

            val allDone = segments.all { seg ->
                if (seg.endByte >= 0L) seg.currentByte > seg.endByte else seg.status == SegmentStatus.COMPLETED
            }
            if (allDone) {
                flushCheckpoint(markPaused = false)
                val completedBytes = if (task.totalBytes > 0L) maxOf(task.totalBytes, finalDownloaded) else finalDownloaded
                EngineResult.Completed(totalBytes = completedBytes)
            } else {
                flushCheckpoint(markPaused = true)
                EngineResult.Paused(downloadedBytes = finalDownloaded)
            }
        } finally {
            runCatching { fileChannel.close() }
            runCatching { raf.close() }
        }
    }

    private suspend fun executeSegment(
        scope: CoroutineScope,
        task: DownloadTaskEntity,
        segment: MutableSegment,
        fileChannel: java.nio.channels.FileChannel,
        mutex: Mutex,
        activeCalls: MutableSet<Call>,
        stopFlag: AtomicBoolean,
        expiredRef: AtomicReference<LinkExpirationDetector.ExpirationVerdict?>,
        fatalErrorRef: AtomicReference<Pair<String, Int?>?>,
        totalWrittenInRun: AtomicLong,
        cancelAllCalls: () -> Unit
    ) {
        val buffer = ByteArray(config.bufferSizeBytes)

        while (scope.isActive && !stopFlag.get() && !segment.isDone) {
            val rangeStart = segment.currentByte
            val rangeEnd = mutex.withLock { segment.endByte }
            if (rangeEnd >= 0L && rangeStart > rangeEnd) {
                segment.status = SegmentStatus.COMPLETED
                persistence.updateSegmentProgress(segment.id, segment.currentByte, SegmentStatus.COMPLETED)
                return
            }

            val requestBuilder = Request.Builder()
                .url(task.downloadUrl)
                .header("Accept-Encoding", "identity")
                .header(
                    "User-Agent",
                    task.userAgent?.takeIf { it.isNotBlank() } ?: HttpClientProvider.DEFAULT_MOBILE_USER_AGENT
                )

            task.referer?.takeIf { it.isNotBlank() }?.let { requestBuilder.header("Referer", it) }
            task.cookies?.takeIf { it.isNotBlank() }?.let { requestBuilder.header("Cookie", it) }

            val needsRangeHeader = task.supportsRanges || rangeStart > 0L
            if (needsRangeHeader) {
                val rangeValue = if (rangeEnd >= 0L) "bytes=$rangeStart-$rangeEnd" else "bytes=$rangeStart-"
                requestBuilder.header("Range", rangeValue)
            }

            val call = client.newCall(requestBuilder.build())
            activeCalls.add(call)
            try {
                call.execute().use { response ->
                    val code = response.code
                    val contentType = response.header("Content-Type")

                    val expiration = LinkExpirationDetector.evaluate(
                        httpCode = code,
                        contentType = contentType,
                        expectedMimeType = task.mimeType,
                        isResuming = rangeStart > 0L || task.downloadedBytes > 0L,
                        requestedRangeStart = rangeStart,
                        expectedTotalBytes = task.totalBytes
                    )
                    if (expiration.isExpired) {
                        segment.status = SegmentStatus.EXPIRED
                        segment.lastError = expiration.reason
                        expiredRef.compareAndSet(null, expiration)
                        stopFlag.set(true)
                        cancelAllCalls()
                        return
                    }

                    if (code !in 200..299) {
                        if (LinkExpirationDetector.isRetryableHttpCode(code) && segment.retryCount < config.maxRetries) {
                            segment.retryCount++
                            segment.lastError = "HTTP $code (retry ${segment.retryCount}/${config.maxRetries})"
                            delay(retryDelayMs(segment.retryCount))
                            return@use
                        }
                        segment.status = SegmentStatus.FAILED
                        segment.lastError = "HTTP $code"
                        fatalErrorRef.compareAndSet(null, "Server returned HTTP $code" to code)
                        stopFlag.set(true)
                        cancelAllCalls()
                        return
                    }

                    // If we asked for a non-zero offset but server ignored Range and sent 200 OK from byte 0,
                    // do NOT overwrite the file from offset 0 with wrong data — treat as range mismatch/expired.
                    if (rangeStart > 0L && code == 200) {
                        val verdict = LinkExpirationDetector.ExpirationVerdict(
                            isExpired = true,
                            reason = "Server ignored Range header (returned HTTP 200 instead of 206). Link may not support resuming.",
                            httpCode = 200
                        )
                        segment.status = SegmentStatus.EXPIRED
                        segment.lastError = verdict.reason
                        expiredRef.compareAndSet(null, verdict)
                        stopFlag.set(true)
                        cancelAllCalls()
                        return
                    }

                    val body = response.body ?: throw IOException("Empty response body")
                    body.byteStream().use { input ->
                        while (scope.isActive && !stopFlag.get()) {
                            val currentEnd = segment.endByte
                            val maxReadable = if (currentEnd >= 0L) {
                                val rem = currentEnd - segment.currentByte + 1L
                                if (rem <= 0L) break
                                min(buffer.size.toLong(), rem).toInt()
                            } else {
                                buffer.size
                            }

                            val read = input.read(buffer, 0, maxReadable)
                            if (read == -1) break
                            if (read == 0) continue

                            // Re-check dynamic endByte under lock before writing in case another worker stole the tail.
                            val writeLen: Int
                            val writeOffset: Long
                            mutex.withLock {
                                val lockedEnd = segment.endByte
                                writeOffset = segment.currentByte
                                writeLen = if (lockedEnd >= 0L) {
                                    val rem = lockedEnd - writeOffset + 1L
                                    if (rem <= 0L) 0 else min(read.toLong(), rem).toInt()
                                } else {
                                    read
                                }
                            }
                            if (writeLen <= 0) break

                            // Positional FileChannel write is thread-safe across disjoint byte ranges.
                            val byteBuffer = ByteBuffer.wrap(buffer, 0, writeLen)
                            var pos = writeOffset
                            while (byteBuffer.hasRemaining()) {
                                val written = fileChannel.write(byteBuffer, pos)
                                pos += written
                            }

                            mutex.withLock {
                                segment.currentByte = writeOffset + writeLen
                            }
                            segment.intervalBytes.addAndGet(writeLen.toLong())
                            totalWrittenInRun.addAndGet(writeLen.toLong())
                            segment.retryCount = 0
                        }
                    }

                    // Finished reading stream cleanly.
                    val completedNow = mutex.withLock {
                        if (segment.endByte < 0L || segment.currentByte > segment.endByte) {
                            segment.status = SegmentStatus.COMPLETED
                            true
                        } else {
                            false
                        }
                    }
                    if (completedNow) {
                        persistence.updateSegmentProgress(segment.id, segment.currentByte, SegmentStatus.COMPLETED)
                        return
                    }
                    // If server closed early before endByte, loop to resume from currentByte with retry.
                    if (!stopFlag.get() && scope.isActive) {
                        if (segment.retryCount < config.maxRetries) {
                            segment.retryCount++
                            delay(retryDelayMs(segment.retryCount))
                        } else {
                            segment.status = SegmentStatus.FAILED
                            segment.lastError = "Connection closed early before finishing segment"
                            fatalErrorRef.compareAndSet(null, "Connection closed early" to null)
                            stopFlag.set(true)
                            cancelAllCalls()
                            return
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: IOException) {
                if (stopFlag.get() || !scope.isActive) return
                if (segment.retryCount < config.maxRetries) {
                    segment.retryCount++
                    segment.lastError = e.message ?: "Network error"
                    delay(retryDelayMs(segment.retryCount))
                } else {
                    segment.status = SegmentStatus.FAILED
                    segment.lastError = e.message ?: "Network error"
                    fatalErrorRef.compareAndSet(null, (e.message ?: "Network error") to null)
                    stopFlag.set(true)
                    cancelAllCalls()
                    return
                }
            } finally {
                activeCalls.remove(call)
            }
        }
    }

    private fun retryDelayMs(attempt: Int): Long {
        val base = 500L
        return (base * (1L shl (attempt - 1).coerceIn(0, 5))).coerceAtMost(8000L)
    }
}
