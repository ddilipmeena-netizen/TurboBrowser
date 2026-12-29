package com.turbobrowser.downloader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.turbobrowser.downloader.data.model.DownloadTaskEntity
import com.turbobrowser.downloader.engine.RefreshValidationResult
import com.turbobrowser.downloader.ui.PendingDownloadConfirmation
import com.turbobrowser.downloader.ui.PendingRefreshDecision
import com.turbobrowser.downloader.ui.theme.AmberExpired
import com.turbobrowser.downloader.ui.theme.CoralError
import com.turbobrowser.downloader.ui.theme.CyanTurbo
import com.turbobrowser.downloader.ui.theme.EmeraldDone
import com.turbobrowser.downloader.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectionCountSelector(
    connections: Int,
    onConnectionsChange: (Int) -> Unit
) {
    val presets = listOf(1, 4, 8, 16, 24, 32)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = CyanTurbo,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Parallel Connections", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "$connections threads",
                style = MaterialTheme.typography.titleMedium,
                color = CyanTurbo
            )
        }
        Spacer(Modifier.height(6.dp))
        var sliderVal by remember(connections) { mutableFloatStateOf(connections.toFloat()) }
        Slider(
            value = sliderVal,
            onValueChange = {
                sliderVal = it
                onConnectionsChange(it.toInt().coerceIn(1, 32))
            },
            valueRange = 1f..32f,
            colors = SliderDefaults.colors(thumbColor = CyanTurbo, activeTrackColor = CyanTurbo)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            presets.forEach { preset ->
                FilterChip(
                    selected = connections == preset,
                    onClick = { onConnectionsChange(preset) },
                    label = { Text("${preset}x") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanTurbo.copy(alpha = 0.2f),
                        selectedLabelColor = CyanTurbo
                    )
                )
            }
        }
    }
}

