package com.turbobrowser.downloader.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val fileName: String,
    val downloadUrl: String,
    val pageUrl: String? = null,
    val filePath: String,
    val mimeType: String? = null,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val supportsRanges: Boolean = false,
    val eTag: String? = null,
    val lastModified: String? = null,
    val userAgent: String? = null,
    val referer: String? = null,
    val cookies: String? = null,
    val maxConnections: Int = 8,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorMessage: String? = null,
    val expirationReason: String? = null,
    val httpStatusCode: Int? = null,
    val refreshCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Entity(
    tableName = "download_segments",
    foreignKeys = [
        ForeignKey(
            entity = DownloadTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["downloadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("downloadId")]
)
data class DownloadSegmentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val downloadId: Long,
    val segmentIndex: Int,
    val startByte: Long,
    val endByte: Long, // -1 means open-ended (unknown total size, single stream)
    val currentByte: Long,
    val status: SegmentStatus = SegmentStatus.PENDING,
    val retryCount: Int = 0,
    val lastError: String? = null
) {
    val isComplete: Boolean
        get() = endByte >= 0L && currentByte > endByte

    val totalBytes: Long
        get() = if (endByte >= 0L) (endByte - startByte + 1L).coerceAtLeast(0L) else -1L

    val downloadedBytes: Long
        get() = (currentByte - startByte).coerceAtLeast(0L)

    val remainingBytes: Long
        get() = if (endByte >= 0L) (endByte - currentByte + 1L).coerceAtLeast(0L) else -1L
}

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val url: String,
    val createdAt: Long = System.currentTimeMillis()
)
