package com.turbobrowser.downloader.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.turbobrowser.downloader.data.model.BookmarkEntity
import com.turbobrowser.downloader.data.model.DownloadSegmentEntity
import com.turbobrowser.downloader.data.model.DownloadStatus
import com.turbobrowser.downloader.data.model.DownloadTaskEntity
import com.turbobrowser.downloader.data.model.HistoryEntity
import com.turbobrowser.downloader.data.model.SearchHistoryEntity
import com.turbobrowser.downloader.data.model.SegmentStatus
import com.turbobrowser.downloader.data.model.SpeedDialEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
    fun observeAllTasks(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_segments ORDER BY downloadId ASC, segmentIndex ASC")
    fun observeAllSegments(): Flow<List<DownloadSegmentEntity>>

    @Query("SELECT * FROM download_tasks WHERE id = :id")
    suspend fun getTaskById(id: Long): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE status IN (:statuses) ORDER BY createdAt ASC")
    suspend fun getTasksByStatus(statuses: List<DownloadStatus>): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_segments WHERE downloadId = :downloadId ORDER BY segmentIndex ASC")
    suspend fun getSegmentsForTask(downloadId: Long): List<DownloadSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: DownloadTaskEntity): Long

    @Update
    suspend fun updateTask(task: DownloadTaskEntity)

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegment(segment: DownloadSegmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<DownloadSegmentEntity>): List<Long>

    @Update
    suspend fun updateSegment(segment: DownloadSegmentEntity)

    @Query("DELETE FROM download_segments WHERE downloadId = :downloadId")
    suspend fun deleteSegmentsForTask(downloadId: Long)

    @Query(
        "UPDATE download_segments SET currentByte = :currentByte, status = :status, lastError = :lastError WHERE id = :segmentId"
    )
    suspend fun updateSegmentProgress(
        segmentId: Long,
        currentByte: Long,
        status: SegmentStatus,
        lastError: String? = null
    )

    @Query(
        """
        UPDATE download_tasks
        SET status = :status,
            downloadedBytes = :downloadedBytes,
            errorMessage = :errorMessage,
            expirationReason = :expirationReason,
            httpStatusCode = :httpStatusCode,
            updatedAt = :updatedAt
        WHERE id = :taskId
        """
    )
    suspend fun updateTaskState(
        taskId: Long,
        status: DownloadStatus,
        downloadedBytes: Long,
        errorMessage: String? = null,
        expirationReason: String? = null,
        httpStatusCode: Int? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE download_tasks
        SET status = :status,
            downloadedBytes = :downloadedBytes,
            completedAt = :completedAt,
            updatedAt = :updatedAt,
            errorMessage = NULL,
            expirationReason = NULL
        WHERE id = :taskId
        """
    )
    suspend fun markTaskCompleted(
        taskId: Long,
        downloadedBytes: Long,
        status: DownloadStatus = DownloadStatus.COMPLETED,
        completedAt: Long = System.currentTimeMillis(),
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE download_tasks
        SET downloadUrl = :newUrl,
            referer = :referer,
            cookies = :cookies,
            userAgent = :userAgent,
            eTag = COALESCE(:eTag, eTag),
            lastModified = COALESCE(:lastModified, lastModified),
            refreshCount = refreshCount + 1,
            errorMessage = NULL,
            expirationReason = NULL,
            httpStatusCode = NULL,
            status = :status,
            updatedAt = :updatedAt
        WHERE id = :taskId
        """
    )
    suspend fun refreshTaskLink(
        taskId: Long,
        newUrl: String,
        referer: String?,
        cookies: String?,
        userAgent: String?,
        eTag: String?,
        lastModified: String?,
        status: DownloadStatus = DownloadStatus.QUEUED,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE download_segments SET status = :newStatus, lastError = NULL WHERE downloadId = :downloadId AND status != :completedStatus"
    )
    suspend fun resetIncompleteSegments(
        downloadId: Long,
        newStatus: SegmentStatus = SegmentStatus.PENDING,
        completedStatus: SegmentStatus = SegmentStatus.COMPLETED
    )

    @Transaction
    suspend fun replaceSegments(downloadId: Long, segments: List<DownloadSegmentEntity>): List<Long> {
        deleteSegmentsForTask(downloadId)
        return insertSegments(segments)
    }
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeBookmarks(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): BookmarkEntity?
}

@Dao
interface SpeedDialDao {
    @Query("SELECT * FROM speed_dial_items ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<SpeedDialEntity>>

    @Query("SELECT COUNT(*) FROM speed_dial_items")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SpeedDialEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SpeedDialEntity>)

    @Update
    suspend fun update(item: SpeedDialEntity)

    @Query("DELETE FROM speed_dial_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM speed_dial_items")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(items: List<SpeedDialEntity>) {
        deleteAll()
        insertAll(items)
    }
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM browsing_history ORDER BY visitedAt DESC LIMIT 200")
    fun observeRecent(): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity): Long

    @Query("DELETE FROM browsing_history WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM browsing_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM browsing_history")
    suspend fun deleteAll()

    @Transaction
    suspend fun recordVisit(title: String, url: String, domain: String, visitedAt: Long = System.currentTimeMillis()) {
        deleteByUrl(url)
        insert(HistoryEntity(title = title, url = url, domain = domain, visitedAt = visitedAt))
    }
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 100")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SearchHistoryEntity): Long

    @Query("DELETE FROM search_history WHERE query = :query COLLATE NOCASE")
    suspend fun deleteByQuery(query: String)

    @Query("DELETE FROM search_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM search_history")
    suspend fun deleteAll()

    @Transaction
    suspend fun recordQuery(query: String, searchedAt: Long = System.currentTimeMillis()) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        deleteByQuery(clean)
        insert(SearchHistoryEntity(query = clean, searchedAt = searchedAt))
    }
}



