package com.turbobrowser.downloader.data.model

enum class DownloadStatus {
    QUEUED,
    PROBING,
    DOWNLOADING,
    PAUSED,
    EXPIRED,
    FAILED,
    COMPLETED,
    CANCELLED;

    val isActive: Boolean
        get() = this == QUEUED || this == PROBING || this == DOWNLOADING

    val canResume: Boolean
        get() = this == PAUSED || this == FAILED || this == EXPIRED
}

enum class SegmentStatus {
    PENDING,
    DOWNLOADING,
    COMPLETED,
    PAUSED,
    EXPIRED,
    FAILED
}

data class DownloadProgressSnapshot(
    val downloadId: Long,
    val speedBytesPerSec: Long,
    val activeConnections: Int,
    val segmentSpeeds: Map<Long, Long> = emptyMap(),
    val etaSeconds: Long? = null
)

data class DownloadWithSegments(
    val task: DownloadTaskEntity,
    val segments: List<DownloadSegmentEntity>,
    val progress: DownloadProgressSnapshot? = null
) {
    val downloadedBytes: Long
        get() = if (segments.isNotEmpty()) {
            segments.sumOf { (it.currentByte - it.startByte).coerceAtLeast(0L) }
        } else {
            task.downloadedBytes
        }

    val totalBytes: Long
        get() = task.totalBytes

    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt()
}
