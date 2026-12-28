package com.studio.shizutools.ui.components

import android.content.Intent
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.luminance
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
import com.studio.shizutools.OpenAppApplication
import com.studio.shizutools.data.preferences.FloatingThemeConfig
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.ui.theme.StatusDotActiveDark
import com.studio.shizutools.ui.theme.StatusDotActiveLight
import com.studio.shizutools.ui.theme.StatusDotFrozenDark
import com.studio.shizutools.ui.theme.StatusDotFrozenLight
import com.studio.shizutools.util.FloatingFastConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Wallpaper-Adaptive Floating Folder UI.
 * Frame-0 instant size & theme locked via FloatingFastConfig.
 * Zero elevation shadow bleed on translucent cards and smooth launch feedback without white flash.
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
        com.studio.shizutools.util.PinnedSnapshotCache.getImmediate()
    }
    var pinnedApps by remember { mutableStateOf<List<AppInfo>>(cachedInitialApps) }
    var isLoading by remember { mutableStateOf<Boolean>(cachedInitialApps.isEmpty()) }
    var launchingPkg by remember { mutableStateOf<String?>(null) }

    val fastSnap = remember { FloatingFastConfig.get(context) }
    val initialThemeConfig = remember(fastSnap) {
        FloatingThemeConfig.createConfig(
            presetId = fastSnap.presetId,
            context = context,
            useDynamicWallpaperColor = fastSnap.useDynamicColor,
            customBgColor = fastSnap.customBgColor,
            customOpacity = fastSnap.opacity,
            customScrimDim = fastSnap.scrimDim,
            customWidthDp = fastSnap.widthDp,
            customMaxHeightDp = fastSnap.maxHeightDp,
            customIconTileDp = fastSnap.iconTileDp,
            customColumns = fastSnap.columns,
            headerTitle = fastSnap.headerTitle,
            showSubtitle = fastSnap.showSubtitle,
            subtitleText = fastSnap.subtitleText,
            headerLayout = fastSnap.headerLayout,
            cardPaddingDp = fastSnap.cardPaddingDp
        )
    }

    val preferencesRepo = remember(context) { OpenAppApplication.preferencesRepository(context.applicationContext) }
    val storedThemeConfig by preferencesRepo.floatingThemeConfigFlow.collectAsStateWithLifecycle(
        initialValue = initialThemeConfig
    )
    val activeConfig = themeConfig ?: storedThemeConfig

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val db = OpenAppApplication.database(context.applicationContext)
                val pinnedEntities = db.pinnedAppDao().getAllPinnedApps().first()
                val pm = context.packageManager

                val pkgList = pinnedEntities.map { it.packageName }.distinct()
                val appEntitiesMap = pkgList.chunked(500)
                    .flatMap { chunk -> db.appDao().getAppsByPackageNames(chunk) }
                    .associateBy { it.packageName }

                val list = pinnedEntities.map { pinned ->
                    val pkg = pinned.packageName
                    val appEntity = appEntitiesMap[pkg]

                    val appName = appEntity?.appName ?: run {
                        try {
                            val ai = pm.getApplicationInfo(pkg, 0)
                            pm.getApplicationLabel(ai).toString()
                        } catch (e: Exception) {
                            pkg
                        }
                    }

                    AppInfo(
                        packageName = pkg,
                        appName = appName,
                        isFrozen = appEntity?.isFrozen ?: false,
                        isPinned = true,
                        isSystemApp = appEntity?.isSystemApp ?: false,
                        versionName = appEntity?.versionName ?: "1.0"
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
                    isLoading = false
                }
            }
        }
    }

    val cardShape = RoundedCornerShape(activeConfig.cornerRadiusDp.dp)
    val outerVerticalPadding = when (activeConfig.windowAlignment) {
        Alignment.TopCenter -> PaddingValues(top = 14.dp, bottom = 24.dp, start = 16.dp, end = 16.dp)
        Alignment.BottomCenter -> PaddingValues(top = 24.dp, bottom = 14.dp, start = 16.dp, end = 16.dp)
        else -> PaddingValues(horizontal = 16.dp, vertical = 16.dp)
    }

    // Studio backdrop scrim (ripple-free dismiss, edge-to-edge without system blur artifacts)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(activeConfig.scrimColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(outerVerticalPadding),
        contentAlignment = activeConfig.windowAlignment
    ) {
        // Translucent card with zero elevation shadow to prevent square white halo bleed
        Card(
            modifier = Modifier
                .widthIn(max = activeConfig.windowWidthDp.dp)
                .fillMaxWidth()
                .heightIn(max = activeConfig.maxHeightDp.dp)
                .clip(cardShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = cardShape,
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = activeConfig.cardBorder,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(activeConfig.backgroundBrush)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (activeConfig.showDragHandle) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(38.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(activeConfig.accentColor.copy(alpha = 0.45f))
                            )
                        }
                    }

                    // Header slot (supports tinted header band for Center Capsule style)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (activeConfig.showHeaderBand) {
                                    Modifier.background(activeConfig.headerBandColor)
                                } else {
                                    Modifier
                                }
                            )
                            .padding(
                                start = activeConfig.cardPaddingDp.dp,
                                end = activeConfig.cardPaddingDp.dp,
                                top = if (activeConfig.showDragHandle) 8.dp else activeConfig.cardPaddingDp.dp,
                                bottom = if (activeConfig.showHeaderBand) 12.dp else 10.dp
                            )
                    ) {
                        when (activeConfig.headerLayout) {
                            "MINIMAL" -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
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
                            }

                            "COMPACT" -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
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
                            }

                            else -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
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

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = activeConfig.actionButtonBg,
                                            border = activeConfig.actionButtonBorder,
                                            onClick = {
                                                val intent = Intent(context, MainActivity::class.java).apply {
                                                    action = Intent.ACTION_MAIN
                                                    addCategory(Intent.CATEGORY_LAUNCHER)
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
                        }
                    }

                    // Body Content
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = activeConfig.cardPaddingDp.dp,
                                end = activeConfig.cardPaddingDp.dp,
                                bottom = activeConfig.cardPaddingDp.dp
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(activeConfig.dividerBrush)
                        )
                        Spacer(modifier = Modifier.height(12.dp))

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
                                .weight(1f, fill = false),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading && pinnedApps.isEmpty()) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(36.dp),
                                    color = activeConfig.accentColor,
                                    strokeWidth = 3.dp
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
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(activeConfig.gridColumns),
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(
                                        items = pinnedApps,
                                        key = { it.packageName }
                                    ) { appInfo ->
                                        Box(contentAlignment = Alignment.Center) {
                                            LightFolderAppGridItem(
                                                appInfo = appInfo,
                                                themeConfig = activeConfig,
                                                isLaunching = launchingPkg == appInfo.packageName,
                                                enabled = launchingPkg == null,
                                                onClick = {
                                                    if (launchingPkg == null) {
                                                        launchingPkg = appInfo.packageName
                                                        onAppClick(appInfo)
                                                    }
                                                }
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
    }
}

/**
 * Wallpaper-Adaptive App Tile with zero shadow bleed and theme-matched launch state.
 */
@Composable
fun LightFolderAppGridItem(
    appInfo: AppInfo,
    themeConfig: FloatingThemeConfig,
    isLaunching: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val tileShape = if (themeConfig.tileCornerRadiusDp >= 40) {
        CircleShape
    } else {
        RoundedCornerShape(themeConfig.tileCornerRadiusDp.dp)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("floating_item_${appInfo.packageName}")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = tileShape,
                color = themeConfig.tileBackgroundColor,
                border = themeConfig.tileBorder,
                shadowElevation = 0.dp,
                modifier = Modifier.size(themeConfig.iconTileSizeDp.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val bitmap = rememberAppIconBitmap(appInfo.packageName, isPinned = true)
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = appInfo.appName,
                            modifier = Modifier
                                .size(themeConfig.iconSizeDp.dp)
                                .clip(if (themeConfig.tileCornerRadiusDp >= 40) CircleShape else RoundedCornerShape(10.dp)),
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

            val isDarkFloatingBg = themeConfig.statusBorderColor.luminance() < 0.5f
            val dotColor = if (isDarkFloatingBg) {
                if (appInfo.isFrozen) StatusDotFrozenDark else StatusDotActiveDark
            } else {
                if (appInfo.isFrozen) StatusDotFrozenLight else StatusDotActiveLight
            }
            Box(
                modifier = Modifier
                    .size(10.5.dp)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(1.5.dp, themeConfig.statusBorderColor, CircleShape)
            )

            // Theme-matched launching overlay without bright white square flash
            if (isLaunching) {
                Surface(
                    shape = tileShape,
                    color = themeConfig.tileBackgroundColor.copy(alpha = 0.85f),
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

        Text(
            text = appInfo.appName,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = themeConfig.titleColor
        )
    }
}
