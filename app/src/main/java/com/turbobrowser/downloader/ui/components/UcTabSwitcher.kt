package com.turbobrowser.downloader.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import kotlinx.coroutines.delay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbobrowser.downloader.browser.RedirectGuard
import com.turbobrowser.downloader.data.model.SpeedDialEntity
import com.turbobrowser.downloader.ui.BrowserTab
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * Full-screen UC Browser-inspired horizontal card carousel tab switcher:
 * - Dark charcoal backdrop with peeking neighboring tab cards
 * - Live WebView screenshot thumbnails (or mini Home/Incognito card preview)
 * - Swipe up on any card OR tap the centered bottom X to close
 * - Bottom bar: Incognito filter/new | Orange '+' FAB | Return/Undo arrow
 * - Thin scroll indicator track and overflow menu (⋮) with Undo & Close All
 */
@Composable
fun UcTabSwitcher(
    tabs: List<BrowserTab>,
    activeTabId: String,
    speedDialItems: List<SpeedDialEntity>,
    tabPreviews: Map<String, Bitmap>,
    lastClosedTab: BrowserTab?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (incognito: Boolean) -> Unit,
    onCloseAllIncognito: () -> Unit,
    onCloseAllTabs: () -> Unit,
    onUndoCloseTab: () -> Unit,
    onDismiss: () -> Unit
) {
    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    var filterIncognito by remember { mutableStateOf(activeTab?.isIncognito == true) }
    var showOverflow by remember { mutableStateOf(false) }

    val incognitoCount = tabs.count { it.isIncognito }
    val normalCount = tabs.size - incognitoCount

    // Automatically exit incognito filter if last incognito tab was closed
    LaunchedEffect(incognitoCount) {
        if (filterIncognito && incognitoCount == 0) {
            filterIncognito = false
        }
    }

    val visibleTabs = remember(tabs, filterIncognito) {
        if (filterIncognito) tabs.filter { it.isIncognito }
        else tabs.filterNot { it.isIncognito }.ifEmpty { tabs }
    }

    val initialIndex = remember(visibleTabs, activeTabId) {
        visibleTabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
    }

    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { visibleTabs.size }
    )

    // Keep pager page index in bounds if tabs are removed
    LaunchedEffect(visibleTabs.size) {
        if (visibleTabs.isNotEmpty() && pagerState.currentPage >= visibleTabs.size) {
            pagerState.animateScrollToPage((visibleTabs.size - 1).coerceAtLeast(0))
        }
    }

    val backdropColor = if (filterIncognito) Color(0xFF1D152C) else Color(0xFF2B2B2B)
    val accentOrange = Color(0xFFFF9800)
    val accentPurple = Color(0xFFC084FC)
    val currentAccent = if (filterIncognito) accentPurple else accentOrange

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropColor)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar: subtle tab count + overflow menu (⋮)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(currentAccent)
                    )
                    Text(
                        text = if (filterIncognito) {
                            "$incognitoCount Incognito"
                        } else {
                            "$normalCount Tab${if (normalCount == 1) "" else "s"}"
                        },
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!filterIncognito && incognitoCount > 0) {
                        Surface(
                            color = accentPurple.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.clickable { filterIncognito = true }
                        ) {
                            Text(
                                text = "$incognitoCount Private",
                                color = accentPurple,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    } else if (filterIncognito && normalCount > 0) {
                        Surface(
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.clickable { filterIncognito = false }
                        ) {
                            Text(
                                text = "$normalCount Normal",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Box {
                    IconButton(onClick = { showOverflow = true }) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "Tab options",
                            tint = Color.White
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflow,
                        onDismissRequest = { showOverflow = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("New Tab") },
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            onClick = {
                                showOverflow = false
                                onNewTab(false)
                                onDismiss()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("New Incognito Tab") },
                            leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null) },
                            onClick = {
                                showOverflow = false
                                onNewTab(true)
                                onDismiss()
                            }
                        )
                        if (lastClosedTab != null) {
                            DropdownMenuItem(
                                text = { Text("Reopen Closed Tab") },
                                leadingIcon = { Icon(Icons.Rounded.Restore, contentDescription = null) },
                                onClick = {
                                    showOverflow = false
                                    onUndoCloseTab()
                                }
                            )
                        }
                        if (incognitoCount > 0) {
                            DropdownMenuItem(
                                text = { Text("Close Incognito Tabs") },
                                leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = Color(0xFF9333EA)) },
                                onClick = {
                                    showOverflow = false
                                    onCloseAllIncognito()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Close All Tabs", color = Color(0xFFEF4444)) },
                            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Color(0xFFEF4444)) },
                            onClick = {
                                showOverflow = false
                                onCloseAllTabs()
                                onDismiss()
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Horizontal Card Carousel (peeks neighboring tabs just like screenshot!)
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 46.dp),
                pageSpacing = 16.dp,
                key = { page -> visibleTabs.getOrNull(page)?.id ?: page },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                val tab = visibleTabs.getOrNull(page) ?: return@HorizontalPager
                val isCurrent = tab.id == activeTabId
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                    .absoluteValue
                    .coerceIn(0f, 1f)
                val cardScale = 1f - (0.12f * pageOffset)
                val cardAlpha = 1f - (0.38f * pageOffset)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = cardScale
                            scaleY = cardScale
                            alpha = cardAlpha
                        }
                ) {
                    TabPreviewCard(
                        tab = tab,
                        isCurrent = isCurrent,
                        previewBitmap = tabPreviews[tab.id],
                        speedDialItems = speedDialItems,
                        onSelect = {
                            onSelectTab(tab.id)
                            onDismiss()
                        },
                        onClose = { onCloseTab(tab.id) }
                    )
                }
            }

            // Thin horizontal scroll indicator line below cards (glides smoothly while swiping)
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 64.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                val total = visibleTabs.size.coerceAtLeast(1)
                val fraction = 1f / total
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    val smoothPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                        .coerceIn(0f, (total - 1).toFloat())
                    val progressOffset = smoothPage * fraction
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (progressOffset > 0.001f) {
                            Spacer(modifier = Modifier.weight(progressOffset))
                        }
                        Box(
                            modifier = Modifier
                                .weight(fraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(1.dp))
                                .background(Color.White.copy(alpha = 0.9f))
                        )
                        val remaining = (1f - progressOffset - fraction).coerceAtLeast(0f)
                        if (remaining > 0.001f) {
                            Spacer(modifier = Modifier.weight(remaining))
                        }
                    }
                }
            }

            // Optional floating Undo pill right after closing a tab
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = lastClosedTab != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    lastClosedTab?.let { closed ->
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(20.dp),
                            shadowElevation = 4.dp,
                            modifier = Modifier.clickable { onUndoCloseTab() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Restore,
                                    contentDescription = null,
                                    tint = Color(0xFF1F2329),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Undo close: ${closed.title.take(18)}",
                                    color = Color(0xFF1F2329),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Bottom 3-action Bar: Incognito Mask | Vibrant Orange '+' FAB | Return Arrow (↩)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Incognito toggle / new Incognito tab
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (filterIncognito) accentPurple.copy(alpha = 0.25f)
                            else Color.Transparent
                        )
                        .clickable {
                            if (incognitoCount > 0) {
                                filterIncognito = !filterIncognito
                            } else {
                                onNewTab(true)
                                onDismiss()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = if (filterIncognito) "Show normal tabs" else "Incognito tabs",
                        tint = if (filterIncognito || incognitoCount > 0) accentPurple else Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                    if (incognitoCount > 0 && !filterIncognito) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = (-6).dp, y = 8.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(accentPurple)
                        )
                    }
                }

                // Vibrant orange '+' New Tab button (matches screenshot!)
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (filterIncognito) listOf(Color(0xFF9333EA), Color(0xFFC084FC))
                                else listOf(Color(0xFFFFA93A), Color(0xFFFF8A1F))
                            )
                        )
                        .clickable {
                            onNewTab(filterIncognito)
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = if (filterIncognito) "New Incognito tab" else "New tab",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                // Return arrow (↩) back to active tab
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Return to browser",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TabPreviewCard(
    tab: BrowserTab,
    isCurrent: Boolean,
    previewBitmap: Bitmap?,
    speedDialItems: List<SpeedDialEntity>,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val isHome = tab.url == BrowserTab.HOME_URL
    var dragOffsetY by remember(tab.id) { mutableFloatStateOf(0f) }
    var isClosing by remember(tab.id) { mutableStateOf(false) }

    val targetY = if (isClosing) -950f else dragOffsetY
    val animatedOffsetY by animateFloatAsState(
        targetValue = targetY,
        animationSpec = tween(
            durationMillis = if (isClosing) 230 else 140,
            easing = FastOutSlowInEasing
        ),
        label = "tabDragY"
    )
    val closeScale by animateFloatAsState(
        targetValue = if (isClosing) 0.78f else 1f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "tabCloseScale"
    )
    val closeAlpha by animateFloatAsState(
        targetValue = if (isClosing) 0f else (1f - abs(dragOffsetY) / 420f).coerceIn(0.25f, 1f),
        animationSpec = tween(durationMillis = if (isClosing) 200 else 120),
        label = "tabCloseAlpha"
    )
    val triggerClose: () -> Unit = {
        if (!isClosing) {
            isClosing = true
        }
    }

    LaunchedEffect(isClosing) {
        if (isClosing) {
            delay(215L)
            onClose()
        }
    }

    val titleAccent = if (tab.isIncognito) Color(0xFFC084FC) else Color(0xFFFF9800)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedOffsetY.roundToInt()) }
            .graphicsLayer {
                scaleX = closeScale
                scaleY = closeScale
                alpha = closeAlpha
            }
            .pointerInput(tab.id) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragOffsetY < -180f) {
                            triggerClose()
                        } else if (!isClosing) {
                            dragOffsetY = 0f
                        }
                    },
                    onDragCancel = {
                        if (!isClosing) dragOffsetY = 0f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (!isClosing) {
                            val next = dragOffsetY + dragAmount
                            if (next <= 24f) {
                                dragOffsetY = next
                            }
                        }
                    }
                )
            }
    ) {
        // Title header above card (matches screenshot!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isCurrent || isHome || tab.isIncognito) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(titleAccent)
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = when {
                    isHome && tab.isIncognito -> "Incognito"
                    isHome -> "TurboBrowser"
                    else -> tab.title.ifBlank { RedirectGuard.extractHost(tab.url) ?: tab.url }
                },
                color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.78f),
                fontSize = 14.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        // Preview Card Container
        Surface(
            color = if (tab.isIncognito) Color(0xFF1F1634) else Color.White,
            shape = RoundedCornerShape(10.dp),
            shadowElevation = if (isCurrent) 14.dp else 6.dp,
            border = when {
                tab.isIncognito && isCurrent -> BorderStroke(1.5.dp, Color(0xFFC084FC).copy(alpha = 0.7f))
                isCurrent -> BorderStroke(1.5.dp, Color(0xFFFF9800).copy(alpha = 0.55f))
                else -> null
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clickable { onSelect() }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Mini top address bar inside preview card (matches screenshot!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (tab.isIncognito) Color(0xFF2B1F47) else Color(0xFFF3F4F6))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (tab.isIncognito) Icons.Rounded.VisibilityOff else Icons.Rounded.Language,
                            contentDescription = null,
                            tint = if (tab.isIncognito) Color(0xFFC084FC) else Color(0xFF6B7280),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isHome) "Search or Enter URL" else (RedirectGuard.extractHost(tab.url) ?: tab.url),
                            color = if (tab.isIncognito) Color.White.copy(alpha = 0.85f) else Color(0xFF374151),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = if (tab.isIncognito) Color.White.copy(alpha = 0.5f) else Color(0xFF9CA3AF),
                            modifier = Modifier.size(12.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.StarOutline,
                            contentDescription = null,
                            tint = if (tab.isIncognito) Color.White.copy(alpha = 0.5f) else Color(0xFF9CA3AF),
                            modifier = Modifier.size(12.dp)
                        )
                    }

                    // Card body: live screenshot bitmap OR mini Home replica OR placeholder
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            previewBitmap != null && !previewBitmap.isRecycled && !isHome -> {
                                Image(
                                    bitmap = previewBitmap.asImageBitmap(),
                                    contentDescription = tab.title,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            isHome && !tab.isIncognito -> {
                                MiniHomePreview(speedDialItems = speedDialItems)
                            }
                            isHome && tab.isIncognito -> {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFC084FC).copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.VisibilityOff,
                                            contentDescription = null,
                                            tint = Color(0xFFC084FC),
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "Incognito Tab",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        "Private browsing",
                                        color = Color.White.copy(alpha = 0.6f),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            else -> {
                                val host = RedirectGuard.extractHost(tab.url) ?: "Web"
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0xFF2196F3).copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = host.firstOrNull()?.uppercase() ?: "?",
                                            color = Color(0xFF2196F3),
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = tab.title.ifBlank { host },
                                        color = if (tab.isIncognito) Color.White else Color(0xFF1F2329),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = host,
                                        color = Color(0xFF6B7280),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom centered translucent dark overlay strip with crisp white '✕' (matches screenshot!)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(40.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.6f))
                            )
                        )
                        .clickable { triggerClose() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close tab",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniHomePreview(speedDialItems: List<SpeedDialEntity>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Mini search pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(Color(0xFFF3F4F6))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("G  Search or URL", fontSize = 10.sp, color = Color(0xFF4285F4), fontWeight = FontWeight.Bold)
            Icon(Icons.Rounded.Mic, contentDescription = null, tint = Color(0xFF6B7280), modifier = Modifier.size(13.dp))
        }

        // Mini Speed Dial grid (4 columns x 2 rows)
        val previewTiles = speedDialItems.take(8).chunked(4)
        previewTiles.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                for (i in 0 until 4) {
                    val item = row.getOrNull(i)
                    if (item != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(item.colorHex)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = item.title.firstOrNull()?.uppercase() ?: "?",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = item.title,
                                fontSize = 8.sp,
                                color = Color(0xFF374151),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // Subtle placeholder lines hinting at Most Visited / News below
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Text("Latest News", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F2329))
            repeat(3) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (it == 2) 0.7f else 1f)
                        .height(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFF3F4F6))
                )
            }
        }
    }
}
