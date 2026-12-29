package com.turbobrowser.downloader.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.turbobrowser.downloader.data.model.DownloadStatus
import com.turbobrowser.downloader.data.model.DownloadTaskEntity
import com.turbobrowser.downloader.data.model.DownloadWithSegments
import com.turbobrowser.downloader.data.model.SegmentStatus
import com.turbobrowser.downloader.ui.components.SegmentProgressBar
import com.turbobrowser.downloader.ui.theme.AmberExpired
import com.turbobrowser.downloader.ui.theme.CoralError
import com.turbobrowser.downloader.ui.theme.CyanTurbo
import com.turbobrowser.downloader.ui.theme.EmeraldDone
import com.turbobrowser.downloader.util.Formatters

private enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    EXPIRED("Expired"),
    COMPLETED("Completed")
}

@Composable
fun DownloadsScreen(
    downloads: List<DownloadWithSegments>,
    onAddClick: () -> Unit,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onDelete: (Long, Boolean) -> Unit,
    onClearCompleted: (Boolean) -> Unit,
    onRefreshInBrowser: (DownloadWithSegments) -> Unit,
    onPasteNewLink: (DownloadWithSegments) -> Unit,
    onOpenFile: (DownloadTaskEntity) -> Unit,
    onShareFile: (DownloadTaskEntity) -> Unit,
    onExportFile: (DownloadTaskEntity) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(DownloadFilter.ALL) }
    var deleteTarget by remember { mutableStateOf<DownloadWithSegments?>(null) }
    var showClearCompletedDialog by remember { mutableStateOf(false) }

    val activeItems = remember(downloads) { downloads.filter { it.task.status.isActive } }
    val expiredItems = remember(downloads) { downloads.filter { it.task.status == DownloadStatus.EXPIRED } }
    val completedItems = remember(downloads) { downloads.filter { it.task.status == DownloadStatus.COMPLETED } }
    val totalSpeed = activeItems.sumOf { it.progress?.speedBytesPerSec ?: 0L }
    val totalConnections = activeItems.sumOf { it.progress?.activeConnections ?: 0 }

    val filtered = remember(downloads, selectedFilter) {
        when (selectedFilter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.ACTIVE -> downloads.filter { it.task.status.isActive || it.task.status == DownloadStatus.PAUSED }
            DownloadFilter.EXPIRED -> expiredItems
            DownloadFilter.COMPLETED -> completedItems
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                containerColor = CyanTurbo,
                contentColor = Color.White
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Download URL")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Speed Header Bar
            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Turbo Downloads", style = MaterialTheme.typography.titleLarge)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (activeItems.isNotEmpty()) {
                                        "${Formatters.formatSpeed(totalSpeed)} • $totalConnections active conn"
                                    } else {
                                        "${downloads.size} total • ${expiredItems.size} expired"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (activeItems.isNotEmpty()) CyanTurbo else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row {
                            if (activeItems.isNotEmpty()) {
                                TextButton(onClick = onPauseAll) { Text("Pause All") }
                            } else if (downloads.any { it.task.status == DownloadStatus.PAUSED }) {
                                TextButton(onClick = onResumeAll) { Text("Resume All", color = CyanTurbo) }
                            }
                            if (completedItems.isNotEmpty()) {
                                TextButton(onClick = { showClearCompletedDialog = true }) {
                                    Text("Clear Done", color = CoralError)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DownloadFilter.entries) { filter ->
                            val count = when (filter) {
                                DownloadFilter.ALL -> downloads.size
                                DownloadFilter.ACTIVE -> downloads.count { it.task.status.isActive || it.task.status == DownloadStatus.PAUSED }
                                DownloadFilter.EXPIRED -> expiredItems.size
                                DownloadFilter.COMPLETED -> completedItems.size
                            }
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text("${filter.label} ($count)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (filter == DownloadFilter.EXPIRED) AmberExpired.copy(alpha = 0.22f) else CyanTurbo.copy(alpha = 0.2f),
                                    selectedLabelColor = if (filter == DownloadFilter.EXPIRED) AmberExpired else CyanTurbo
                                )
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("No downloads here yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Browse a site or tap + to add a direct link with up to 32 parallel connections.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.task.id }) { item ->
                        DownloadCard(
                            item = item,
                            onPause = { onPause(item.task.id) },
                            onResume = { onResume(item.task.id) },
                            onRequestDelete = { deleteTarget = item },
                            onRefreshInBrowser = { onRefreshInBrowser(item) },
                            onPasteNewLink = { onPasteNewLink(item) },
                            onOpenFile = { onOpenFile(item.task) },
                            onShareFile = { onShareFile(item.task) },
                            onExportFile = { onExportFile(item.task) }
                        )
                    }
                }
            }
        }
    }

    deleteTarget?.let { target ->
        val task = target.task
        val isCompleted = task.status == DownloadStatus.COMPLETED
        val sizeText = Formatters.formatBytes(target.downloadedBytes.coerceAtLeast(0L))
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    text = if (isCompleted) "Delete Downloaded File?" else "Remove Download?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(task.fileName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = if (isCompleted) {
                            "Size: $sizeText. Delete the file from your phone (including auto-saved Downloads copy) to free storage, or only remove it from this list."
                        } else {
                            "$sizeText downloaded so far. Cancel and remove this download?"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteTarget = null
                        onDelete(task.id, true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralError)
                ) {
                    Text(if (isCompleted) "Delete File" else "Remove & Delete", color = Color.White)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            deleteTarget = null
                            onDelete(task.id, false)
                        }
                    ) {
                        Text(if (isCompleted) "Keep File" else "List Only")
                    }
                    TextButton(onClick = { deleteTarget = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    if (showClearCompletedDialog) {
        val totalCompletedBytes = completedItems.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showClearCompletedDialog = false },
            title = { Text("Clear Completed (${completedItems.size})?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Total size: ${Formatters.formatBytes(totalCompletedBytes)}. You can delete all finished files from storage to free space, or only clear them from this list.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCompletedDialog = false
                        onClearCompleted(true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralError)
                ) {
                    Text("Delete All Files", color = Color.White)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showClearCompletedDialog = false
                            onClearCompleted(false)
                        }
                    ) {
                        Text("Keep Files")
                    }
                    TextButton(onClick = { showClearCompletedDialog = false }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

@Composable
private fun DownloadCard(
    item: DownloadWithSegments,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRequestDelete: () -> Unit,
    onRefreshInBrowser: () -> Unit,
    onPasteNewLink: () -> Unit,
    onOpenFile: () -> Unit,
    onShareFile: () -> Unit,
    onExportFile: () -> Unit
) {
    val task = item.task
    var expanded by remember { mutableStateOf(task.status == DownloadStatus.EXPIRED) }

    val statusColor = when (task.status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.PROBING, DownloadStatus.QUEUED -> CyanTurbo
        DownloadStatus.EXPIRED -> AmberExpired
        DownloadStatus.COMPLETED -> EmeraldDone
        DownloadStatus.FAILED -> CoralError
        else -> Color(0xFF60A5FA)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Extension badge
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(statusColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.status == DownloadStatus.COMPLETED) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldDone)
                    } else if (task.status == DownloadStatus.EXPIRED) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberExpired)
                    } else {
                        Text(
                            text = Formatters.fileExtension(task.fileName).ifBlank { "FILE" }.take(4),
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(task.status.name, statusColor)
                        if (task.supportsRanges && item.segments.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = CyanTurbo, modifier = Modifier.size(13.dp))
                                Text(
                                    "${item.progress?.activeConnections?.takeIf { it > 0 } ?: task.maxConnections} conn",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanTurbo
                                )
                            }
                        }
                        if (task.refreshCount > 0) {
                            Text(
                                "refreshed ×${task.refreshCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldDone
                            )
                        }
                    }
                }

                // Quick primary action icons (always show Remove/Delete!)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        task.status.isActive -> {
                            IconButton(onClick = onPause) {
                                Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = CyanTurbo)
                            }
                        }
                        task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED -> {
                            IconButton(onClick = onResume) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = CyanTurbo)
                            }
                        }
                        task.status == DownloadStatus.COMPLETED -> {
                            IconButton(onClick = onOpenFile) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = "Open", tint = EmeraldDone)
                            }
                        }
                    }
                    IconButton(onClick = onRequestDelete) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = if (task.status == DownloadStatus.COMPLETED) "Delete file" else "Remove download",
                            tint = CoralError.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Multi-Segment Progress Visualization
            SegmentProgressBar(
                segments = item.segments,
                totalBytes = item.totalBytes,
                overallFraction = item.progressFraction,
                taskStatus = task.status
            )

            Spacer(Modifier.height(6.dp))

            // Bytes / Speed / ETA row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (item.totalBytes > 0L) {
                        "${Formatters.formatBytes(item.downloadedBytes)} / ${Formatters.formatBytes(item.totalBytes)} (${item.progressPercent}%)"
                    } else {
                        Formatters.formatBytes(item.downloadedBytes)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (task.status == DownloadStatus.DOWNLOADING && item.progress != null) {
                        Text(
                            text = "${Formatters.formatSpeed(item.progress.speedBytesPerSec)} • ${Formatters.formatEta(item.progress.etaSeconds)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanTurbo
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Expired Link Recovery Banner & One-Tap Actions
            if (task.status == DownloadStatus.EXPIRED) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = AmberExpired.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = task.expirationReason ?: "Download link expired. Saved bytes are safe.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberExpired,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!task.pageUrl.isNullOrBlank()) {
                                Button(
                                    onClick = onRefreshInBrowser,
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberExpired, contentColor = Color(0xFF231500)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Refresh in Browser", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            OutlinedButton(
                                onClick = onPasteNewLink,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp), tint = AmberExpired)
                                Spacer(Modifier.width(4.dp))
                                Text("Paste New Link", maxLines = 1, color = AmberExpired, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // Failed error detail
            if (task.status == DownloadStatus.FAILED && !task.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(task.errorMessage, style = MaterialTheme.typography.bodySmall, color = CoralError)
            }

            // Expandable Segment Details & Extra Actions
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(8.dp))

                    if (item.segments.isNotEmpty()) {
                        Text(
                            "Parallel Segments (${item.segments.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        val visibleSegments = item.segments.sortedBy { it.segmentIndex }.take(12)
                        visibleSegments.forEach { seg ->
                            val segSpeed = item.progress?.segmentSpeeds?.get(seg.id) ?: 0L
                            val segColor = when (seg.status) {
                                SegmentStatus.COMPLETED -> EmeraldDone
                                SegmentStatus.DOWNLOADING -> CyanTurbo
                                SegmentStatus.EXPIRED -> AmberExpired
                                SegmentStatus.FAILED -> CoralError
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Thread #${seg.segmentIndex + 1} (${Formatters.formatBytes(seg.downloadedBytes)} / ${Formatters.formatBytes(seg.totalBytes)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    if (seg.status == SegmentStatus.DOWNLOADING && segSpeed > 0L) {
                                        Formatters.formatSpeed(segSpeed)
                                    } else {
                                        seg.status.name
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = segColor
                                )
                            }
                        }
                        if (item.segments.size > visibleSegments.size) {
                            Text(
                                "+ ${item.segments.size - visibleSegments.size} more threads active",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (task.status == DownloadStatus.COMPLETED) {
                            TextButton(onClick = onExportFile) {
                                Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save")
                            }
                            TextButton(onClick = onShareFile) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share")
                            }
                        } else if (task.status != DownloadStatus.EXPIRED) {
                            TextButton(onClick = onPasteNewLink) {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp), tint = AmberExpired)
                                Spacer(Modifier.width(4.dp))
                                Text("Change Link", color = AmberExpired)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onRequestDelete) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = CoralError, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (task.status == DownloadStatus.COMPLETED) "Delete File" else "Remove", color = CoralError)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}
