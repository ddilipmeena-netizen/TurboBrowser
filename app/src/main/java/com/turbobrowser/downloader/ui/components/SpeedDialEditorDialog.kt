package com.turbobrowser.downloader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.turbobrowser.downloader.data.model.DefaultSpeedDial
import com.turbobrowser.downloader.data.model.SpeedDialEntity
import com.turbobrowser.downloader.ui.theme.CyanTurbo

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeedDialEditorDialog(
    existing: SpeedDialEntity?,
    initialTitle: String = "",
    initialUrl: String = "",
    onDismiss: () -> Unit,
    onSave: (title: String, url: String, colorHex: Long) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var title by remember(existing?.id, initialTitle) { mutableStateOf(existing?.title ?: initialTitle) }
    var url by remember(existing?.id, initialUrl) { mutableStateOf(existing?.url ?: initialUrl) }
    var selectedColor by remember(existing?.id) {
        mutableLongStateOf(existing?.colorHex ?: DefaultSpeedDial.PRESET_COLORS.first())
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Language, contentDescription = null, tint = Color(selectedColor))
                Spacer(Modifier.width(8.dp))
                Text(if (existing == null) "Add Speed Dial Site" else "Edit Speed Dial Site")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Website name") },
                    placeholder = { Text("e.g. YouTube, Reddit, News") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Website URL") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Icon color", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DefaultSpeedDial.PRESET_COLORS.forEach { hex ->
                        val isSelected = selectedColor == hex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (isSelected) Modifier.border(2.5.dp, Color.White, CircleShape)
                                    else Modifier
                                )
                                .clickable { selectedColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "Selected color",
                                    tint = Color(0xFF0A1124),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                if (existing != null && onDelete != null) {
                    Spacer(Modifier.height(2.dp))
                    TextButton(onClick = onDelete) {
                        Text("Delete shortcut", color = Color(0xFFF87171))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, url, selectedColor) },
                enabled = url.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanTurbo)
            ) {
                Text(if (existing == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
