package com.turbobrowser.downloader.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.turbobrowser.downloader.data.db.DownloadDao
import com.turbobrowser.downloader.data.model.DownloadProgressSnapshot
import com.turbobrowser.downloader.data.model.DownloadSegmentEntity
import com.turbobrowser.downloader.data.model.DownloadStatus
import com.turbobrowser.downloader.data.model.DownloadTaskEntity
import com.turbobrowser.downloader.data.model.DownloadWithSegments
import com.turbobrowser.downloader.data.model.SegmentStatus
import com.turbobrowser.downloader.data.preferences.SettingsRepository
import com.turbobrowser.downloader.service.DownloadService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap

sealed class CoordinatorEvent {
    data class Toast(val message: String) : CoordinatorEvent()
    data class DownloadExpired(
        val taskId: Long,
        val fileName: String,
        val reason: String,
        val pageUrl: String? = null,
        val retriesAttempted: Int = 0,
        val isHardExpiry: Boolean = true
    ) : CoordinatorEvent()
    data class DownloadCompleted(val taskId: Long, val fileName: String) : CoordinatorEvent()
}

data class NewDownloadRequest(
    val url: String,
    val fileName: String? = null,
    val pageUrl: String? = null,
    val mimeType: String? = null,
    val contentLength: Long = -1L,
    val userAgent: String? = null,
    val referer: String? = null,
    val cookies: String? = null,
    val connections: Int = 16
)

