package com.studio.shizutools.ui.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.studio.shizutools.data.preferences.FloatingThemeConfig
import com.studio.shizutools.data.preferences.UserSettings
import com.studio.shizutools.ui.theme.StatusDotActiveDark
import com.studio.shizutools.ui.theme.StatusDotActiveLight

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingThemeSettingsCard(
    settings: UserSettings,
    onPresetSelected: (String) -> Unit,
    onUseDynamicWallpaperChanged: (Boolean) -> Unit,
    onCustomBgColorSelected: (Long) -> Unit,
    onOpacityChanged: (Float) -> Unit,
    onScrimDimChanged: (Float) -> Unit,
    onWindowWidthChanged: (Int) -> Unit,
    onMaxHeightChanged: (Int) -> Unit,
    onIconScaleChanged: (Int) -> Unit,
    onGridColumnsChanged: (Int) -> Unit,
    onHeaderTitleChanged: (String) -> Unit,
    onShowSubtitleChanged: (Boolean) -> Unit,
    onSubtitleTextChanged: (String) -> Unit,
    onHeaderLayoutChanged: (String) -> Unit,
    onCardPaddingChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember {
        mutableIntStateOf(if (settings.floatingThemePreset == FloatingThemeConfig.PRESET_CUSTOM) 1 else 0)
    }
    LaunchedEffect(settings.floatingThemePreset) {
        selectedTab = if (settings.floatingThemePreset == FloatingThemeConfig.PRESET_CUSTOM) 1 else 0
    }

    // Local buffered slider & text states to prevent DataStore disk writes on every drag frame / keystroke
    var localMaxHeight by remember(settings.floatingMaxHeightDp) { mutableIntStateOf(settings.floatingMaxHeightDp) }
    var localOpacity by remember(settings.floatingBgOpacity) { mutableStateOf(settings.floatingBgOpacity) }
    var localWindowWidth by remember(settings.floatingWindowWidthDp) { mutableIntStateOf(settings.floatingWindowWidthDp) }
    var localIconScale by remember(settings.floatingIconScaleDp) { mutableIntStateOf(settings.floatingIconScaleDp) }
    var localCardPadding by remember(settings.floatingCardPaddingDp) { mutableIntStateOf(settings.floatingCardPaddingDp) }
    var localScrimDim by remember(settings.floatingScrimDim) { mutableStateOf(settings.floatingScrimDim) }
    var localHeaderTitle by remember(settings.floatingHeaderTitle) { mutableStateOf(settings.floatingHeaderTitle) }
    var localSubtitleText by remember(settings.floatingSubtitleText) { mutableStateOf(settings.floatingSubtitleText) }

    LaunchedEffect(localHeaderTitle) {
        if (localHeaderTitle != settings.floatingHeaderTitle) {
            delay(300L)
            onHeaderTitleChanged(localHeaderTitle)
        }
    }

    LaunchedEffect(localSubtitleText) {
        if (localSubtitleText != settings.floatingSubtitleText) {
            delay(300L)
            onSubtitleTextChanged(localSubtitleText)
        }
    }

    val activeConfig = remember(
        settings.floatingThemePreset,
        settings.floatingUseDynamicWallpaperColor,
        settings.floatingCustomBgColor,
        localOpacity,
        localScrimDim,
        localWindowWidth,
        localMaxHeight,
        localIconScale,
        settings.floatingGridColumns,
        localHeaderTitle,
        settings.floatingShowSubtitle,
        localSubtitleText,
        settings.floatingHeaderLayout,
        localCardPadding
    ) {
        FloatingThemeConfig.createConfig(
            presetId = settings.floatingThemePreset,
            context = context,
            useDynamicWallpaperColor = settings.floatingUseDynamicWallpaperColor,
            customBgColor = settings.floatingCustomBgColor,
            customOpacity = localOpacity,
            customScrimDim = localScrimDim,
            customWidthDp = localWindowWidth,
            customMaxHeightDp = localMaxHeight,
            customIconTileDp = localIconScale,
            customColumns = settings.floatingGridColumns,
            headerTitle = localHeaderTitle,
            showSubtitle = settings.floatingShowSubtitle,
            subtitleText = localSubtitleText,
            headerLayout = settings.floatingHeaderLayout,
            cardPaddingDp = localCardPadding
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Floating Window Theme & Customization",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Ready-made store, dynamic wallpaper color, height & titles",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 1. LIVE FLOATING PREVIEW (Miniature view accurately modeling active theme & bottom glow)
            Text(
                text = "LIVE INTERACTIVE PREVIEW",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Container simulating phone wallpaper background + live backdrop scrim dim
            val previewScale = 0.72f
            val scaledCardWidth = (activeConfig.windowWidthDp * previewScale).dp
            val scaledCardMaxHeight = (activeConfig.maxHeightDp * 0.56f).dp
            val scaledPadding = (activeConfig.cardPaddingDp * previewScale).dp
            val scaledTileSize = (activeConfig.iconTileSizeDp * previewScale).dp
            val scaledIconSize = (activeConfig.iconSizeDp * previewScale).dp

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF1E293B)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(activeConfig.scrimColor)
                        .padding(vertical = 14.dp, horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .widthIn(max = scaledCardWidth)
                            .fillMaxWidth()
                            .heightIn(max = scaledCardMaxHeight),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                        border = activeConfig.cardBorder,
                        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(activeConfig.backgroundBrush)
                                .padding(scaledPadding)
                        ) {
                            Column {
                                // Mini Header
                                if (activeConfig.headerLayout != "MINIMAL") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.FolderSpecial,
                                                contentDescription = null,
                                                tint = activeConfig.accentColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = activeConfig.headerTitleText,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = activeConfig.titleColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (activeConfig.showSubtitle) {
                                                    Text(
                                                        text = activeConfig.subtitleText,
                                                        fontSize = 9.sp,
                                                        color = activeConfig.subtitleColor,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = activeConfig.accentColor.copy(alpha = 0.20f),
                                                modifier = Modifier.padding(start = 2.dp)
                                            ) {
                                                Text(
                                                    text = "6",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = activeConfig.accentColor,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Surface(
                                                shape = CircleShape,
                                                color = activeConfig.actionButtonBg,
                                                border = activeConfig.actionButtonBorder,
                                                modifier = Modifier.size(20.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.OpenInFull,
                                                        contentDescription = null,
                                                        tint = activeConfig.actionButtonIconColor,
                                                        modifier = Modifier.size(9.dp)
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = activeConfig.actionButtonBg,
                                                border = activeConfig.actionButtonBorder,
                                                modifier = Modifier.size(20.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = null,
                                                        tint = activeConfig.actionButtonIconColor,
                                                        modifier = Modifier.size(9.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(activeConfig.dividerBrush)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                }

                                // Mini App Grid reflecting scaled iconTileSizeDp & gridColumns
                                val dummyApps = listOf("Chrome", "Maps", "Photos", "Gmail", "Camera", "Music")
                                val previewColumns = activeConfig.gridColumns
                                val rows = dummyApps.take(if (previewColumns == 4) 4 else 3)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceAround
                                ) {
                                    rows.forEach { appName ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(2.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = activeConfig.tileBackgroundColor,
                                                    border = activeConfig.tileBorder,
                                                    modifier = Modifier.size(scaledTileSize)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Default.AutoAwesome,
                                                            contentDescription = null,
                                                            tint = activeConfig.accentColor,
                                                            modifier = Modifier.size(scaledIconSize * 0.65f)
                                                        )
                                                    }
                                                }
                                                val previewDotColor = if (activeConfig.statusBorderColor.luminance() < 0.5f) {
                                                    StatusDotActiveDark
                                                } else {
                                                    StatusDotActiveLight
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .align(Alignment.TopEnd)
                                                        .clip(CircleShape)
                                                        .background(previewDotColor)
                                                        .border(1.dp, activeConfig.statusBorderColor, CircleShape)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = appName,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = activeConfig.titleColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Dynamic Wallpaper Color (Material You) Toggle Card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                ),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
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
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.ColorLens,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Dynamic Wallpaper Color (Material You)",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    "Active • Syncs glow & accents with your phone wallpaper"
                                } else {
                                    "Android 12+ recommended • Using safe modern fallback"
                                },
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.floatingUseDynamicWallpaperColor,
                        onCheckedChange = onUseDynamicWallpaperChanged,
                        modifier = Modifier.testTag("switch_dynamic_wallpaper_color")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Mode Selector: Theme Store vs Custom Studio
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        if (settings.floatingThemePreset == FloatingThemeConfig.PRESET_CUSTOM) {
                            onPresetSelected(FloatingThemeConfig.PRESET_DYNAMIC_MONET)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Icon(imageVector = Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Theme Store", fontSize = 12.sp)
                }

                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        onPresetSelected(FloatingThemeConfig.PRESET_CUSTOM)
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) {
                    Icon(imageVector = Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Custom Studio", fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // TAB 0: READY-MADE CUSTOM THEME STORE
            AnimatedVisibility(visible = selectedTab == 0) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FloatingThemeConfig.AVAILABLE_PRESETS.forEach { preset ->
                        val isSelected = settings.floatingThemePreset == preset.id
                        Surface(
                            onClick = { onPresetSelected(preset.id) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.40f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            border = BorderStroke(
                                if (isSelected) 1.5.dp else 1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("theme_preset_${preset.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Color swatch
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(preset.swatchColor)
                                        .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(preset.accentColor)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = preset.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (preset.isLightGlow) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = preset.accentColor.copy(alpha = 0.18f)
                                            ) {
                                                Text(
                                                    text = "Bottom Glow",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = preset.accentColor,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = preset.description,
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // TAB 1: CUSTOM STUDIO (Height, Titles, Width, Opacity, Icons, Columns)
            AnimatedVisibility(visible = selectedTab == 1) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {

                    // 1. HEIGHT CUSTOMIZER SLIDER
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.Height, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Floating Window Max Height",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "$localMaxHeight dp",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = localMaxHeight.toFloat(),
                            onValueChange = { localMaxHeight = it.toInt() },
                            onValueChangeFinished = { onMaxHeightChanged(localMaxHeight) },
                            valueRange = 260f..580f,
                            steps = 15,
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag("slider_max_height")
                        )
                        Text(
                            text = "Auto-hugs apps content; scrolls smoothly when apps exceed this height",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 2. HEADER CUSTOMIZATION (Title & Subtitle)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Title, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Header Title & Hints",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        OutlinedTextField(
                            value = localHeaderTitle,
                            onValueChange = { localHeaderTitle = it },
                            label = { Text("Header Title") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_header_title")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Show Subtitle / Hint",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Switch(
                                checked = settings.floatingShowSubtitle,
                                onCheckedChange = onShowSubtitleChanged
                            )
                        }

                        if (settings.floatingShowSubtitle) {
                            OutlinedTextField(
                                value = localSubtitleText,
                                onValueChange = { localSubtitleText = it },
                                label = { Text("Subtitle Hint Text") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_subtitle_text")
                            )
                        }

                        // Header Layout Style
                        Text(
                            text = "Header Layout Style",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        val layouts = listOf("STANDARD", "COMPACT", "MINIMAL")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            layouts.forEachIndexed { idx, layout ->
                                SegmentedButton(
                                    selected = settings.floatingHeaderLayout == layout,
                                    onClick = { onHeaderLayoutChanged(layout) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = layouts.size)
                                ) {
                                    Text(layout.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    // 3. COLOR PALETTE
                    Column {
                        Text(
                            text = "Background Base Tint",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FloatingThemeConfig.CUSTOM_PALETTE_COLORS.forEach { (colorLong, colorName) ->
                                val isColorSelected = settings.floatingCustomBgColor == colorLong
                                val swatchColor = Color(colorLong)
                                val checkmarkTint = FloatingThemeConfig.selectHighContrastForeground(
                                    background = swatchColor,
                                    darkOption = Color(0xFF0F172A),
                                    lightOption = Color(0xFFF8FAFC)
                                )
                                Surface(
                                    onClick = { onCustomBgColorSelected(colorLong) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = swatchColor,
                                    border = BorderStroke(
                                        if (isColorSelected) 2.5.dp else 1.dp,
                                        if (isColorSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.2f)
                                    ),
                                    modifier = Modifier
                                        .size(38.dp)
                                        .testTag("color_chip_$colorName")
                                ) {
                                    if (isColorSelected) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = colorName,
                                                tint = checkmarkTint,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. OPACITY SLIDER
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Background Transparency / Opacity",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${(localOpacity * 100).toInt()}%",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = localOpacity,
                            onValueChange = { localOpacity = it },
                            onValueChangeFinished = { onOpacityChanged(localOpacity) },
                            valueRange = 0.20f..1.0f,
                            steps = 15,
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = "20% (Ultra-clear glass) to 100% (Solid opaque)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 5. WINDOW WIDTH SLIDER
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Floating Window Width",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$localWindowWidth dp",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = localWindowWidth.toFloat(),
                            onValueChange = { localWindowWidth = it.toInt() },
                            onValueChangeFinished = { onWindowWidthChanged(localWindowWidth) },
                            valueRange = 280f..400f,
                            steps = 11,
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
                        )
                    }

                    // 6. APP ICON SCALE SLIDER
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "App Icon Tile Size",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$localIconScale dp",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = localIconScale.toFloat(),
                            onValueChange = { localIconScale = it.toInt() },
                            onValueChangeFinished = { onIconScaleChanged(localIconScale) },
                            valueRange = 44f..64f,
                            steps = 9,
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
                        )
                    }

                    // 7. GRID COLUMNS
                    Column {
                        Text(
                            text = "Grid Columns per Row",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf(3, 4).forEachIndexed { idx, cols ->
                                SegmentedButton(
                                    selected = settings.floatingGridColumns == cols,
                                    onClick = { onGridColumnsChanged(cols) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2)
                                ) {
                                    Text("$cols Columns", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // 8. CARD PADDING
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Internal Card Padding",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$localCardPadding dp",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = localCardPadding.toFloat(),
                            onValueChange = { localCardPadding = it.toInt() },
                            onValueChangeFinished = { onCardPaddingChanged(localCardPadding) },
                            valueRange = 10f..24f,
                            steps = 6,
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
                        )
                    }

                    // 9. WALLPAPER DIMMING (SCRIM)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Wallpaper Dimming (Backdrop Blur/Scrim)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${(localScrimDim * 100).toInt()}%",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = localScrimDim,
                            onValueChange = { localScrimDim = it },
                            onValueChangeFinished = { onScrimDimChanged(localScrimDim) },
                            valueRange = 0.0f..0.60f,
                            steps = 11,
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }
    }
}
