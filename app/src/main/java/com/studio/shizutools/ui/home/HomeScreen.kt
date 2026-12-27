package com.studio.shizutools.ui.home

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.launch
import java.util.Locale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.ui.components.PinnedAppCard
import com.studio.shizutools.ui.components.PinnedAppOptionsBottomSheet
import com.studio.shizutools.ui.components.ShizukuGuideDialog
import com.studio.shizutools.ui.components.ShizukuStatusChip
import com.studio.shizutools.ui.components.SkeletonLoadingList
import com.studio.shizutools.ui.theme.adaptiveStatusGreen
import com.studio.shizutools.ui.theme.adaptiveStatusRed
import com.studio.shizutools.ui.theme.adaptiveStatusRedContent

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import com.studio.shizutools.service.ActiveTempSession

internal fun formatRemainingDuration(remainingSeconds: Int): String {
    val safe = remainingSeconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val secs = safe % 60
    return if (hours > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, secs)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToApps: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentPinnedApps by androidx.compose.runtime.rememberUpdatedState(uiState.pinnedApps)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var showShizukuGuide by remember { mutableStateOf(false) }
    var selectedAppForSheet by remember { mutableStateOf<AppInfo?>(null) }
    var draggingPackage by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    val fallbackItemHeightPx = remember(density) { with(density) { 80.dp.toPx() } }
    val edgeScrollThresholdPx = remember(density) { with(density) { 64.dp.toPx() } }

    selectedAppForSheet?.let { sheetApp ->
        PinnedAppOptionsBottomSheet(
            appInfo = sheetApp,
            onDismiss = { selectedAppForSheet = null },
            onTempLaunch = { viewModel.launchTemporaryMode(sheetApp) },
            onCreateShortcut = {
                val created = viewModel.createHomeShortcut(sheetApp)
                if (created) {
                    Toast.makeText(context, "Shortcut requested for ${sheetApp.appName}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Pinned shortcuts not supported by launcher", Toast.LENGTH_SHORT).show()
                }
            },
            onUnpin = {
                viewModel.togglePin(sheetApp)
                Toast.makeText(context, "${sheetApp.appName} unpinned from Home", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showShizukuGuide) {
        ShizukuGuideDialog(
            isRunning = uiState.isShizukuRunning,
            hasPermission = uiState.hasShizukuPermission,
            onRequestPermission = { viewModel.requestShizukuPermission() },
            onDismiss = { showShizukuGuide = false }
        )
    }

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Open App",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        ShizukuStatusChip(
                            isRunning = uiState.isShizukuRunning,
                            hasPermission = uiState.hasShizukuPermission,
                            onClick = { showShizukuGuide = true }
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onNavigateToApps,
                        modifier = Modifier.testTag("home_search_btn")
                    ) {
                        Icon(imageVector = Icons.Default.Search, contentDescription = "Search Apps")
                    }
                    IconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier.testTag("home_settings_btn")
                    ) {
                        Icon(imageVector = Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
                windowInsets = WindowInsets.statusBars.union(
                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                ),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            // 1. Active Temporary Launch Sessions Banner
            if (uiState.activeSessions.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    ActiveTempSessionsCard(
                        sessions = uiState.activeSessions,
                        onFreezeNow = { pkg -> viewModel.freezeNow(pkg) },
                        onFreezeAll = { viewModel.freezeNow(null) },
                        onExtendFiveMins = { pkg -> viewModel.extendTempTime(5, pkg) },
                        onKeepActive = { pkg -> viewModel.keepSessionActive(pkg) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // 2. Pinned Apps (Auto-Freeze) Header with FlowRow actions to prevent clipping on narrow screens
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Pinned Apps",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        val activeCount = uiState.pinnedApps.count { !it.isFrozen }
                        val frozenCount = uiState.pinnedApps.count { it.isFrozen }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = "${uiState.pinnedApps.size} pinned • ${activeCount}a • ${frozenCount}f",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val activeSessionsCount = uiState.activeSessions.size
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (activeSessionsCount > 0) {
                            val statusRed = adaptiveStatusRed()
                            Surface(
                                onClick = { viewModel.freezeAllActive() },
                                shape = RoundedCornerShape(10.dp),
                                color = statusRed.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, statusRed.copy(alpha = 0.4f)),
                                modifier = Modifier.testTag("btn_quick_freeze_all")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Stop,
                                        contentDescription = "Freeze All",
                                        tint = statusRed,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Freeze Active ($activeSessionsCount)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = statusRed
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = {
                                val created = viewModel.createPinnedFolderShortcut()
                                if (created) {
                                    Toast.makeText(context, "Pinned Folder shortcut requested", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Pinned shortcuts not supported by launcher", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.testTag("btn_pin_folder_shortcut")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderSpecial,
                                    contentDescription = "Pin Folder",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Pin Folder",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            // Pinned Apps List, Shimmer, or Empty State
            if (uiState.isLoading && uiState.pinnedApps.isEmpty()) {
                item {
                    SkeletonLoadingList(itemCount = 3)
                }
            } else if (uiState.pinnedApps.isEmpty()) {
                item {
                    EmptyPinnedStateCard(
                        onNavigateToApps = onNavigateToApps,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            } else {
                items(
                    items = uiState.pinnedApps,
                    key = { it.packageName },
                    contentType = { "PinnedAppItem" }
                ) { appInfo ->
                    val isDraggingThis = draggingPackage == appInfo.packageName

                    val dragHandleModifier = Modifier.pointerInput(appInfo.packageName) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggingPackage = appInfo.packageName
                                dragOffsetY = 0f
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetY += dragAmount.y
                                val currentList = currentPinnedApps
                                val currentIndex = currentList.indexOfFirst { it.packageName == draggingPackage }
                                val visiblePinnedItems = listState.layoutInfo.visibleItemsInfo.filter { item ->
                                    item.key is String && currentList.any { it.packageName == item.key }
                                }
                                val draggedItemInfo = visiblePinnedItems.firstOrNull { it.key == draggingPackage }
                                val actualItemHeightPx = (
                                    draggedItemInfo?.size?.toFloat()
                                        ?: visiblePinnedItems.takeIf { it.isNotEmpty() }
                                            ?.map { it.size }?.average()?.toFloat()
                                        ?: fallbackItemHeightPx
                                    ).coerceAtLeast(1f)

                                if (currentIndex != -1) {
                                    if (dragOffsetY > actualItemHeightPx && currentIndex < currentList.size - 1) {
                                        viewModel.movePinnedApp(currentIndex, currentIndex + 1)
                                        dragOffsetY -= actualItemHeightPx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (dragOffsetY < -actualItemHeightPx && currentIndex > 0) {
                                        viewModel.movePinnedApp(currentIndex, currentIndex - 1)
                                        dragOffsetY += actualItemHeightPx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }

                                // Edge Auto-scroll based on actual dragged item viewport bounds
                                if (draggedItemInfo != null) {
                                    val visualTop = draggedItemInfo.offset + dragOffsetY
                                    val visualBottom = visualTop + actualItemHeightPx
                                    val viewportStart = listState.layoutInfo.viewportStartOffset.toFloat()
                                    val viewportEnd = listState.layoutInfo.viewportEndOffset.toFloat()
                                    if (visualBottom > viewportEnd - edgeScrollThresholdPx && listState.canScrollForward) {
                                        coroutineScope.launch {
                                            listState.scrollBy(18f)
                                        }
                                    } else if (visualTop < viewportStart + edgeScrollThresholdPx && listState.canScrollBackward) {
                                        coroutineScope.launch {
                                            listState.scrollBy(-18f)
                                        }
                                    }
                                }
                            },
                            onDragEnd = {
                                draggingPackage = null
                                dragOffsetY = 0f
                                viewModel.onDragFinished()
                            },
                            onDragCancel = {
                                draggingPackage = null
                                dragOffsetY = 0f
                                viewModel.onDragFinished()
                            }
                        )
                    }

                    val cardTransformModifier = Modifier
                        .graphicsLayer {
                            if (isDraggingThis) {
                                translationY = dragOffsetY
                                shadowElevation = 24f
                                scaleX = 1.03f
                                scaleY = 1.03f
                            }
                        }
                        .zIndex(if (isDraggingThis) 2f else 0f)

                    PinnedAppCard(
                        appInfo = appInfo,
                        isDragging = isDraggingThis,
                        dragHandleModifier = dragHandleModifier,
                        onTempLaunch = { viewModel.launchTemporaryMode(appInfo) },
                        onMoreClick = { selectedAppForSheet = appInfo },
                        modifier = cardTransformModifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun ActiveTempSessionsCard(
    sessions: List<ActiveTempSession>,
    onFreezeNow: (String) -> Unit,
    onFreezeAll: () -> Unit,
    onExtendFiveMins: (String) -> Unit,
    onKeepActive: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val statusGreen = adaptiveStatusGreen()
    val statusRed = adaptiveStatusRed()
    val statusRedContent = adaptiveStatusRedContent()
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = statusGreen.copy(alpha = 0.12f)
        ),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, statusGreen.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.HourglassBottom,
                        contentDescription = "Active Timer",
                        tint = statusGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (sessions.size > 1) "Active Temporary Apps (${sessions.size})" else "Active Temp Mode",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = statusGreen
                    )
                }

                if (sessions.size > 1) {
                    Button(
                        onClick = onFreezeAll,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = statusRed,
                            contentColor = statusRedContent
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp).testTag("btn_freeze_all_sessions")
                    ) {
                        Text("Freeze All", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Per-session rows
            sessions.forEach { session ->
                val timeStr = formatRemainingDuration(session.remainingSeconds)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = session.appName.ifBlank { session.packageName },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = statusGreen.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = timeStr,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        color = statusGreen,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onExtendFiveMins(session.packageName) },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = statusGreen),
                                border = BorderStroke(1.dp, statusGreen.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Extend", modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("+5m", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { onKeepActive(session.packageName) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Keep", fontSize = 10.sp)
                            }

                            Button(
                                onClick = { onFreezeNow(session.packageName) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = statusRed,
                                    contentColor = statusRedContent
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Freeze", modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Freeze", fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyPinnedStateCard(
    onNavigateToApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Bookmark,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "No Pinned Apps Yet",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Go to the Apps tab and tap the pin icon on any app to add it to your temporary auto-freeze launcher.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onNavigateToApps,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("empty_pinned_browse_btn")
            ) {
                Text("Browse Apps List")
            }
        }
    }
}
