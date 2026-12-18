package com.studio.shizutools.util

import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studio.shizutools.MainActivity
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.ui.theme.ShizuToolsTheme
import com.studio.shizutools.ui.theme.StatusGreen
import com.studio.shizutools.ui.theme.StatusRed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PinnedFolderActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            window.setBackgroundDrawableResource(android.R.color.transparent)
        } catch (e: Exception) {
            Log.e("PinnedFolderActivity", "Error setting window background", e)
        }

        setContent {
            ShizuToolsTheme {
                FloatingFolderScreen(
                    onDismiss = { finish() },
                    onAppClick = { appInfo ->
                        launchAppFromFolder(appInfo)
                    }
                )
            }
        }
    }

    private fun launchAppFromFolder(appInfo: AppInfo) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = UserPreferencesRepository(applicationContext)
                val settings = repo.userSettingsFlow.first()

                // 1. Unfreeze via Shizuku (safe call)
                try {
                    ShizukuManager.unfreezeApp(appInfo.packageName)
                } catch (e: Exception) {
                    Log.e("PinnedFolderActivity", "Failed to unfreeze app", e)
                }

                // 2. Launch target app
                val launchIntent = packageManager.getLaunchIntentForPackage(appInfo.packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                if (launchIntent != null) {
                    startActivity(launchIntent)
                }

                // 3. Start auto-freeze service (safe call)
                try {
                    TempLaunchService.startService(
                        context = applicationContext,
                        packageName = appInfo.packageName,
                        timeoutMinutes = settings.timeoutMinutes,
                        autoFreezeRecent = settings.autoDisableOnRecentClear
                    )
                } catch (e: Exception) {
                    Log.e("PinnedFolderActivity", "Failed to start TempLaunchService", e)
                }
            } catch (e: Exception) {
                Log.e("PinnedFolderActivity", "Error in launchAppFromFolder", e)
            } finally {
                withContext(Dispatchers.Main) {
                    finish()
                }
            }
        }
    }
}

@Composable
fun FloatingFolderScreen(
    onDismiss: () -> Unit,
    onAppClick: (AppInfo) -> Unit
) {
    val context = LocalContext.current
    var pinnedApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var launchingPkg by remember { mutableStateOf<String?>(null) }

    BackHandler {
        onDismiss()
    }

    // Load Pinned Apps safely from Room DB Singleton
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

                withContext(Dispatchers.Main) {
                    pinnedApps = list
                    isLoading = false
                }
            } catch (e: Exception) {
                Log.e("FloatingFolderScreen", "Error loading pinned apps", e)
                withContext(Dispatchers.Main) {
                    pinnedApps = emptyList()
                    isLoading = false
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 356.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {} // Consume click inside card so backdrop dismiss doesn't trigger
                ),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xF2161E2E) // Translucent deep-slate background
            ),
            border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.18f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 18.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                // Header with Title, Count Badge, Expand and Close buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Title and App Count Chip
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF3B82F6).copy(alpha = 0.20f),
                            border = BorderStroke(1.dp, Color(0xFF60A5FA).copy(alpha = 0.35f)),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.FolderSpecial,
                                    contentDescription = null,
                                    tint = Color(0xFF60A5FA),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Text(
                            text = "Pinned Apps",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = Color(0xFFF8FAFC)
                        )

                        if (!isLoading && pinnedApps.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.padding(start = 2.dp)
                            ) {
                                Text(
                                    text = "${pinnedApps.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF93C5FD),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    // Right: Quick Actions (Expand + Close)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Expand / Jump to Full App
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            onClick = {
                                val intent = Intent(context, MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                }
                                context.startActivity(intent)
                                onDismiss()
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.OpenInFull,
                                    contentDescription = "Open Full App",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        // Close Button
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            onClick = onDismiss,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = Color.White.copy(alpha = 0.95f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                // Subtle separator
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.08f))
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            color = Color(0xFF60A5FA),
                            strokeWidth = 2.5.dp
                        )
                    }
                } else if (pinnedApps.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No Pinned Apps",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color(0xFFF1F5F9)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Pin apps inside Open App to access them quickly here.",
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 16.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                } else {
                    // Spacious, beautifully balanced App Grid
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.heightIn(max = 360.dp)
                    ) {
                        items(pinnedApps, key = { it.packageName }) { appInfo ->
                            FolderAppGridItem(
                                appInfo = appInfo,
                                isLaunching = launchingPkg == appInfo.packageName,
                                onClick = {
                                    launchingPkg = appInfo.packageName
                                    onAppClick(appInfo)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FolderAppGridItem(
    appInfo: AppInfo,
    isLaunching: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp, horizontal = 2.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val bitmap = AppIconCache.get(appInfo.packageName)
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = appInfo.appName,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(9.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else if (appInfo.icon != null && appInfo.icon is BitmapDrawable) {
                        Image(
                            bitmap = appInfo.icon.bitmap.asImageBitmap(),
                            contentDescription = appInfo.appName,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(9.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.FolderSpecial,
                            contentDescription = null,
                            tint = Color(0xFF60A5FA),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // Status indicator dot
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(if (appInfo.isFrozen) StatusRed else StatusGreen)
                    .border(1.5.dp, Color(0xFF161E2E), CircleShape)
            )

            // Launching spinner overlay
            if (isLaunching) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Display app name with generous room (up to 11-12 chars)
        val displayName = if (appInfo.appName.length > 12) {
            appInfo.appName.take(11) + "…"
        } else {
            appInfo.appName
        }

        Text(
            text = displayName,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = Color(0xFFF1F5F9)
        )
    }
}
