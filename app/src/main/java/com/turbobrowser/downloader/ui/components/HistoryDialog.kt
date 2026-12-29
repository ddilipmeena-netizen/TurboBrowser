package com.turbobrowser.downloader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.sp
import com.turbobrowser.downloader.browser.RedirectGuard
import com.turbobrowser.downloader.data.model.HistoryEntity
import com.turbobrowser.downloader.ui.theme.AmberExpired
import com.turbobrowser.downloader.ui.theme.CoralError
import com.turbobrowser.downloader.ui.theme.CyanTurbo
import com.turbobrowser.downloader.ui.theme.EmeraldDone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TabHistoryEntry(
    val index: Int,
    val title: String,
    val url: String,
    val domain: String?,
    val isCurrent: Boolean,
    val isMainSite: Boolean
)

private enum class HistoryTabMode { THIS_TAB, ALL_HISTORY }

@Composable
fun HistoryDialog(
    initialShowThisTab: Boolean,
    mainSiteDomain: String?,
    tabEntries: List<TabHistoryEntry>,
    allHistory: List<HistoryEntity>,
    onDismiss: () -> Unit,
    onJumpToTabIndex: (Int) -> Unit,
    onOpenUrl: (String) -> Unit,
    onBlockDomain: (String) -> Unit,
    onDeleteHistoryEntry: (Long) -> Unit,
    onClearAllHistory: () -> Unit
) {
    var mode by remember {
        mutableStateOf(
            if (initialShowThisTab && tabEntries.isNotEmpty()) HistoryTabMode.THIS_TAB
            else HistoryTabMode.ALL_HISTORY
        )
    }
    var query by remember { mutableStateOf("") }
    val timeFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    val filteredHistory = remember(allHistory, query) {
        if (query.isBlank()) allHistory
        else {
            val q = query.trim().lowercase()
            allHistory.filter {
                it.title.lowercase().contains(q) ||
                    it.url.lowercase().contains(q) ||
                    it.domain.lowercase().contains(q)
            }
        }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = CyanTurbo)
                    Spacer(Modifier.width(8.dp))
                    Text("History")
                }
                if (mode == HistoryTabMode.ALL_HISTORY && allHistory.isNotEmpty()) {
                    TextButton(onClick = onClearAllHistory) {
                        Text("Clear All", color = CoralError, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == HistoryTabMode.THIS_TAB,
                        onClick = { mode = HistoryTabMode.THIS_TAB },
                        label = { Text("This Tab (${tabEntries.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanTurbo.copy(alpha = 0.2f),
                            selectedLabelColor = CyanTurbo
                        )
                    )
                    FilterChip(
                        selected = mode == HistoryTabMode.ALL_HISTORY,
                        onClick = { mode = HistoryTabMode.ALL_HISTORY },
                        label = { Text("All (${allHistory.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanTurbo.copy(alpha = 0.2f),
                            selectedLabelColor = CyanTurbo
                        )
                    )
                }

                Spacer(Modifier.height(8.dp))

                when (mode) {
                    HistoryTabMode.THIS_TAB -> {
                        if (tabEntries.isEmpty()) {
                            Text(
                                "No pages visited in this tab yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 20.dp)
                            )
                        } else {
                            if (!mainSiteDomain.isNullOrBlank()) {
                                Text(
                                    "Main site: $mainSiteDomain • Tap any row to jump directly past redirects",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldDone
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 320.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(tabEntries, key = { "${it.index}_${it.url}" }) { entry ->
                                    val rowBg = when {
                                        entry.isCurrent -> CyanTurbo.copy(alpha = 0.16f)
                                        entry.isMainSite -> EmeraldDone.copy(alpha = 0.12f)
                                        else -> MaterialTheme.colorScheme.secondaryContainer
                                    }
                                    Surface(
                                        color = rowBg,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onJumpToTabIndex(entry.index)
                                                onDismiss()
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when {
                                                            entry.isMainSite -> EmeraldDone.copy(alpha = 0.2f)
                                                            entry.isCurrent -> CyanTurbo.copy(alpha = 0.2f)
                                                            else -> AmberExpired.copy(alpha = 0.16f)
                                                        }
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (entry.isMainSite) Icons.Rounded.Home else Icons.Rounded.Language,
                                                    contentDescription = null,
                                                    tint = when {
                                                        entry.isMainSite -> EmeraldDone
                                                        entry.isCurrent -> CyanTurbo
                                                        else -> AmberExpired
                                                    },
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        entry.title.ifBlank { entry.domain ?: entry.url },
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (entry.isMainSite) {
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            "MAIN",
                                                            fontSize = 8.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = EmeraldDone
                                                        )
                                                    } else if (entry.isCurrent) {
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            "NOW",
                                                            fontSize = 8.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = CyanTurbo
                                                        )
                                                    }
                                                }
                                                Text(
                                                    entry.url,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (!entry.isMainSite && !entry.domain.isNullOrBlank()) {
                                                IconButton(
                                                    onClick = {
                                                        val host = RedirectGuard.extractHost(entry.url) ?: entry.domain
                                                        onBlockDomain(host)
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Block,
                                                        contentDescription = "Block redirect domain",
                                                        tint = CoralError,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HistoryTabMode.ALL_HISTORY -> {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Search history or site") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        if (filteredHistory.isEmpty()) {
                            Text(
                                if (allHistory.isEmpty()) "No saved history yet. (Incognito visits are never recorded.)"
                                else "No matching history entries.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 300.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(filteredHistory, key = { it.id }) { item ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onOpenUrl(item.url)
                                                onDismiss()
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    item.title.ifBlank { item.domain },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${item.domain} • ${timeFormat.format(Date(item.visitedAt))}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color(0xFF94A3B8),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteHistoryEntry(item.id) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = CyanTurbo) }
        }
    )
}
