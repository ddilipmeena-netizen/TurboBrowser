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

@Entity(tableName = "speed_dial_items")
data class SpeedDialEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val url: String,
    val colorHex: Long = 0xFF00E5FFL,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

object DefaultSpeedDial {
    val PRESET_COLORS = listOf(
        0xFF00E5FFL, // Cyan
        0xFF4285F4L, // Blue
        0xFF6366F1L, // Indigo
        0xFF14B8A6L, // Teal
        0xFF22C55EL, // Green
        0xFFF97316L, // Orange
        0xFFEC4899L, // Pink
        0xFFA855F7L  // Purple
    )

    fun items(): List<SpeedDialEntity> = listOf(
        SpeedDialEntity(title = "Google", url = "https://www.google.com", colorHex = 0xFF4285F4L, sortOrder = 0),
        SpeedDialEntity(title = "GitHub", url = "https://github.com", colorHex = 0xFF6366F1L, sortOrder = 1),
        SpeedDialEntity(title = "Archive.org", url = "https://archive.org", colorHex = 0xFF0EA5E9L, sortOrder = 2),
        SpeedDialEntity(title = "Wikipedia", url = "https://www.wikipedia.org", colorHex = 0xFF14B8A6L, sortOrder = 3),
        SpeedDialEntity(title = "DuckDuckGo", url = "https://duckduckgo.com", colorHex = 0xFFF97316L, sortOrder = 4),
        SpeedDialEntity(title = "Ubuntu ISO", url = "https://releases.ubuntu.com", colorHex = 0xFFEC4899L, sortOrder = 5)
    )
}

@Entity(tableName = "browsing_history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val url: String,
    val domain: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)



