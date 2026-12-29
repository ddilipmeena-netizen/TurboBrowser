package com.turbobrowser.downloader.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.turbobrowser.downloader.data.model.DownloadSegmentEntity
import com.turbobrowser.downloader.data.model.DownloadStatus
import com.turbobrowser.downloader.data.model.SegmentStatus
import com.turbobrowser.downloader.ui.theme.AmberExpired
import com.turbobrowser.downloader.ui.theme.CoralError
import com.turbobrowser.downloader.ui.theme.CyanTurbo
import com.turbobrowser.downloader.ui.theme.EmeraldDone

/**
 * Renders a UC Browser / IDM-style multi-connection segmented progress strip.
 * Each segment displays its exact byte-range position and downloaded fill proportionally.
 */
@Composable
fun SegmentProgressBar(
    segments: List<DownloadSegmentEntity>,
    totalBytes: Long,
    overallFraction: Float,
    taskStatus: DownloadStatus,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.secondaryContainer
    val dividerColor = MaterialTheme.colorScheme.outline
    val barColorFallback = when (taskStatus) {
        DownloadStatus.COMPLETED -> EmeraldDone
        DownloadStatus.EXPIRED -> AmberExpired
        DownloadStatus.FAILED -> CoralError
        DownloadStatus.PAUSED -> Color(0xFF60A5FA)
        else -> CyanTurbo
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(trackColor)
    ) {
        val w = size.width
        val h = size.height

        if (segments.isEmpty() || totalBytes <= 0L) {
            if (overallFraction > 0f) {
                drawRect(
                    color = barColorFallback,
                    topLeft = Offset.Zero,
                    size = Size(w * overallFraction.coerceIn(0f, 1f), h)
                )
            }
            return@Canvas
        }

        val sorted = segments.sortedBy { it.startByte }
        val total = totalBytes.toFloat()

        for (seg in sorted) {
            val segStartX = (seg.startByte.toFloat() / total) * w
            val segEndByte = if (seg.endByte >= 0L) seg.endByte + 1L else totalBytes
            val segWidth = ((segEndByte - seg.startByte).toFloat() / total) * w
            val fillBytes = (seg.currentByte - seg.startByte).coerceAtLeast(0L).toFloat()
            val fillWidth = ((fillBytes / total) * w).coerceIn(0f, segWidth)

            val segColor = when {
                taskStatus == DownloadStatus.COMPLETED || seg.status == SegmentStatus.COMPLETED -> EmeraldDone
                seg.status == SegmentStatus.EXPIRED || taskStatus == DownloadStatus.EXPIRED -> AmberExpired
                seg.status == SegmentStatus.FAILED -> CoralError
                seg.status == SegmentStatus.DOWNLOADING -> CyanTurbo
                seg.status == SegmentStatus.PAUSED -> Color(0xFF60A5FA)
                else -> Color(0xFF38BDF8)
            }

            if (fillWidth > 0f) {
                drawRect(
                    color = segColor,
                    topLeft = Offset(segStartX, 0f),
                    size = Size(fillWidth, h)
                )
            }

            // Thin divider between segments so parallel connections are visually distinct.
            if (segStartX > 1f) {
                drawLine(
                    color = dividerColor.copy(alpha = 0.9f),
                    start = Offset(segStartX, 0f),
                    end = Offset(segStartX, h),
                    strokeWidth = 1.5f
                )
            }
        }
    }
}
