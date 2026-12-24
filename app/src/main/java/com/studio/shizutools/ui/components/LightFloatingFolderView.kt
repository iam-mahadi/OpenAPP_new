package com.studio.shizutools.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studio.shizutools.MainActivity
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.preferences.FloatingThemeConfig
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.data.repository.AppManagerRepository
import com.studio.shizutools.ui.theme.StatusGreen
import com.studio.shizutools.ui.theme.StatusRed
import com.studio.shizutools.util.AppIconCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Modern Frosted Glass Floating Folder UI
 * Supports dynamic themes (6 presets + custom studio), customizable opacity,
 * width, icon scaling, and content-wrapping layout.
 */
@Composable
fun LightFloatingFolderView(
    onDismiss: () -> Unit,
    onAppClick: (AppInfo) -> Unit,
    showPermissionBanner: Boolean = false,
    themeConfig: FloatingThemeConfig? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cachedInitialApps: List<AppInfo> = remember {
        val memorySnapshot = com.studio.shizutools.util.PinnedSnapshotCache.getImmediate()
        if (memorySnapshot.isNotEmpty()) {
            memorySnapshot
        } else {
            AppManagerRepository.globalCachedAppList?.filter { it.isPinned } ?: emptyList<AppInfo>()
        }
    }
    var pinnedApps by remember { mutableStateOf<List<AppInfo>>(cachedInitialApps) }
    var isLoading by remember { mutableStateOf<Boolean>(cachedInitialApps.isEmpty()) }
    var launchingPkg by remember { mutableStateOf<String?>(null) }

    // If no explicit theme passed, reactively collect user's active theme from DataStore
    val preferencesRepo = remember(context) { UserPreferencesRepository(context.applicationContext) }
    val storedThemeConfig by preferencesRepo.floatingThemeConfigFlow.collectAsStateWithLifecycle(
        initialValue = FloatingThemeConfig.createConfig(FloatingThemeConfig.PRESET_FROSTED_GLASS)
    )
    val activeConfig = themeConfig ?: storedThemeConfig

    // Load Pinned Apps safely from Room DB Singleton (Ordered by displayOrder ASC)
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val db = AppDatabase.getInstance(context.applicationContext)
                val pinnedEntities = db.pinnedAppDao().getAllPinnedApps().first()
                val allAppsMap = try {
                    db.appDao().getAllApps().first().associateBy { it.packageName }
                } catch (e: Exception) {
                    emptyMap()
                }
                val pm = context.packageManager

                val list = pinnedEntities.map { pinned ->
                    val pkg = pinned.packageName
                    val entity = allAppsMap[pkg]

                    val appName = entity?.appName ?: run {
                        try {
                            val ai = pm.getApplicationInfo(pkg, 0)
                            pm.getApplicationLabel(ai).toString()
                        } catch (e: Exception) {
                            pkg
                        }
                    }

                    val cachedBitmap = AppIconCache.get(pkg)
                    val iconDrawable = if (cachedBitmap != null) {
                        BitmapDrawable(context.resources, cachedBitmap)
                    } else {
                        try {
                            val ai = pm.getApplicationInfo(pkg, 0)
                            val d = pm.getApplicationIcon(ai)
                            val b = AppIconCache.drawableToBitmap(d)
                            AppIconCache.put(pkg, b)
                            BitmapDrawable(context.resources, b)
                        } catch (e: Exception) {
                            null
                        }
                    }

                    AppInfo(
                        packageName = pkg,
                        appName = appName,
                        icon = iconDrawable,
                        isFrozen = entity?.isFrozen ?: false,
                        isPinned = true,
                        isSystemApp = entity?.isSystemApp ?: false,
                        versionName = entity?.versionName ?: "1.0"
                    )
                }

                com.studio.shizutools.util.PinnedSnapshotCache.update(list)
                withContext(Dispatchers.Main) {
                    pinnedApps = list
                    isLoading = false
                }
            } catch (e: Exception) {
                Log.e("LightFloatingFolder", "Error loading pinned apps", e)
                withContext(Dispatchers.Main) {
                    pinnedApps = emptyList()
                    isLoading = false
                }
            }
        }
    }

    // Studio backdrop scrim: Gentle user-defined dimming
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(activeConfig.scrimColor)
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        // Modern Translucent Frosted Glass Card
        Card(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .width(activeConfig.windowWidthDp.dp)
                .height(activeConfig.maxHeightDp.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {} // Consume clicks inside card
                ),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.Transparent
            ),
            border = activeConfig.cardBorder,
            elevation = CardDefaults.cardElevation(defaultElevation = activeConfig.cardElevationDp.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(activeConfig.backgroundBrush)
                    .padding(horizontal = activeConfig.cardPaddingDp.dp, vertical = activeConfig.cardPaddingDp.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Header: Render based on headerLayout (STANDARD, COMPACT, MINIMAL)
                    if (activeConfig.headerLayout == "MINIMAL") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = activeConfig.accentColor.copy(alpha = 0.20f)
                            ) {
                                Text(
                                    text = "${pinnedApps.size} apps",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = activeConfig.accentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = activeConfig.actionButtonBg,
                                border = activeConfig.actionButtonBorder,
                                onClick = onDismiss,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close",
                                        tint = activeConfig.actionButtonIconColor,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    } else if (activeConfig.headerLayout == "COMPACT") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = activeConfig.headerTitleText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = activeConfig.titleColor
                                )
                                if (!isLoading && pinnedApps.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = activeConfig.accentColor.copy(alpha = 0.20f)
                                    ) {
                                        Text(
                                            text = "${pinnedApps.size}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = activeConfig.accentColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = activeConfig.actionButtonBg,
                                border = activeConfig.actionButtonBorder,
                                onClick = onDismiss,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close",
                                        tint = activeConfig.actionButtonIconColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        // STANDARD Header: Icon + Title + Subtitle + Count Chip & Action Buttons
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left: Icon + Title + Subtitle + Count Pill
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = activeConfig.accentColor.copy(alpha = 0.20f),
                                    border = BorderStroke(1.dp, activeConfig.accentColor.copy(alpha = 0.35f)),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.FolderSpecial,
                                            contentDescription = null,
                                            tint = activeConfig.accentColor,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = activeConfig.headerTitleText,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = activeConfig.titleColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        if (!isLoading && pinnedApps.isNotEmpty()) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = activeConfig.accentColor.copy(alpha = 0.20f),
                                                border = BorderStroke(0.8.dp, activeConfig.accentColor.copy(alpha = 0.35f)),
                                                modifier = Modifier.padding(start = 6.dp)
                                            ) {
                                                Text(
                                                    text = "${pinnedApps.size}",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = activeConfig.accentColor,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (activeConfig.showSubtitle) {
                                        Text(
                                            text = activeConfig.subtitleText,
                                            fontSize = 10.5.sp,
                                            color = activeConfig.subtitleColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Right: Quick Actions (Expand to Full App + Close)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Expand button
                                Surface(
                                    shape = CircleShape,
                                    color = activeConfig.actionButtonBg,
                                    border = activeConfig.actionButtonBorder,
                                    onClick = {
                                        val intent = Intent(context, MainActivity::class.java).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        }
                                        context.startActivity(intent)
                                        onDismiss()
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.OpenInFull,
                                            contentDescription = "Open Full App",
                                            tint = activeConfig.actionButtonIconColor,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }

                                // Close button
                                Surface(
                                    shape = CircleShape,
                                    color = activeConfig.actionButtonBg,
                                    border = activeConfig.actionButtonBorder,
                                    onClick = onDismiss,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Close",
                                            tint = activeConfig.actionButtonIconColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Frosted Glass Divider Line
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(activeConfig.dividerBrush)
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Permission Banner (Shown only when in fallback Activity without overlay permission)
                    if (showPermissionBanner) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = activeConfig.accentColor.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, activeConfig.accentColor.copy(alpha = 0.40f))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Layers,
                                        contentDescription = null,
                                        tint = activeConfig.accentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Enable Floating Overlay for instant 0ms launch",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = activeConfig.titleColor,
                                        lineHeight = 15.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Button(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                            val intent = Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            ).apply {
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                            }
                                            context.startActivity(intent)
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = activeConfig.accentColor)
                                ) {
                                    Text("Enable", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading && pinnedApps.isEmpty()) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = activeConfig.accentColor,
                                strokeWidth = 2.5.dp
                            )
                        } else if (pinnedApps.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "No Pinned Apps",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = activeConfig.titleColor
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Pin apps inside Open App to access them quickly here.",
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 16.sp,
                                    color = activeConfig.subtitleColor
                                )
                            }
                        } else {
                            val columns = activeConfig.gridColumns
                            val scrollState = rememberScrollState()
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val rows = pinnedApps.chunked(columns)
                                rows.forEach { rowApps ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        rowApps.forEach { appInfo ->
                                            Box(
                                                modifier = Modifier.weight(1f),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                LightFolderAppGridItem(
                                                    appInfo = appInfo,
                                                    themeConfig = activeConfig,
                                                    isLaunching = launchingPkg == appInfo.packageName,
                                                    onClick = {
                                                        launchingPkg = appInfo.packageName
                                                        onAppClick(appInfo)
                                                    }
                                                )
                                            }
                                        }
                                        repeat(columns - rowApps.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Modern Frosted Glass App Tile
 */
@Composable
fun LightFolderAppGridItem(
    appInfo: AppInfo,
    themeConfig: FloatingThemeConfig,
    isLaunching: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("floating_item_${appInfo.packageName}")
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Tactile translucent glass tile
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = themeConfig.tileBackgroundColor,
                border = themeConfig.tileBorder,
                shadowElevation = 3.dp,
                modifier = Modifier.size(themeConfig.iconTileSizeDp.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val bitmap = AppIconCache.get(appInfo.packageName)
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = appInfo.appName,
                            modifier = Modifier
                                .size(themeConfig.iconSizeDp.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else if (appInfo.icon != null && appInfo.icon is BitmapDrawable) {
                        Image(
                            bitmap = appInfo.icon.bitmap.asImageBitmap(),
                            contentDescription = appInfo.appName,
                            modifier = Modifier
                                .size(themeConfig.iconSizeDp.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.FolderSpecial,
                            contentDescription = null,
                            tint = themeConfig.accentColor,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // Status indicator dot with custom statusBorderColor
            Box(
                modifier = Modifier
                    .size(10.5.dp)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(if (appInfo.isFrozen) StatusRed else StatusGreen)
                    .border(1.5.dp, themeConfig.statusBorderColor, CircleShape)
            )

            // Launching spinner overlay
            if (isLaunching) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.80f),
                    modifier = Modifier.size(themeConfig.iconTileSizeDp.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = themeConfig.accentColor,
                            strokeWidth = 2.5.dp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Display app name with crisp contrast in active theme
        val displayName = if (appInfo.appName.length > 12) {
            appInfo.appName.take(11) + "…"
        } else {
            appInfo.appName
        }

        Text(
            text = displayName,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = themeConfig.titleColor
        )
    }
}