@Composable
fun ConfirmDownloadDialog(
    pending: PendingDownloadConfirmation,
    defaultConnections: Int,
    onDismiss: () -> Unit,
    onConfirm: (fileName: String, connections: Int, sourcePageUrl: String?) -> Unit
) {
    var fileName by remember(pending.url) { mutableStateOf(pending.suggestedFileName) }
    var userEditedName by remember(pending.url) { mutableStateOf(false) }
    var connections by remember(defaultConnections) { mutableStateOf(defaultConnections) }
    var pageUrl by remember(pending.url) { mutableStateOf(pending.pageUrl.orEmpty()) }

    androidx.compose.runtime.LaunchedEffect(pending.suggestedFileName) {
        if (!userEditedName && pending.suggestedFileName.isNotBlank()) {
            fileName = pending.suggestedFileName
        }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = CyanTurbo)
                Spacer(Modifier.width(8.dp))
                Text("Fast Download")
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (pending.contentLength > 0L) {
                    Text(
                        "Size: ${Formatters.formatBytes(pending.contentLength)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanTurbo
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = fileName,
                    onValueChange = {
                        userEditedName = true
                        fileName = it
                    },
                    label = { Text("File name") },
                    supportingText = if (pending.isResolvingName) {
                        { Text("Finding real file name from server…", color = CyanTurbo) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pageUrl,
                    onValueChange = { pageUrl = it },
                    label = { Text("Source page URL (for link refresh)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                ConnectionCountSelector(
                    connections = connections,
                    onConnectionsChange = { connections = it }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "If this link expires later, tap 'Refresh in Browser' to grab a fresh URL and resume without losing progress.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        fileName.ifBlank { pending.suggestedFileName },
                        connections,
                        pageUrl.takeIf { it.isNotBlank() }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyanTurbo)
            ) {
                Text("Download Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AddDownloadDialog(
    defaultConnections: Int,
    onDismiss: () -> Unit,
    onAdd: (url: String, fileName: String?, pageUrl: String?, connections: Int, referer: String?, cookies: String?) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var pageUrl by remember { mutableStateOf("") }
    var referer by remember { mutableStateOf("") }
    var cookies by remember { mutableStateOf("") }
    var connections by remember(defaultConnections) { mutableStateOf(defaultConnections) }
    var showAdvanced by remember { mutableStateOf(false) }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        onDismissRequest = onDismiss,
        title = { Text("New Multi-Connection Download") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Download URL (http/https)") },
                    placeholder = { Text("https://example.com/file.zip") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Custom file name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pageUrl,
                    onValueChange = { pageUrl = it },
                    label = { Text("Source page URL (optional)") },
                    placeholder = { Text("Saved so expired links can be refreshed") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                ConnectionCountSelector(
                    connections = connections,
                    onConnectionsChange = { connections = it }
                )
                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(if (showAdvanced) "Hide Headers" else "Advanced Headers (Referer / Cookie)")
                }
                if (showAdvanced) {
                    OutlinedTextField(
                        value = referer,
                        onValueChange = { referer = it },
                        label = { Text("Referer header (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = cookies,
                        onValueChange = { cookies = it },
                        label = { Text("Cookie header (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAdd(
                        url,
                        fileName.takeIf { it.isNotBlank() },
                        pageUrl.takeIf { it.isNotBlank() },
                        connections,
                        referer.takeIf { it.isNotBlank() },
                        cookies.takeIf { it.isNotBlank() }
                    )
                },
                enabled = url.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanTurbo)
            ) {
                Text("Start Download")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PasteRefreshLinkDialog(
    task: DownloadTaskEntity,
    downloadedPercent: Int,
    onDismiss: () -> Unit,
    onValidate: (newUrl: String, referer: String?, cookies: String?) -> Unit
) {
    var newUrl by remember { mutableStateOf("") }
    var referer by remember { mutableStateOf(task.referer.orEmpty()) }
    var cookies by remember { mutableStateOf(task.cookies.orEmpty()) }
    var showHeaders by remember { mutableStateOf(false) }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Link, contentDescription = null, tint = AmberExpired)
                Spacer(Modifier.width(8.dp))
                Text("Refresh Expired Link")
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    task.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Saved progress: $downloadedPercent% (${Formatters.formatBytes(task.downloadedBytes)} / ${Formatters.formatBytes(task.totalBytes)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberExpired
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = newUrl,
                    onValueChange = { newUrl = it },
                    label = { Text("Paste fresh download link") },
                    placeholder = { Text("https://...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = { showHeaders = !showHeaders }) {
                    Text(if (showHeaders) "Hide Headers" else "Update Referer / Cookie (Optional)")
                }
                if (showHeaders) {
                    OutlinedTextField(
                        value = referer,
                        onValueChange = { referer = it },
                        label = { Text("Referer") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = cookies,
                        onValueChange = { cookies = it },
                        label = { Text("Cookie") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "TurboBrowser will verify the file size and ETag before resuming so your downloaded bytes are never corrupted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onValidate(
                        newUrl,
                        referer.takeIf { it.isNotBlank() },
                        cookies.takeIf { it.isNotBlank() }
                    )
                },
                enabled = newUrl.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AmberExpired)
            ) {
                Text("Verify & Resume")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ConfirmRefreshMatchDialog(
    decision: PendingRefreshDecision,
    onDismiss: () -> Unit,
    onResume: (restartFromZero: Boolean) -> Unit
) {
    val validation = decision.validation
    when (validation) {
        is RefreshValidationResult.Compatible -> {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                onDismissRequest = onDismiss,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldDone)
                        Spacer(Modifier.width(8.dp))
                        Text("Link Verified")
                    }
                },
                text = {
                    Column {
                        Text(validation.note, color = EmeraldDone, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "File: ${decision.task.fileName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Resuming from ${Formatters.formatBytes(decision.task.downloadedBytes)} / ${Formatters.formatBytes(decision.task.totalBytes)} using ${decision.task.maxConnections} connections.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onResume(false) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldDone)
                    ) {
                        Text("Resume Download")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            )
        }
        is RefreshValidationResult.Mismatch -> {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                onDismissRequest = onDismiss,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberExpired)
                        Spacer(Modifier.width(8.dp))
                        Text("File Mismatch Detected")
                    }
                },
                text = {
                    Column {
                        Text(validation.reason, color = AmberExpired)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Resuming with a different file would corrupt it. You can cancel and try another link, or restart from 0% with this new file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onResume(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = CoralError)
                    ) {
                        Text("Restart from 0%")
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = onDismiss) { Text("Cancel") }
                }
            )
        }
        is RefreshValidationResult.NoRangeSupport -> {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                onDismissRequest = onDismiss,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberExpired)
                        Spacer(Modifier.width(8.dp))
                        Text("No Resume Support")
                    }
                },
                text = { Text(validation.reason) },
                confirmButton = {
                    Button(onClick = { onResume(true) }) { Text("Restart from 0%") }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            )
        }
        is RefreshValidationResult.StillExpired -> {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                onDismissRequest = onDismiss,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CoralError)
                        Spacer(Modifier.width(8.dp))
                        Text("Link Still Expired")
                    }
                },
                text = { Text(validation.reason) },
                confirmButton = {
                    Button(onClick = onDismiss) { Text("OK") }
                }
            )
        }
        is RefreshValidationResult.NetworkError -> {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                onDismissRequest = onDismiss,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CoralError)
                        Spacer(Modifier.width(8.dp))
                        Text("Couldn't Verify Link")
                    }
                },
                text = { Text(validation.message) },
                confirmButton = {
                    Button(onClick = onDismiss) { Text("OK") }
                }
            )
        }
    }
}

