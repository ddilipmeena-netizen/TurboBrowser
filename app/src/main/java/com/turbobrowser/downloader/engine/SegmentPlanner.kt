package com.turbobrowser.downloader.engine

import com.turbobrowser.downloader.data.model.DownloadSegmentEntity
import com.turbobrowser.downloader.data.model.SegmentStatus

object SegmentPlanner {

    const val MIN_MULTI_SEGMENT_FILE_SIZE = 256L * 1024L // 256 KB
    const val MIN_SPLIT_REMAINING_BYTES = 512L * 1024L // 512 KB minimum remaining to split
    const val MIN_BYTES_PER_SEGMENT = 64L * 1024L // 64 KB

    /**
     * Plans initial segments across up to [requestedConnections] parallel HTTP Range requests.
     * Falls back to a single segment when size is unknown, tiny, or server doesn't support byte ranges.
     */
    fun planInitialSegments(
        downloadId: Long,
        totalBytes: Long,
        supportsRanges: Boolean,
        requestedConnections: Int,
        minMultiSegmentFileSize: Long = MIN_MULTI_SEGMENT_FILE_SIZE,
        minBytesPerSegment: Long = MIN_BYTES_PER_SEGMENT
    ): List<DownloadSegmentEntity> {
        val clampedConnections = requestedConnections.coerceIn(1, 32)
        if (!supportsRanges || totalBytes <= 0L || clampedConnections == 1 || totalBytes < minMultiSegmentFileSize) {
            return listOf(
                DownloadSegmentEntity(
                    downloadId = downloadId,
                    segmentIndex = 0,
                    startByte = 0L,
                    endByte = if (totalBytes > 0L) totalBytes - 1L else -1L,
                    currentByte = 0L,
                    status = SegmentStatus.PENDING
                )
            )
        }

        val maxUsefulSegments = (totalBytes / minBytesPerSegment).toInt().coerceAtLeast(1)
        val segmentCount = minOf(clampedConnections, maxUsefulSegments)
        val baseSize = totalBytes / segmentCount
        val remainder = totalBytes % segmentCount

        val segments = ArrayList<DownloadSegmentEntity>(segmentCount)
        var cursor = 0L
        for (i in 0 until segmentCount) {
            val size = baseSize + if (i < remainder) 1L else 0L
            val end = cursor + size - 1L
            segments.add(
                DownloadSegmentEntity(
                    downloadId = downloadId,
                    segmentIndex = i,
                    startByte = cursor,
                    endByte = end,
                    currentByte = cursor,
                    status = SegmentStatus.PENDING
                )
            )
            cursor = end + 1L
        }
        return segments
    }

    /**
     * Computes a split point for dynamic work-stealing.
     * Splits `[currentByte, endByte]` into `[currentByte, newDonorEnd]` and `[newDonorEnd + 1, endByte]`.
     * Returns null if remaining work is too small to justify another connection.
     */
    fun computeSplitPoint(
        currentByte: Long,
        endByte: Long,
        minRemainingToSplit: Long = MIN_SPLIT_REMAINING_BYTES
    ): Long? {
        if (endByte < 0L) return null
        val remaining = endByte - currentByte + 1L
        if (remaining < minRemainingToSplit) return null
        val half = remaining / 2L
        val newDonorEnd = currentByte + half - 1L
        return if (newDonorEnd >= currentByte && newDonorEnd < endByte) newDonorEnd else null
    }
}
