package com.studio.shizutools.ui.home

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.studio.shizutools.ui.components.PinnedAppCard
import com.studio.shizutools.ui.components.ShizukuGuideDialog
import com.studio.shizutools.ui.components.ShizukuStatusChip
import com.studio.shizutools.ui.components.SkeletonLoadingList
import com.studio.shizutools.ui.theme.StatusGreen
import com.studio.shizutools.ui.theme.StatusRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToApps: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var showShizukuGuide by remember { mutableStateOf(false) }
    var draggingPackage by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    val itemThresholdPx = remember(density) { with(density) { 110.dp.toPx() } }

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
                windowInsets = WindowInsets.statusBars,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = 90.dp)
        ) {
            // 1. Active Temporary Launch Timer Banner (if running)
            if (uiState.activeTempLaunchPkg != null) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    ActiveTempLaunchCard(
                        packageName = uiState.activeTempLaunchPkg!!,
                        remainingSeconds = uiState.remainingSeconds,
                        onFreezeNow = { viewModel.freezeNow() },
                        onExtendFiveMins = { viewModel.extendTempTime(5) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // 2. Pinned Apps (Auto-Freeze) Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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

                        Text(
                            text = "${uiState.pinnedApps.size} pinned",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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

                    val dragModifier = Modifier
                        .pointerInput(appInfo.packageName) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingPackage = appInfo.packageName
                                    dragOffsetY = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val currentList = uiState.pinnedApps
                                    val currentIndex = currentList.indexOfFirst { it.packageName == draggingPackage }
                                    if (currentIndex != -1) {
                                        if (dragOffsetY > itemThresholdPx && currentIndex < currentList.size - 1) {
                                            viewModel.movePinnedApp(currentIndex, currentIndex + 1)
                                            dragOffsetY -= itemThresholdPx
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } else if (dragOffsetY < -itemThresholdPx && currentIndex > 0) {
                                            viewModel.movePinnedApp(currentIndex, currentIndex - 1)
                                            dragOffsetY += itemThresholdPx
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                },
                                onDragEnd = {
                                    draggingPackage = null
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggingPackage = null
                                    dragOffsetY = 0f
                                }
                            )
                        }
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
                        dragModifier = dragModifier,
                        onTempLaunch = { viewModel.launchTemporaryMode(appInfo) },
                        onCreateShortcut = {
                            val created = viewModel.createHomeShortcut(appInfo)
                            if (created) {
                                Toast.makeText(context, "Shortcut requested for ${appInfo.appName}", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Pinned shortcuts not supported by launcher", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onUnpin = {
                            viewModel.togglePin(appInfo)
                            Toast.makeText(context, "${appInfo.appName} unpinned from Home", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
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
fun ActiveTempLaunchCard(
    packageName: String,
    remainingSeconds: Int,
    onFreezeNow: () -> Unit,
    onExtendFiveMins: () -> Unit,
    modifier: Modifier = Modifier
) {
    val minutes = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val timeStr = String.format("%02d:%02d", minutes, secs)

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = StatusGreen.copy(alpha = 0.15f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.HourglassBottom,
                    contentDescription = "Timer",
                    tint = StatusGreen,
                    modifier = Modifier.size(26.dp)
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    Text(
                        text = "Active Temp Mode",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = StatusGreen
                    )
                    Text(
                        text = "$packageName • $timeStr",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onExtendFiveMins,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusGreen),
                    border = BorderStroke(1.dp, StatusGreen),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("btn_extend_time_five_mins")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Extend",
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("+5m", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onFreezeNow,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("btn_active_freeze_now")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Freeze", fontSize = 11.sp)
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