@Composable
fun ExpiredLinkRedirectDialog(
    fileName: String,
    reason: String,
    sourcePageUrl: String?,
    downloadedPercent: Int,
    downloadedLabel: String,
    retriesAttempted: Int,
    isHardExpiry: Boolean,
    onOpenSourceSite: () -> Unit,
    onPasteNewLink: () -> Unit,
    onRetryAgain: () -> Unit,
    onDismiss: () -> Unit
) {
    val host = remember(sourcePageUrl) {
        sourcePageUrl?.takeIf { it.isNotBlank() }?.let { url ->
            runCatching {
                com.turbobrowser.downloader.browser.RedirectGuard.extractHost(url)
                    ?: url.removePrefix("https://").removePrefix("http://").substringBefore('/')
            }.getOrNull()
        }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = AmberExpired,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isHardExpiry) "Download Link Expired" else "Download Retries Failed",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (downloadedPercent > 0 || downloadedLabel.isNotBlank()) {
                    Text(
                        text = if (downloadedLabel.isNotBlank()) {
                            "Progress safely saved: $downloadedPercent% ($downloadedLabel)"
                        } else {
                            "Progress safely saved: $downloadedPercent%"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldDone,
                        fontWeight = FontWeight.Medium
                    )
                }
                val retrySuffix = if (retriesAttempted > 0) {
                    " • Retried $retriesAttempted ${if (retriesAttempted == 1) "time" else "times"}"
                } else ""
                Text(
                    text = "$reason$retrySuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                if (!host.isNullOrBlank()) {
                    Text(
                        text = "Open $host in the browser to grab a fresh download link and resume right where you left off?",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text(
                        text = "No source website was saved for this download. Paste a fresh link to resume from saved progress.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            if (!sourcePageUrl.isNullOrBlank()) {
                Button(
                    onClick = onOpenSourceSite,
                    colors = ButtonDefaults.buttonColors(containerColor = AmberExpired)
                ) {
                    Text("Open Site & Refresh")
                }
            } else {
                Button(
                    onClick = onPasteNewLink,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanTurbo)
                ) {
                    Text("Paste New Link")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onRetryAgain) {
                    Text("Retry")
                }
                TextButton(onClick = onDismiss) {
                    Text("Later")
                }
            }
        }
    )
}

