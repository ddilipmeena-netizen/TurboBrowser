package com.turbobrowser.downloader.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbobrowser.downloader.ui.theme.LocalTurboPalette
import com.turbobrowser.downloader.util.Formatters

/**
 * UC Browser-inspired slide-up bottom menu drawer matching the user's reference screenshot.
 */
@Composable
fun UcMenuDrawer(
    isIncognito: Boolean,
    isHome: Boolean,
    isBookmarked: Boolean,
    isInSpeedDial: Boolean,
    nightMode: Boolean,
    adBlockEnabled: Boolean,
    redirectGuardEnabled: Boolean,
    currentSiteHost: String?,
    isDesktopForSite: Boolean,
    totalBlockedAds: Int,
    totalDownloadedBytes: Long,
    activeDownloadsCount: Int,
    expiredDownloadsCount: Int,
    onDismiss: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenIncognito: () -> Unit,
    onOpenTools: () -> Unit,
    onToggleBookmark: () -> Unit,
    onAddToSpeedDial: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleDesktopForSite: () -> Unit,
    onRefresh: () -> Unit,
    onToggleAdBlock: () -> Unit,
    onShare: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearIncognitoOrExit: () -> Unit
) {
    val palette = LocalTurboPalette.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = if (isIncognito) palette.incognitoSurface else palette.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 6.dp)
            ) {
                // Header Row: Avatar + Title + Saved/Blocked Ring Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        if (isIncognito) listOf(Color(0xFF9333EA), Color(0xFFC084FC))
                                        else listOf(Color(0xFFFF7A3D), Color(0xFFFFA94D))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isIncognito) Icons.Rounded.VisibilityOff else Icons.Rounded.Person,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (isIncognito) "Incognito Mode" else "TurboBrowser",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isIncognito) Color.White else palette.textPrimary
                            )
                            Text(
                                text = if (isIncognito) "Private session" else "Ad Block ${if (adBlockEnabled) "ON" else "OFF"} • Guard ${if (redirectGuardEnabled) "ON" else "OFF"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    // Data / Ads Blocked Ring Pill
                    Surface(
                        color = if (isIncognito) palette.incognitoCard else palette.elevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.clickable { onOpenDownloads() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val ringColor = if (totalBlockedAds > 0) Color(0xFF2196F3) else Color(0xFF00BFA5)
                            val sweep = if (totalBlockedAds > 0) 240f else 180f
                            Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                                Canvas(modifier = Modifier.size(26.dp)) {
                                    drawCircle(
                                        color = ringColor.copy(alpha = 0.2f),
                                        style = Stroke(width = 5f)
                                    )
                                    drawArc(
                                        color = ringColor,
                                        startAngle = -90f,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        style = Stroke(width = 5f, cap = StrokeCap.Round)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ringColor)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (totalDownloadedBytes > 0L) Formatters.formatBytes(totalDownloadedBytes) else "$totalBlockedAds ads",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isIncognito) Color.White else Color(0xFF2196F3)
                                )
                                Text(
                                    text = if (totalDownloadedBytes > 0L) "Downloaded" else "Blocked",
                                    fontSize = 10.sp,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Row 1: 5 Colorful Circle Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CircleMenuAction(
                        icon = Icons.Rounded.Bookmark,
                        label = "Bookmarks",
                        circleColor = Color(0xFF00C9A7),
                        textColor = if (isIncognito) Color.White else palette.textPrimary,
                        onClick = { onDismiss(); onOpenBookmarks() }
                    )
                    CircleMenuAction(
                        icon = Icons.Rounded.History,
                        label = "History",
                        circleColor = Color(0xFFFFC107),
                        textColor = if (isIncognito) Color.White else palette.textPrimary,
                        onClick = { onDismiss(); onOpenHistory() }
                    )
                    CircleMenuAction(
                        icon = Icons.Rounded.Download,
                        label = "Downloads",
                        circleColor = Color(0xFF3B82F6),
                        textColor = if (isIncognito) Color.White else palette.textPrimary,
                        badgeCount = if (expiredDownloadsCount > 0) expiredDownloadsCount else activeDownloadsCount,
                        badgeColor = if (expiredDownloadsCount > 0) Color(0xFFF59E0B) else Color(0xFFEF4444),
                        onClick = { onDismiss(); onOpenDownloads() }
                    )
                    CircleMenuAction(
                        icon = Icons.Rounded.VisibilityOff,
                        label = "Incognito",
                        circleColor = Color(0xFFEC4899),
                        textColor = if (isIncognito) Color.White else palette.textPrimary,
                        onClick = { onDismiss(); onOpenIncognito() }
                    )
                    CircleMenuAction(
                        icon = Icons.Rounded.Build,
                        label = "Tools",
                        circleColor = Color(0xFF8B5CF6),
                        textColor = if (isIncognito) Color.White else palette.textPrimary,
                        onClick = { onDismiss(); onOpenTools() }
                    )
                }

                Spacer(Modifier.height(20.dp))

                // Row 2: 5 Clean Outline Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    OutlineMenuAction(
                        icon = if (isBookmarked) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        label = if (isBookmarked) "Saved" else "Add\nBookmark",
                        enabled = !isHome && !isIncognito,
                        iconTint = if (isBookmarked) Color(0xFFF59E0B) else if (isIncognito) Color.White else palette.textPrimary,
                        textColor = if (isIncognito) Color.White.copy(alpha = 0.85f) else palette.textSecondary,
                        onClick = { onToggleBookmark(); onDismiss() }
                    )
                    OutlineMenuAction(
                        icon = if (nightMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        label = if (nightMode) "Day" else "Night",
                        enabled = true,
                        iconTint = if (nightMode) Color(0xFFFBBF24) else if (isIncognito) Color.White else palette.textPrimary,
                        textColor = if (isIncognito) Color.White.copy(alpha = 0.85f) else palette.textSecondary,
                        onClick = { onToggleNightMode() }
                    )
                    OutlineMenuAction(
                        icon = Icons.Rounded.Refresh,
                        label = "Refresh",
                        enabled = !isHome,
                        iconTint = if (isIncognito) Color.White else palette.textPrimary,
                        textColor = if (isIncognito) Color.White.copy(alpha = 0.85f) else palette.textSecondary,
                        onClick = { onRefresh(); onDismiss() }
                    )
                    OutlineMenuAction(
                        icon = Icons.Rounded.Shield,
                        label = if (adBlockEnabled) "Ad Block\nON" else "Ad Block\nOFF",
                        enabled = true,
                        iconTint = if (adBlockEnabled) Color(0xFF16A34A) else palette.textSecondary,
                        textColor = if (adBlockEnabled) Color(0xFF16A34A) else palette.textSecondary,
                        onClick = { onToggleAdBlock() }
                    )
                    OutlineMenuAction(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        enabled = !isHome,
                        iconTint = if (isIncognito) Color.White else palette.textPrimary,
                        textColor = if (isIncognito) Color.White.copy(alpha = 0.85f) else palette.textSecondary,
                        onClick = { onShare(); onDismiss() }
                    )
                }

                Spacer(Modifier.height(12.dp))
                if (!isHome && !currentSiteHost.isNullOrBlank()) {
                    Surface(
                        color = if (isIncognito) palette.incognitoCard else palette.elevated,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable {
                                onAddToSpeedDial()
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isInSpeedDial) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                    contentDescription = null,
                                    tint = if (isInSpeedDial) Color(0xFF16A34A) else Color(0xFFFF8A1F),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (isInSpeedDial) "In Speed Dial (Tap to Edit)" else "Add to Speed Dial",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isIncognito) Color.White else palette.textPrimary
                                    )
                                    Text(
                                        text = currentSiteHost,
                                        fontSize = 10.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = if (isInSpeedDial) "Edit" else "Add",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isInSpeedDial) Color(0xFF16A34A) else Color(0xFFFF8A1F)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = if (isIncognito) palette.incognitoCard else palette.elevated,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable { onToggleDesktopForSite() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Rounded.DesktopWindows,
                                    contentDescription = null,
                                    tint = if (isDesktopForSite) Color(0xFF2196F3) else palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (isDesktopForSite) "Desktop Mode ON" else "Desktop Mode OFF",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isIncognito) Color.White else palette.textPrimary
                                    )
                                    Text(
                                        text = currentSiteHost,
                                        fontSize = 10.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Switch(
                                checked = isDesktopForSite,
                                onCheckedChange = { onToggleDesktopForSite() }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                } else {
                    Spacer(Modifier.height(2.dp))
                }
                HorizontalDivider(color = if (isIncognito) Color.White.copy(alpha = 0.1f) else palette.divider)

                // Footer 3-icon Bar: Settings | Close Chevron | Power/Clear Incognito
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onDismiss(); onOpenSettings() }) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = if (isIncognito) Color.White else palette.textPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Close Menu",
                            tint = if (isIncognito) Color.White else palette.textPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onDismiss(); onClearIncognitoOrExit() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.PowerSettingsNew,
                            contentDescription = if (isIncognito) "Close Incognito" else "Exit app",
                            tint = if (isIncognito) Color(0xFFC084FC) else Color(0xFFEF4444),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isIncognito) "Close" else "Exit",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isIncognito) Color(0xFFC084FC) else Color(0xFFEF4444)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CircleMenuAction(
    icon: ImageVector,
    label: String,
    circleColor: Color,
    textColor: Color,
    badgeCount: Int = 0,
    badgeColor: Color = Color(0xFFEF4444),
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(circleColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OutlineMenuAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    iconTint: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) iconTint else iconTint.copy(alpha = 0.35f),
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            textAlign = TextAlign.Center,
            color = if (enabled) textColor else textColor.copy(alpha = 0.4f),
            maxLines = 2
        )
    }
}