class DownloadCoordinator(
    private val context: Context,
    private val dao: DownloadDao,
    private val settingsRepository: SettingsRepository,
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prober = UrlProber(okHttpClient)

    private val persistence = object : SegmentPersistence {
        override suspend fun replaceSegments(downloadId: Long, segments: List<DownloadSegmentEntity>): List<Long> =
            dao.replaceSegments(downloadId, segments)

        override suspend fun insertSegment(segment: DownloadSegmentEntity): Long =
            dao.insertSegment(segment)

        override suspend fun updateSegment(segment: DownloadSegmentEntity) =
            dao.updateSegment(segment)

        override suspend fun updateSegmentProgress(
            segmentId: Long,
            currentByte: Long,
            status: SegmentStatus,
            lastError: String?
        ) = dao.updateSegmentProgress(segmentId, currentByte, status, lastError)

        override suspend fun updateTaskDownloaded(taskId: Long, downloadedBytes: Long) {
            val existing = dao.getTaskById(taskId) ?: return
            dao.updateTaskState(
                taskId = taskId,
                status = if (existing.status == DownloadStatus.PROBING) DownloadStatus.DOWNLOADING else existing.status,
                downloadedBytes = downloadedBytes,
                errorMessage = existing.errorMessage,
                expirationReason = existing.expirationReason,
                httpStatusCode = existing.httpStatusCode
            )
        }
    }

    private val activeJobs = ConcurrentHashMap<Long, Job>()

    private val _progressMap = MutableStateFlow<Map<Long, DownloadProgressSnapshot>>(emptyMap())
    val progressMap: StateFlow<Map<Long, DownloadProgressSnapshot>> = _progressMap.asStateFlow()

    private val _events = MutableSharedFlow<CoordinatorEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<CoordinatorEvent> = _events.asSharedFlow()

    val downloadsFlow: Flow<List<DownloadWithSegments>> = combine(
        dao.observeAllTasks(),
        dao.observeAllSegments(),
        _progressMap
    ) { tasks, segments, progress ->
        val segsByTask = segments.groupBy { it.downloadId }
        tasks.map { task ->
            DownloadWithSegments(
                task = task,
                segments = segsByTask[task.id].orEmpty(),
                progress = progress[task.id]
            )
        }
    }

    init {
        // Recover tasks left active when the process was terminated.
        scope.launch {
            val stuck = dao.getTasksByStatus(
                listOf(DownloadStatus.DOWNLOADING, DownloadStatus.PROBING, DownloadStatus.QUEUED)
            )
            for (task in stuck) {
                val segs = dao.getSegmentsForTask(task.id)
                val downloaded = segs.sumOf { (it.currentByte - it.startByte).coerceAtLeast(0L) }
                    .takeIf { segs.isNotEmpty() } ?: task.downloadedBytes
                dao.updateTaskState(
                    taskId = task.id,
                    status = DownloadStatus.PAUSED,
                    downloadedBytes = downloaded,
                    errorMessage = null,
                    expirationReason = task.expirationReason,
                    httpStatusCode = task.httpStatusCode
                )
            }
        }
    }

    fun getDownloadsDir(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val dir = File(base, "TurboDownloads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun enqueue(request: NewDownloadRequest) {
        scope.launch {
            val desiredName = request.fileName?.takeIf { it.isNotBlank() }
                ?.let { UrlProber.sanitizeFileName(it) }
                ?: UrlProber.guessFileName(request.url, null, request.mimeType)
            val targetFile = resolveUniqueFile(getDownloadsDir(), desiredName)

            val task = DownloadTaskEntity(
                fileName = targetFile.name,
                downloadUrl = request.url.trim(),
                pageUrl = request.pageUrl?.takeIf { it.isNotBlank() },
                filePath = targetFile.absolutePath,
                mimeType = request.mimeType,
                totalBytes = request.contentLength,
                userAgent = request.userAgent,
                referer = request.referer ?: request.pageUrl,
                cookies = request.cookies,
                maxConnections = request.connections.coerceIn(1, 32),
                status = DownloadStatus.QUEUED
            )
            val taskId = dao.insertTask(task)
            _events.emit(CoordinatorEvent.Toast("Added ${task.fileName} (${task.maxConnections} connections)"))
            scheduleQueue()
            startServiceIfNeeded()
        }
    }

    fun resume(taskId: Long) {
        scope.launch {
            val task = dao.getTaskById(taskId) ?: return@launch
            if (activeJobs.containsKey(taskId)) return@launch
            if (!canDownloadOnCurrentNetwork()) {
                _events.emit(CoordinatorEvent.Toast("Wi-Fi only mode is enabled. Connect to Wi-Fi to resume."))
                return@launch
            }
            dao.resetIncompleteSegments(taskId)
            dao.updateTaskState(
                taskId = taskId,
                status = DownloadStatus.QUEUED,
                downloadedBytes = task.downloadedBytes,
                errorMessage = null,
                expirationReason = null,
                httpStatusCode = null
            )
            scheduleQueue()
            startServiceIfNeeded()
        }
    }

    fun pause(taskId: Long) {
        scope.launch {
            val job = activeJobs.remove(taskId)
            if (job != null) {
                job.cancel()
                job.join()
            }
            _progressMap.update { it - taskId }
            val task = dao.getTaskById(taskId) ?: return@launch
            val segs = dao.getSegmentsForTask(taskId)
            val downloaded = if (segs.isNotEmpty()) {
                segs.sumOf { (it.currentByte - it.startByte).coerceAtLeast(0L) }
            } else {
                task.downloadedBytes
            }
            if (task.status != DownloadStatus.COMPLETED && task.status != DownloadStatus.EXPIRED) {
                dao.updateTaskState(
                    taskId = taskId,
                    status = DownloadStatus.PAUSED,
                    downloadedBytes = downloaded
                )
            }
            scheduleQueue()
        }
    }

    fun pauseAll() {
        scope.launch {
            val ids = activeJobs.keys.toList()
            for (id in ids) {
                pause(id)
            }
            val queued = dao.getTasksByStatus(listOf(DownloadStatus.QUEUED))
            for (task in queued) {
                dao.updateTaskState(task.id, DownloadStatus.PAUSED, task.downloadedBytes)
            }
        }
    }

    fun resumeAll() {
        scope.launch {
            val paused = dao.getTasksByStatus(listOf(DownloadStatus.PAUSED, DownloadStatus.FAILED))
            for (task in paused) {
                dao.resetIncompleteSegments(task.id)
                dao.updateTaskState(task.id, DownloadStatus.QUEUED, task.downloadedBytes)
            }
            scheduleQueue()
            startServiceIfNeeded()
        }
    }

    fun delete(taskId: Long, deleteFile: Boolean) {
        scope.launch {
            activeJobs.remove(taskId)?.let { job ->
                job.cancel()
                job.join()
            }
            _progressMap.update { it - taskId }
            val task = dao.getTaskById(taskId)
            dao.deleteTaskById(taskId)
            if (task != null) {
                if (deleteFile) {
                    val freed = deleteTaskFiles(task)
                    val msg = if (freed > 0L) {
                        "Deleted ${task.fileName} (freed ${com.turbobrowser.downloader.util.Formatters.formatBytes(freed)})"
                    } else {
                        "Deleted ${task.fileName}"
                    }
                    _events.emit(CoordinatorEvent.Toast(msg))
                } else {
                    _events.emit(CoordinatorEvent.Toast("Removed ${task.fileName} from list"))
                }
            }
            scheduleQueue()
        }
    }

    fun deleteCompleted(deleteFiles: Boolean) {
        scope.launch {
            val completed = dao.getTasksByStatus(listOf(DownloadStatus.COMPLETED))
            if (completed.isEmpty()) return@launch
            var totalFreed = 0L
            for (task in completed) {
                activeJobs.remove(task.id)?.let { job ->
                    job.cancel()
                    job.join()
                }
                _progressMap.update { it - task.id }
                dao.deleteTaskById(task.id)
                if (deleteFiles) {
                    totalFreed += deleteTaskFiles(task)
                }
            }
            val msg = if (deleteFiles && totalFreed > 0L) {
                "Deleted ${completed.size} completed file(s) (freed ${com.turbobrowser.downloader.util.Formatters.formatBytes(totalFreed)})"
            } else if (deleteFiles) {
                "Deleted ${completed.size} completed file(s)"
            } else {
                "Cleared ${completed.size} completed item(s) from list"
            }
            _events.emit(CoordinatorEvent.Toast(msg))
        }
    }

    private suspend fun deleteTaskFiles(task: DownloadTaskEntity): Long = withContext(Dispatchers.IO) {
        var freedBytes = 0L
        runCatching {
            val internal = File(task.filePath)
            if (internal.exists()) {
                val len = internal.length()
                if (internal.delete()) freedBytes += len
            }
        }
        // Also remove any auto-saved copy in custom SAF folder or public Downloads folder.
        val settings = settingsRepository.getCurrent()
        val folderUriStr = settings.downloadFolderUri
        if (!folderUriStr.isNullOrBlank()) {
            runCatching {
                val treeUri = Uri.parse(folderUriStr)
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_SIZE
                )
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    while (cursor.moveToNext()) {
                        val docName = cursor.getString(nameCol)
                        if (docName == task.fileName) {
                            val docId = cursor.getString(idCol)
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val docSize = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                            if (DocumentsContract.deleteDocument(context.contentResolver, docUri)) {
                                if (freedBytes == 0L) freedBytes += docSize.coerceAtLeast(0L)
                            }
                        }
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val resolver = context.contentResolver
                val projection = arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.SIZE)
                val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ? AND (${MediaStore.Downloads.RELATIVE_PATH} = ? OR ${MediaStore.Downloads.RELATIVE_PATH} = ?)"
                val args = arrayOf(
                    task.fileName,
                    "${Environment.DIRECTORY_DOWNLOADS}/TurboBrowser/",
                    "${Environment.DIRECTORY_DOWNLOADS}/"
                )
                resolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, projection, selection, args, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                    val sizeCol = cursor.getColumnIndex(MediaStore.Downloads.SIZE)
                    while (cursor.moveToNext()) {
                        val rowId = cursor.getLong(idCol)
                        val rowSize = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                        val itemUri = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, rowId.toString())
                        if (resolver.delete(itemUri, null, null) > 0 && freedBytes == 0L) {
                            freedBytes += rowSize.coerceAtLeast(0L)
                        }
                    }
                }
            }
        } else {
            runCatching {
                val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                listOf(File(File(base, "TurboBrowser"), task.fileName), File(base, task.fileName)).forEach { f ->
                    if (f.exists()) {
                        val len = f.length()
                        if (f.delete() && freedBytes == 0L) freedBytes += len
                    }
                }
            }
        }
        freedBytes
    }

    fun updateConnectionCount(taskId: Long, connections: Int) {
        scope.launch {
            val task = dao.getTaskById(taskId) ?: return@launch
            dao.updateTask(task.copy(maxConnections = connections.coerceIn(1, 32)))
        }
    }

    suspend fun validateReplacementLink(
        taskId: Long,
        newUrl: String,
        referer: String? = null,
        cookies: String? = null,
        userAgent: String? = null
    ): RefreshValidationResult = withContext(Dispatchers.IO) {
        val task = dao.getTaskById(taskId)
            ?: return@withContext RefreshValidationResult.NetworkError("Download task not found")
        val trimmed = newUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            return@withContext RefreshValidationResult.NetworkError("Please enter a valid http:// or https:// URL")
        }

        val effectiveUa = userAgent ?: task.userAgent
        val effectiveReferer = referer ?: task.referer ?: task.pageUrl
        val effectiveCookies = cookies ?: task.cookies

        val probe = runCatching {
            prober.probe(
                url = trimmed,
                userAgent = effectiveUa,
                referer = effectiveReferer,
                cookies = effectiveCookies,
                expectedMimeType = task.mimeType
            )
        }.getOrElse { ex ->
            return@withContext RefreshValidationResult.NetworkError(ex.message ?: "Failed to probe new link")
        }

        RefreshValidator.validate(task, probe)
    }

    fun applyRefreshedLinkAndResume(
        taskId: Long,
        newUrl: String,
        probe: ProbeResult,
        referer: String? = null,
        cookies: String? = null,
        userAgent: String? = null,
        restartFromZero: Boolean = false
    ) {
        scope.launch {
            activeJobs.remove(taskId)?.let { job ->
                job.cancel()
                job.join()
            }
            val task = dao.getTaskById(taskId) ?: return@launch

            if (restartFromZero) {
                dao.deleteSegmentsForTask(taskId)
                runCatching { File(task.filePath).delete() }
                dao.updateTask(
                    task.copy(
                        downloadUrl = newUrl.trim(),
                        referer = referer ?: task.referer ?: task.pageUrl,
                        cookies = cookies ?: task.cookies,
                        userAgent = userAgent ?: task.userAgent,
                        totalBytes = probe.totalBytes,
                        downloadedBytes = 0L,
                        supportsRanges = probe.supportsRanges,
                        mimeType = probe.mimeType ?: task.mimeType,
                        eTag = probe.eTag,
                        lastModified = probe.lastModified,
                        refreshCount = task.refreshCount + 1,
                        errorMessage = null,
                        expirationReason = null,
                        httpStatusCode = null,
                        status = DownloadStatus.QUEUED,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } else {
                dao.refreshTaskLink(
                    taskId = taskId,
                    newUrl = probe.finalUrl.ifBlank { newUrl.trim() },
                    referer = referer ?: task.referer ?: task.pageUrl,
                    cookies = cookies ?: task.cookies,
                    userAgent = userAgent ?: task.userAgent,
                    eTag = probe.eTag,
                    lastModified = probe.lastModified,
                    status = DownloadStatus.QUEUED
                )
                dao.resetIncompleteSegments(taskId)
            }

            _events.emit(
                CoordinatorEvent.Toast(
                    if (restartFromZero) "Restarting ${task.fileName} with new link"
                    else "Link refreshed! Resuming ${task.fileName}..."
                )
            )
            scheduleQueue()
            startServiceIfNeeded()
        }
    }

    private suspend fun scheduleQueue() {
        val settings = settingsRepository.getCurrent()
        if (!canDownloadOnCurrentNetwork()) return

        val slots = (settings.maxConcurrentDownloads - activeJobs.size).coerceAtLeast(0)
        if (slots == 0) return

        val queued = dao.getTasksByStatus(listOf(DownloadStatus.QUEUED)).take(slots)
        for (task in queued) {
            if (activeJobs.containsKey(task.id)) continue
            val job = scope.launch { runDownloadTask(task.id) }
            activeJobs[task.id] = job
            job.invokeOnCompletion {
                activeJobs.remove(task.id)
                _progressMap.update { it - task.id }
                scope.launch { scheduleQueue() }
            }
        }
        if (activeJobs.isNotEmpty()) {
            startServiceIfNeeded()
        }
    }

    private suspend fun runDownloadTask(taskId: Long) {
        val settings = settingsRepository.getCurrent()
        val maxAutoExpireRetries = ExpiredLinkRetryPolicy.allowedAutoRetries(settings.maxRetries)
        var expireRetries = 0

        try {
            while (true) {
                var task = dao.getTaskById(taskId) ?: return
                val existingSegments = dao.getSegmentsForTask(taskId)
                val needsProbe = task.totalBytes <= 0L || existingSegments.isEmpty()

                if (needsProbe) {
                    dao.updateTaskState(taskId, DownloadStatus.PROBING, task.downloadedBytes)
                    val probe = try {
                        prober.probe(
                            url = task.downloadUrl,
                            userAgent = task.userAgent,
                            referer = task.referer ?: task.pageUrl,
                            cookies = task.cookies,
                            expectedMimeType = task.mimeType
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (ex: Exception) {
                        val reason = ex.message ?: "Unable to connect to server"
                        if (ExpiredLinkRetryPolicy.shouldAutoRetryBeforePrompt(expireRetries, settings.maxRetries)) {
                            expireRetries++
                            _events.emit(CoordinatorEvent.Toast("Connection failed — retrying ($expireRetries/$maxAutoExpireRetries)..."))
                            delay(ExpiredLinkRetryPolicy.retryDelayMs(expireRetries))
                            continue
                        }
                        dao.updateTaskState(
                            taskId = taskId,
                            status = DownloadStatus.FAILED,
                            downloadedBytes = task.downloadedBytes,
                            errorMessage = reason
                        )
                        if (!task.pageUrl.isNullOrBlank()) {
                            _events.emit(
                                CoordinatorEvent.DownloadExpired(
                                    taskId = taskId,
                                    fileName = task.fileName,
                                    reason = reason,
                                    pageUrl = task.pageUrl,
                                    retriesAttempted = expireRetries,
                                    isHardExpiry = false
                                )
                            )
                        }
                        return
                    }

                    if (probe.isExpired) {
                        val reason = probe.expirationReason ?: "Download link expired"
                        if (ExpiredLinkRetryPolicy.shouldAutoRetryBeforePrompt(expireRetries, settings.maxRetries)) {
                            expireRetries++
                            _events.emit(CoordinatorEvent.Toast("Link expired — retrying connection ($expireRetries/$maxAutoExpireRetries)..."))
                            delay(ExpiredLinkRetryPolicy.retryDelayMs(expireRetries))
                            continue
                        }
                        dao.updateTaskState(
                            taskId = taskId,
                            status = DownloadStatus.EXPIRED,
                            downloadedBytes = task.downloadedBytes,
                            expirationReason = reason,
                            httpStatusCode = probe.httpCode
                        )
                        _events.emit(
                            CoordinatorEvent.DownloadExpired(
                                taskId = taskId,
                                fileName = task.fileName,
                                reason = reason,
                                pageUrl = task.pageUrl,
                                retriesAttempted = expireRetries,
                                isHardExpiry = true
                            )
                        )
                        return
                    }

                    if (probe.httpCode !in 200..299) {
                        val reason = "Server returned HTTP ${probe.httpCode}"
                        if (ExpiredLinkRetryPolicy.shouldAutoRetryBeforePrompt(expireRetries, settings.maxRetries)) {
                            expireRetries++
                            _events.emit(CoordinatorEvent.Toast("$reason — retrying ($expireRetries/$maxAutoExpireRetries)..."))
                            delay(ExpiredLinkRetryPolicy.retryDelayMs(expireRetries))
                            continue
                        }
                        dao.updateTaskState(
                            taskId = taskId,
                            status = DownloadStatus.FAILED,
                            downloadedBytes = task.downloadedBytes,
                            errorMessage = reason,
                            httpStatusCode = probe.httpCode
                        )
                        if (!task.pageUrl.isNullOrBlank()) {
                            _events.emit(
                                CoordinatorEvent.DownloadExpired(
                                    taskId = taskId,
                                    fileName = task.fileName,
                                    reason = reason,
                                    pageUrl = task.pageUrl,
                                    retriesAttempted = expireRetries,
                                    isHardExpiry = false
                                )
                            )
                        }
                        return
                    }

                    val chosenName = UrlProber.chooseBestFileName(
                        existingName = task.fileName,
                        probedName = probe.fileName,
                        mimeType = probe.mimeType ?: task.mimeType
                    )
                    val targetFile = if (existingSegments.isEmpty()) {
                        resolveUniqueFile(getDownloadsDir(), chosenName)
                    } else {
                        File(task.filePath)
                    }

                    task = task.copy(
                        downloadUrl = probe.finalUrl,
                        fileName = targetFile.name,
                        filePath = targetFile.absolutePath,
                        mimeType = probe.mimeType ?: task.mimeType,
                        totalBytes = probe.totalBytes,
                        supportsRanges = probe.supportsRanges,
                        eTag = probe.eTag ?: task.eTag,
                        lastModified = probe.lastModified ?: task.lastModified,
                        status = DownloadStatus.DOWNLOADING,
                        errorMessage = null,
                        expirationReason = null,
                        updatedAt = System.currentTimeMillis()
                    )
                    dao.updateTask(task)
                } else {
                    dao.updateTaskState(taskId, DownloadStatus.DOWNLOADING, task.downloadedBytes)
                    task = task.copy(status = DownloadStatus.DOWNLOADING)
                }

                val engine = MultiConnectionEngine(
                    client = okHttpClient,
                    persistence = persistence,
                    config = EngineConfig(
                        dynamicWorkStealing = settings.dynamicWorkStealing,
                        maxRetries = settings.maxRetries
                    )
                )

                val result = engine.download(
                    task = task,
                    existingSegments = existingSegments,
                    targetFile = File(task.filePath),
                    onProgress = { snapshot ->
                        _progressMap.update { current -> current + (taskId to snapshot) }
                    }
                )

                when (result) {
                    is EngineResult.Completed -> {
                        dao.markTaskCompleted(taskId, result.totalBytes)
                        _events.emit(CoordinatorEvent.DownloadCompleted(taskId, task.fileName))
                        val latestSettings = settingsRepository.getCurrent()
                        if (latestSettings.autoSaveToPublicDownloads) {
                            exportToPublicDownloads(task)
                        }
                        return
                    }
                    is EngineResult.Paused -> {
                        dao.updateTaskState(taskId, DownloadStatus.PAUSED, result.downloadedBytes)
                        return
                    }
                    is EngineResult.Expired -> {
                        if (ExpiredLinkRetryPolicy.shouldAutoRetryBeforePrompt(expireRetries, settings.maxRetries)) {
                            expireRetries++
                            dao.resetIncompleteSegments(taskId)
                            _events.emit(
                                CoordinatorEvent.Toast(
                                    "Link issue — retrying connection ($expireRetries/$maxAutoExpireRetries)..."
                                )
                            )
                            delay(ExpiredLinkRetryPolicy.retryDelayMs(expireRetries))
                            continue
                        }
                        dao.updateTaskState(
                            taskId = taskId,
                            status = DownloadStatus.EXPIRED,
                            downloadedBytes = result.downloadedBytes,
                            expirationReason = result.reason,
                            httpStatusCode = result.httpCode
                        )
                        _events.emit(
                            CoordinatorEvent.DownloadExpired(
                                taskId = taskId,
                                fileName = task.fileName,
                                reason = result.reason,
                                pageUrl = task.pageUrl,
                                retriesAttempted = expireRetries,
                                isHardExpiry = true
                            )
                        )
                        return
                    }
                    is EngineResult.Failed -> {
                        dao.updateTaskState(
                            taskId = taskId,
                            status = DownloadStatus.FAILED,
                            downloadedBytes = result.downloadedBytes,
                            errorMessage = result.message,
                            httpStatusCode = result.httpCode
                        )
                        if (!task.pageUrl.isNullOrBlank()) {
                            _events.emit(
                                CoordinatorEvent.DownloadExpired(
                                    taskId = taskId,
                                    fileName = task.fileName,
                                    reason = result.message,
                                    pageUrl = task.pageUrl,
                                    retriesAttempted = settings.maxRetries,
                                    isHardExpiry = false
                                )
                            )
                        }
                        return
                    }
                }
            }
        } catch (_: CancellationException) {
            // Pause already persisted segment offsets inside MultiConnectionEngine NonCancellable block.
        } catch (ex: Exception) {
            val latest = dao.getTaskById(taskId)
            dao.updateTaskState(
                taskId = taskId,
                status = DownloadStatus.FAILED,
                downloadedBytes = latest?.downloadedBytes ?: 0L,
                errorMessage = ex.message ?: "Unexpected download error"
            )
        }
    }

    fun hasActiveDownloads(): Boolean = activeJobs.isNotEmpty()

    private fun startServiceIfNeeded() {
        runCatching {
            val intent = Intent(context, DownloadService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private suspend fun canDownloadOnCurrentNetwork(): Boolean {
        val settings = settingsRepository.getCurrent()
        if (!settings.wifiOnly) return true
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun openDownloadedFile(task: DownloadTaskEntity): Boolean {
        val file = File(task.filePath)
        if (!file.exists()) return false
        return runCatching {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, task.mimeType ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareDownloadedFile(task: DownloadTaskEntity): Boolean {
        val file = File(task.filePath)
        if (!file.exists()) return false
        return runCatching {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = task.mimeType ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share ${task.fileName}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    suspend fun exportToPublicDownloads(task: DownloadTaskEntity): Boolean = withContext(Dispatchers.IO) {
        val source = File(task.filePath)
        if (!source.exists()) return@withContext false

        val settings = settingsRepository.getCurrent()
        val folderUriStr = settings.downloadFolderUri

        // 1. If user picked a custom folder via SAF (OpenDocumentTree), write straight into it!
        if (!folderUriStr.isNullOrBlank()) {
            val savedCustom = runCatching {
                val treeUri = Uri.parse(folderUriStr)
                val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val mime = task.mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
                val destUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    mime,
                    task.fileName
                ) ?: return@runCatching false
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    source.inputStream().use { input -> input.copyTo(out) }
                } ?: return@runCatching false
                _events.emit(CoordinatorEvent.Toast("Saved to ${settings.downloadFolderLabel}/${task.fileName}"))
                true
            }.getOrDefault(false)
            if (savedCustom) return@withContext true
        }

        // 2. Public Downloads folder (root or Downloads/TurboBrowser)
        val useRootDownloads = settings.downloadFolderLabel.equals("Downloads", ignoreCase = true)
        val relativeDir = if (useRootDownloads) {
            Environment.DIRECTORY_DOWNLOADS
        } else {
            Environment.DIRECTORY_DOWNLOADS + "/TurboBrowser"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, task.fileName)
                    put(MediaStore.Downloads.MIME_TYPE, task.mimeType ?: "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, relativeDir)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext false
                resolver.openOutputStream(uri)?.use { out ->
                    source.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext false
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                _events.emit(CoordinatorEvent.Toast("Saved to $relativeDir/${task.fileName}"))
                true
            }.getOrDefault(false)
        } else {
            runCatching {
                val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val pubDir = if (useRootDownloads) base else File(base, "TurboBrowser")
                if (!pubDir.exists()) pubDir.mkdirs()
                val dest = resolveUniqueFile(pubDir, task.fileName)
                source.copyTo(dest, overwrite = false)
                _events.emit(CoordinatorEvent.Toast("Saved to ${dest.absolutePath}"))
                true
            }.getOrDefault(false)
        }
    }

    private fun resolveUniqueFile(dir: File, desiredName: String): File {
        val safe = UrlProber.sanitizeFileName(desiredName).ifBlank { "download_${System.currentTimeMillis()}" }
        var candidate = File(dir, safe)
        if (!candidate.exists()) return candidate

        val dotIdx = safe.lastIndexOf('.')
        val base = if (dotIdx > 0) safe.substring(0, dotIdx) else safe
        val ext = if (dotIdx > 0) safe.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }
}
