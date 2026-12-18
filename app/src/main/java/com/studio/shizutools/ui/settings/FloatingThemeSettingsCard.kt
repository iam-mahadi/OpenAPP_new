package com.studio.shizutools.ui.settings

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studio.shizutools.data.preferences.FloatingThemeConfig
import com.studio.shizutools.data.preferences.UserSettings
import com.studio.shizutools.ui.theme.StatusGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingThemeSettingsCard(
    settings: UserSettings,
    onPresetSelected: (String) -> Unit,
    onCustomBgColorSelected: (Long) -> Unit,
    onOpacityChanged: (Float) -> Unit,
    onScrimDimChanged: (Float) -> Unit,
    onWindowWidthChanged: (Int) -> Unit,
    onIconScaleChanged: (Int) -> Unit,
    onGridColumnsChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeConfig = remember(
        settings.floatingThemePreset,
        settings.floatingCustomBgColor,
        settings.floatingBgOpacity,
        settings.floatingScrimDim,
        settings.floatingWindowWidthDp,
        settings.floatingIconScaleDp,
        settings.floatingGridColumns
    ) {
        FloatingThemeConfig.createConfig(
            presetId = settings.floatingThemePreset,
            customBgColor = settings.floatingCustomBgColor,
            customOpacity = settings.floatingBgOpacity,
            customScrimDim = settings.floatingScrimDim,
            customWidthDp = settings.floatingWindowWidthDp,
            customIconTileDp = settings.floatingIconScaleDp,
            customColumns = settings.floatingGridColumns
        )
    }

    var selectedTab by remember {
        mutableIntStateOf(if (settings.floatingThemePreset == FloatingThemeConfig.PRESET_CUSTOM) 1 else 0)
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
                        text = "Floating Window Theme",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Customize colors, glass opacity, size & layout",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 1. LIVE FLOATING PREVIEW
            Text(
                text = "LIVE PREVIEW",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Container simulating phone wallpaper background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0F172A)) // Simulates sleek dark phone wallpaper
                    .padding(vertical = 14.dp, horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                // Miniature Live Floating Card
                Card(
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    border = activeConfig.cardBorder,
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(activeConfig.backgroundBrush)
                            .padding(12.dp)
                    ) {
                        Column {
                            // Mini Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FolderSpecial,
                                        contentDescription = null,
                                        tint = activeConfig.accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Pinned Apps",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = activeConfig.titleColor
                                    )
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

                            // Divider
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(activeConfig.dividerBrush)
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            // Mini App Grid (Dummy items to preview layout)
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
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.AutoAwesome,
                                                        contentDescription = null,
                                                        tint = activeConfig.accentColor,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            // Mini status dot
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(StatusGreen)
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

            Spacer(modifier = Modifier.height(16.dp))

            // Mode Selector: Presets vs Custom Studio
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        if (settings.floatingThemePreset == FloatingThemeConfig.PRESET_CUSTOM) {
                            onPresetSelected(FloatingThemeConfig.PRESET_FROSTED_GLASS)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Icon(imageVector = Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Theme Presets", fontSize = 12.sp)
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

            // TAB 0: READY-MADE THEME PRESETS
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
                                // Color swatch with accent pip
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(preset.swatchColor)
                                        .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(preset.accentColor)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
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

            // TAB 1: CUSTOM STUDIO (Sliders & Color Palette)
            AnimatedVisibility(visible = selectedTab == 1) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Color Palette Selector
                    Text(
                        text = "Background Base Tint",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FloatingThemeConfig.CUSTOM_PALETTE_COLORS.forEach { (colorLong, colorName) ->
                            val isColorSelected = settings.floatingCustomBgColor == colorLong
                            Surface(
                                onClick = { onCustomBgColorSelected(colorLong) },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(colorLong),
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
                                            tint = if (colorLong == 0xFFF1F5F9 || colorLong == 0xFFEDE9FE) Color.Black else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Opacity / Transparency Slider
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
                                text = "${(settings.floatingBgOpacity * 100).toInt()}%",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.floatingBgOpacity,
                            onValueChange = onOpacityChanged,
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

                    // Floating Window Width Slider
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
                                text = "${settings.floatingWindowWidthDp} dp",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.floatingWindowWidthDp.toFloat(),
                            onValueChange = { onWindowWidthChanged(it.toInt()) },
                            valueRange = 280f..380f,
                            steps = 9,
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = "Adjust left & right width of the floating window",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // App Icon Size Slider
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
                                text = "${settings.floatingIconScaleDp} dp",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.floatingIconScaleDp.toFloat(),
                            onValueChange = { onIconScaleChanged(it.toInt()) },
                            valueRange = 44f..64f,
                            steps = 9,
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = "Scale app icons and touch targets bigger or smaller",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Grid Columns (3 or 4 per row)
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

                    // Backdrop Scrim Dimming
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
                                text = "${(settings.floatingScrimDim * 100).toInt()}%",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.floatingScrimDim,
                            onValueChange = onScrimDimChanged,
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
