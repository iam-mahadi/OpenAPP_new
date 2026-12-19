package com.studio.shizutools.data.preferences

import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class FloatingThemePreset(
    val id: String,
    val name: String,
    val description: String,
    val swatchColor: Color,
    val accentColor: Color,
    val isLightGlow: Boolean = false
)

data class FloatingThemeConfig(
    val presetId: String,
    val backgroundBrush: Brush,
    val cardBorder: BorderStroke,
    val cardElevationDp: Int = 18,
    val titleColor: Color,
    val subtitleColor: Color,
    val accentColor: Color,
    val tileBackgroundColor: Color,
    val tileBorder: BorderStroke,
    val statusBorderColor: Color,
    val dividerBrush: Brush,
    val actionButtonBg: Color,
    val actionButtonBorder: BorderStroke,
    val actionButtonIconColor: Color,
    val scrimColor: Color,
    val windowWidthDp: Int = 340,
    val maxHeightDp: Int = 390,
    val iconTileSizeDp: Int = 54,
    val iconSizeDp: Int = 40,
    val gridColumns: Int = 3,
    val headerTitleText: String = "Pinned Apps",
    val showSubtitle: Boolean = false,
    val subtitleText: String = "Auto-freezes after launch",
    val headerLayout: String = "STANDARD", // "STANDARD", "COMPACT", "MINIMAL"
    val cardPaddingDp: Int = 16,
    val useDynamicWallpaperColor: Boolean = false
) {
    companion object {
        const val PRESET_DYNAMIC_MONET = "DYNAMIC_MONET"
        const val PRESET_SUNSET_GLOW = "SUNSET_GLOW"
        const val PRESET_AURORA_GLOW = "AURORA_GLOW"
        const val PRESET_CYBER_GLOW = "CYBER_GLOW"
        const val PRESET_ROSE_GLOW = "ROSE_GLOW"
        const val PRESET_VIOLET_GLOW = "VIOLET_GLOW"
        const val PRESET_FROSTED_GLASS = "FROSTED_GLASS"
        const val PRESET_DARK_SMOKE = "DARK_SMOKE"
        const val PRESET_PURE_DARK = "PURE_DARK"
        const val PRESET_CUSTOM = "CUSTOM"

        val AVAILABLE_PRESETS = listOf(
            FloatingThemePreset(
                id = PRESET_DYNAMIC_MONET,
                name = "Monet Dynamic",
                description = "White card with wallpaper-matching bottom color glow",
                swatchColor = Color(0xFFF8FAFC),
                accentColor = Color(0xFF2563EB),
                isLightGlow = true
            ),
            FloatingThemePreset(
                id = PRESET_SUNSET_GLOW,
                name = "Sunset Amber Glow",
                description = "Pure white face with warm amber-rose bottom vibrance",
                swatchColor = Color(0xFFFFFBEB),
                accentColor = Color(0xFFD97706),
                isLightGlow = true
            ),
            FloatingThemePreset(
                id = PRESET_AURORA_GLOW,
                name = "Aurora Mint Glow",
                description = "Crisp white face with fresh mint-emerald bottom vibrance",
                swatchColor = Color(0xFFF0FDF4),
                accentColor = Color(0xFF059669),
                isLightGlow = true
            ),
            FloatingThemePreset(
                id = PRESET_CYBER_GLOW,
                name = "Cyber Cyan Glow",
                description = "Crisp white face with electric sky-blue bottom vibrance",
                swatchColor = Color(0xFFF0F9FF),
                accentColor = Color(0xFF0284C7),
                isLightGlow = true
            ),
            FloatingThemePreset(
                id = PRESET_ROSE_GLOW,
                name = "Pastel Rose Glow",
                description = "White face with soft elegant rose bottom vibrance",
                swatchColor = Color(0xFFFFF1F2),
                accentColor = Color(0xFFE11D48),
                isLightGlow = true
            ),
            FloatingThemePreset(
                id = PRESET_VIOLET_GLOW,
                name = "Iris Violet Glow",
                description = "White face with luminous royal violet bottom vibrance",
                swatchColor = Color(0xFFFAF5FF),
                accentColor = Color(0xFF7C3AED),
                isLightGlow = true
            ),
            FloatingThemePreset(
                id = PRESET_FROSTED_GLASS,
                name = "Frosted Glass",
                description = "Classic translucent acrylic with clean blue accents",
                swatchColor = Color(0xFFE2E8F0),
                accentColor = Color(0xFF2563EB)
            ),
            FloatingThemePreset(
                id = PRESET_DARK_SMOKE,
                name = "Dark Smoke",
                description = "Translucent deep slate with luminous border",
                swatchColor = Color(0xFF1E293B),
                accentColor = Color(0xFF60A5FA)
            ),
            FloatingThemePreset(
                id = PRESET_PURE_DARK,
                name = "Pure AMOLED",
                description = "Deep minimalist black with crisp contrast",
                swatchColor = Color(0xFF090D16),
                accentColor = Color(0xFF10B981)
            )
        )

        val CUSTOM_PALETTE_COLORS = listOf(
            0xFFF1F5F9 to "Ice Slate",
            0xFF1E293B to "Dark Slate",
            0xFF0F172A to "Midnight",
            0xFF0284C7 to "Sky Blue",
            0xFF4F46E5 to "Indigo",
            0xFF7C3AED to "Purple",
            0xFF059669 to "Emerald",
            0xFFE11D48 to "Rose",
            0xFFD97706 to "Amber"
        )

        fun resolveDynamicWallpaperColor(context: Context?): Color {
            if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return Color(0xFF2563EB)
            }
            return try {
                dynamicLightColorScheme(context).primary
            } catch (e: Throwable) {
                Color(0xFF2563EB)
            }
        }

        fun createConfig(
            presetId: String,
            context: Context? = null,
            useDynamicWallpaperColor: Boolean = false,
            customBgColor: Long = 0xFFF1F5F9,
            customOpacity: Float = 0.72f,
            customScrimDim: Float = 0.28f,
            customWidthDp: Int = 340,
            customMaxHeightDp: Int = 390,
            customIconTileDp: Int = 54,
            customColumns: Int = 3,
            headerTitle: String = "Pinned Apps",
            showSubtitle: Boolean = false,
            subtitleText: String = "Auto-freezes after launch",
            headerLayout: String = "STANDARD",
            cardPaddingDp: Int = 16
        ): FloatingThemeConfig {
            val clampedOpacity = customOpacity.coerceIn(0.20f, 1.0f)
            val clampedScrimDim = customScrimDim.coerceIn(0.0f, 0.65f)
            val scrimColor = Color.Black.copy(alpha = clampedScrimDim)

            val iconTileSize = customIconTileDp.coerceIn(44, 64)
            val iconSize = (iconTileSize * 0.74f).toInt()
            val windowWidth = customWidthDp.coerceIn(280, 420)
            val maxHeight = customMaxHeightDp.coerceIn(260, 600)
            val columns = customColumns.coerceIn(3, 4)
            val cardPadding = cardPaddingDp.coerceIn(10, 24)

            val effectiveTitle = if (headerTitle.isBlank()) "Pinned Apps" else headerTitle

            // Dynamic wallpaper color resolution
            val dynamicColor = resolveDynamicWallpaperColor(context)

            // Helper to build a light/white card with subtle bottom color glow / vibrance
            fun createLightGlowConfig(glowColor: Color, id: String): FloatingThemeConfig {
                val effectiveGlow = if (useDynamicWallpaperColor) dynamicColor else glowColor
                return FloatingThemeConfig(
                    presetId = id,
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.94f),
                            Color(0xFAFFFFFF),
                            effectiveGlow.copy(alpha = 0.24f)
                        )
                    ),
                    cardBorder = BorderStroke(
                        1.2.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.90f),
                                Color(0xFFE2E8F0).copy(alpha = 0.60f),
                                effectiveGlow.copy(alpha = 0.45f)
                            )
                        )
                    ),
                    titleColor = Color(0xFF0F172A),
                    subtitleColor = Color(0xFF475569),
                    accentColor = effectiveGlow,
                    tileBackgroundColor = Color.White.copy(alpha = 0.85f),
                    tileBorder = BorderStroke(1.dp, effectiveGlow.copy(alpha = 0.25f)),
                    statusBorderColor = Color.White,
                    dividerBrush = Brush.horizontalGradient(
                        listOf(
                            effectiveGlow.copy(alpha = 0.08f),
                            effectiveGlow.copy(alpha = 0.35f),
                            effectiveGlow.copy(alpha = 0.08f)
                        )
                    ),
                    actionButtonBg = Color.White.copy(alpha = 0.80f),
                    actionButtonBorder = BorderStroke(1.dp, effectiveGlow.copy(alpha = 0.30f)),
                    actionButtonIconColor = Color(0xFF334155),
                    scrimColor = scrimColor,
                    windowWidthDp = windowWidth,
                    maxHeightDp = maxHeight,
                    iconTileSizeDp = iconTileSize,
                    iconSizeDp = iconSize,
                    gridColumns = columns,
                    headerTitleText = effectiveTitle,
                    showSubtitle = showSubtitle,
                    subtitleText = subtitleText,
                    headerLayout = headerLayout,
                    cardPaddingDp = cardPadding,
                    useDynamicWallpaperColor = useDynamicWallpaperColor
                )
            }

            return when (presetId) {
                PRESET_DYNAMIC_MONET -> createLightGlowConfig(dynamicColor, PRESET_DYNAMIC_MONET)
                PRESET_SUNSET_GLOW -> createLightGlowConfig(Color(0xFFD97706), PRESET_SUNSET_GLOW)
                PRESET_AURORA_GLOW -> createLightGlowConfig(Color(0xFF059669), PRESET_AURORA_GLOW)
                PRESET_CYBER_GLOW -> createLightGlowConfig(Color(0xFF0284C7), PRESET_CYBER_GLOW)
                PRESET_ROSE_GLOW -> createLightGlowConfig(Color(0xFFE11D48), PRESET_ROSE_GLOW)
                PRESET_VIOLET_GLOW -> createLightGlowConfig(Color(0xFF7C3AED), PRESET_VIOLET_GLOW)

                PRESET_DARK_SMOKE -> FloatingThemeConfig(
                    presetId = PRESET_DARK_SMOKE,
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            Color(0xEB1E293B),
                            Color(0xD90F172A),
                            Color(0xCC090D16)
                        )
                    ),
                    cardBorder = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.22f)),
                    titleColor = Color(0xFFF8FAFC),
                    subtitleColor = Color(0xFF94A3B8),
                    accentColor = if (useDynamicWallpaperColor) dynamicColor else Color(0xFF60A5FA),
                    tileBackgroundColor = Color.White.copy(alpha = 0.12f),
                    tileBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    statusBorderColor = Color(0xFF0F172A),
                    dividerBrush = Brush.horizontalGradient(
                        listOf(Color(0x10FFFFFF), Color(0x35FFFFFF), Color(0x10FFFFFF))
                    ),
                    actionButtonBg = Color.White.copy(alpha = 0.14f),
                    actionButtonBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    actionButtonIconColor = Color(0xFFF8FAFC),
                    scrimColor = Color.Black.copy(alpha = 0.40f),
                    windowWidthDp = windowWidth,
                    maxHeightDp = maxHeight,
                    iconTileSizeDp = iconTileSize,
                    iconSizeDp = iconSize,
                    gridColumns = columns,
                    headerTitleText = effectiveTitle,
                    showSubtitle = showSubtitle,
                    subtitleText = subtitleText,
                    headerLayout = headerLayout,
                    cardPaddingDp = cardPadding,
                    useDynamicWallpaperColor = useDynamicWallpaperColor
                )

                PRESET_PURE_DARK -> FloatingThemeConfig(
                    presetId = PRESET_PURE_DARK,
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            Color(0xF00A0D14),
                            Color(0xF505070B),
                            Color(0xF5000000)
                        )
                    ),
                    cardBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    titleColor = Color(0xFFFFFFFF),
                    subtitleColor = Color(0xFF64748B),
                    accentColor = if (useDynamicWallpaperColor) dynamicColor else Color(0xFF10B981),
                    tileBackgroundColor = Color(0xFF161C26),
                    tileBorder = BorderStroke(1.dp, Color(0xFF263346)),
                    statusBorderColor = Color(0xFF05070B),
                    dividerBrush = Brush.horizontalGradient(
                        listOf(Color(0x15FFFFFF), Color(0x30FFFFFF), Color(0x15FFFFFF))
                    ),
                    actionButtonBg = Color(0xFF1E2633),
                    actionButtonBorder = BorderStroke(1.dp, Color(0xFF334155)),
                    actionButtonIconColor = Color(0xFFE2E8F0),
                    scrimColor = Color.Black.copy(alpha = 0.45f),
                    windowWidthDp = windowWidth,
                    maxHeightDp = maxHeight,
                    iconTileSizeDp = iconTileSize,
                    iconSizeDp = iconSize,
                    gridColumns = columns,
                    headerTitleText = effectiveTitle,
                    showSubtitle = showSubtitle,
                    subtitleText = subtitleText,
                    headerLayout = headerLayout,
                    cardPaddingDp = cardPadding,
                    useDynamicWallpaperColor = useDynamicWallpaperColor
                )

                PRESET_CUSTOM -> {
                    val baseColor = Color(customBgColor)
                    val luminance = (baseColor.red * 0.299f + baseColor.green * 0.587f + baseColor.blue * 0.114f)
                    val isDark = luminance < 0.5f

                    val topColor = baseColor.copy(alpha = (clampedOpacity + 0.12f).coerceAtMost(1.0f))
                    val midColor = baseColor.copy(alpha = clampedOpacity)
                    val botColor = baseColor.copy(alpha = (clampedOpacity - 0.10f).coerceAtLeast(0.15f))

                    FloatingThemeConfig(
                        presetId = PRESET_CUSTOM,
                        backgroundBrush = Brush.verticalGradient(listOf(topColor, midColor, botColor)),
                        cardBorder = BorderStroke(
                            1.2.dp,
                            if (isDark) Color.White.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.85f)
                        ),
                        titleColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                        subtitleColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569),
                        accentColor = if (useDynamicWallpaperColor) dynamicColor else (if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)),
                        tileBackgroundColor = if (isDark) Color.White.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.60f),
                        tileBorder = BorderStroke(
                            1.dp,
                            if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.80f)
                        ),
                        statusBorderColor = if (isDark) Color(0xFF0F172A) else Color.White,
                        dividerBrush = Brush.horizontalGradient(
                            listOf(
                                (if (isDark) Color.White else Color.Black).copy(alpha = 0.10f),
                                (if (isDark) Color.White else Color.Black).copy(alpha = 0.30f),
                                (if (isDark) Color.White else Color.Black).copy(alpha = 0.10f)
                            )
                        ),
                        actionButtonBg = if (isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.65f),
                        actionButtonBorder = BorderStroke(
                            1.dp,
                            if (isDark) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.85f)
                        ),
                        actionButtonIconColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF334155),
                        scrimColor = scrimColor,
                        windowWidthDp = windowWidth,
                        maxHeightDp = maxHeight,
                        iconTileSizeDp = iconTileSize,
                        iconSizeDp = iconSize,
                        gridColumns = columns,
                        headerTitleText = effectiveTitle,
                        showSubtitle = showSubtitle,
                        subtitleText = subtitleText,
                        headerLayout = headerLayout,
                        cardPaddingDp = cardPadding,
                        useDynamicWallpaperColor = useDynamicWallpaperColor
                    )
                }

                // Default: Frosted Glass
                else -> FloatingThemeConfig(
                    presetId = PRESET_FROSTED_GLASS,
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            Color(0xD9FFFFFF),
                            Color(0xC4F1F5F9),
                            Color(0xB8E2E8F0)
                        )
                    ),
                    cardBorder = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.85f)),
                    titleColor = Color(0xFF0F172A),
                    subtitleColor = Color(0xFF475569),
                    accentColor = if (useDynamicWallpaperColor) dynamicColor else Color(0xFF2563EB),
                    tileBackgroundColor = Color.White.copy(alpha = 0.58f),
                    tileBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.85f)),
                    statusBorderColor = Color.White,
                    dividerBrush = Brush.horizontalGradient(
                        listOf(Color(0x1064748B), Color(0x3564748B), Color(0x1064748B))
                    ),
                    actionButtonBg = Color.White.copy(alpha = 0.65f),
                    actionButtonBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.85f)),
                    actionButtonIconColor = Color(0xFF334155),
                    scrimColor = scrimColor,
                    windowWidthDp = windowWidth,
                    maxHeightDp = maxHeight,
                    iconTileSizeDp = iconTileSize,
                    iconSizeDp = iconSize,
                    gridColumns = columns,
                    headerTitleText = effectiveTitle,
                    showSubtitle = showSubtitle,
                    subtitleText = subtitleText,
                    headerLayout = headerLayout,
                    cardPaddingDp = cardPadding,
                    useDynamicWallpaperColor = useDynamicWallpaperColor
                )
            }
        }
    }
}
