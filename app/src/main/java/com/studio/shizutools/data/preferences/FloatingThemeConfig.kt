package com.studio.shizutools.data.preferences

import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

data class FloatingThemePreset(
    val id: String,
    val name: String,
    val description: String,
    val swatchColor: Color,
    val accentColor: Color,
    val badgeText: String? = null,
    val isDark: Boolean = false
)

data class FloatingThemeConfig(
    val presetId: String,
    val backgroundBrush: Brush,
    val cardBorder: BorderStroke,
    val cardElevationDp: Int = 0,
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
    val useDynamicWallpaperColor: Boolean = true,
    val isDark: Boolean = false,
    val windowAlignment: Alignment = Alignment.Center,
    val cornerRadiusDp: Int = 28,
    val tileCornerRadiusDp: Int = 16,
    val showDragHandle: Boolean = false,
    val showHeaderBand: Boolean = false,
    val headerBandColor: Color = Color.Transparent
) {
    companion object {
        // Core Wallpaper Presets (2 color tones)
        const val PRESET_DYNAMIC_MONET = "DYNAMIC_MONET"
        const val PRESET_DARK_SMOKE = "DARK_SMOKE"

        // Distinct Wallpaper-Matched Layout/Style Designs (3 unique layouts)
        const val PRESET_TOP_DOCK = "TOP_DOCK"
        const val PRESET_BOTTOM_SHEET = "BOTTOM_SHEET"
        const val PRESET_COMPACT_HALO = "COMPACT_HALO"

        // Custom layout tuning (uses wallpaper-matched colors)
        const val PRESET_CUSTOM = "CUSTOM"

        // Legacy ID aliases kept only for migration/backwards-compat mapping inside createConfig
        const val PRESET_PURE_DARK = "PURE_DARK"
        const val PRESET_FROSTED_GLASS = "FROSTED_GLASS"

        val AVAILABLE_PRESETS = listOf(
            FloatingThemePreset(
                id = PRESET_DYNAMIC_MONET,
                name = "Wallpaper Light",
                description = "Centered light frosted card with wallpaper bottom glow",
                swatchColor = Color(0xFFF8FAFC),
                accentColor = Color(0xFF2563EB),
                badgeText = "Light • Center",
                isDark = false
            ),
            FloatingThemePreset(
                id = PRESET_DARK_SMOKE,
                name = "Wallpaper Dark",
                description = "Centered deep dark card tinted with your wallpaper's dark palette",
                swatchColor = Color(0xFF0F172A),
                accentColor = Color(0xFF93C5FD),
                badgeText = "Dark • Center",
                isDark = true
            ),
            FloatingThemePreset(
                id = PRESET_TOP_DOCK,
                name = "Top Airy Dock",
                description = "Light top-anchored floating dock with soft wallpaper mist",
                swatchColor = Color(0xFFEFF6FF),
                accentColor = Color(0xFF1D4ED8),
                badgeText = "Light • Top",
                isDark = false
            ),
            FloatingThemePreset(
                id = PRESET_BOTTOM_SHEET,
                name = "Bottom Wallpaper Drawer",
                description = "Thumb-friendly dark bottom sheet with handle pill & rich tint",
                swatchColor = Color(0xFF111827),
                accentColor = Color(0xFF60A5FA),
                badgeText = "Dark • Bottom",
                isDark = true
            ),
            FloatingThemePreset(
                id = PRESET_COMPACT_HALO,
                name = "Center Capsule",
                description = "Centered bento capsule with tinted header band & circular icons",
                swatchColor = Color(0xFFF1F5F9),
                accentColor = Color(0xFF2563EB),
                badgeText = "Circular • Center",
                isDark = false
            )
        )

        fun contrastRatio(foreground: Color, background: Color): Float {
            val l1 = foreground.luminance()
            val l2 = background.luminance()
            val lighter = maxOf(l1, l2)
            val darker = minOf(l1, l2)
            return (lighter + 0.05f) / (darker + 0.05f)
        }

        fun selectHighContrastForeground(
            background: Color,
            darkOption: Color = Color(0xFF0F172A),
            lightOption: Color = Color(0xFFF8FAFC)
        ): Color {
            val darkRatio = contrastRatio(darkOption, background)
            val lightRatio = contrastRatio(lightOption, background)
            val preferred = if (darkRatio >= lightRatio) darkOption else lightOption
            if (contrastRatio(preferred, background) >= 4.5f) return preferred
            val blackRatio = contrastRatio(Color.Black, background)
            val whiteRatio = contrastRatio(Color.White, background)
            return if (blackRatio >= whiteRatio) Color.Black else Color.White
        }

        private data class WallpaperPalette(
            val primary: Color,
            val surface: Color,
            val container: Color
        )

        private fun resolveLightWallpaperPalette(context: Context?): WallpaperPalette {
            val fallback = WallpaperPalette(
                primary = Color(0xFF1D4ED8),
                surface = Color(0xFFF8FAFC),
                container = Color(0xFFDBEAFE)
            )
            if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return fallback
            return try {
                val scheme = dynamicLightColorScheme(context)
                WallpaperPalette(
                    primary = scheme.primary,
                    surface = scheme.surface,
                    container = scheme.primaryContainer
                )
            } catch (_: Throwable) {
                fallback
            }
        }

        private fun resolveDarkWallpaperPalette(context: Context?): WallpaperPalette {
            val fallback = WallpaperPalette(
                primary = Color(0xFF93C5FD),
                surface = Color(0xFF0F172A),
                container = Color(0xFF1E293B)
            )
            if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return fallback
            return try {
                val scheme = dynamicDarkColorScheme(context)
                WallpaperPalette(
                    primary = scheme.primary,
                    surface = lerp(scheme.surface, Color.Black, 0.28f),
                    container = lerp(scheme.primaryContainer, Color(0xFF090D16), 0.35f)
                )
            } catch (_: Throwable) {
                fallback
            }
        }

        fun resolveDynamicWallpaperColor(context: Context?): Color {
            return resolveLightWallpaperPalette(context).primary
        }

        fun createConfig(
            presetId: String,
            context: Context? = null,
            useDynamicWallpaperColor: Boolean = true,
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

            val lightPalette = resolveLightWallpaperPalette(context)
            val darkPalette = resolveDarkWallpaperPalette(context)

            val safeLightAccent = if (contrastRatio(lightPalette.primary, Color.White) >= 4.5f) {
                lightPalette.primary
            } else {
                Color(0xFF1D4ED8)
            }

            fun buildWallpaperLightConfig(
                id: String,
                alignment: Alignment = Alignment.Center,
                cornerRadiusDp: Int = 28,
                tileCornerRadiusDp: Int = 16,
                showHeaderBand: Boolean = false,
                alphaBoost: Float = 0.94f
            ): FloatingThemeConfig {
                val topSurface = lerp(Color.White, lightPalette.surface, 0.45f)
                val botGlow = lerp(lightPalette.container, lightPalette.primary, 0.25f)
                return FloatingThemeConfig(
                    presetId = id,
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            topSurface.copy(alpha = alphaBoost),
                            Color(0xFAFFFFFF),
                            botGlow.copy(alpha = 0.36f)
                        )
                    ),
                    cardBorder = BorderStroke(
                        1.1.dp,
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.92f),
                                lightPalette.primary.copy(alpha = 0.28f)
                            )
                        )
                    ),
                    cardElevationDp = 0,
                    titleColor = Color(0xFF0F172A),
                    subtitleColor = Color(0xFF475569),
                    accentColor = safeLightAccent,
                    tileBackgroundColor = Color.White.copy(alpha = 0.86f),
                    tileBorder = BorderStroke(1.dp, lightPalette.primary.copy(alpha = 0.22f)),
                    statusBorderColor = Color.White,
                    dividerBrush = Brush.horizontalGradient(
                        listOf(
                            lightPalette.primary.copy(alpha = 0.08f),
                            lightPalette.primary.copy(alpha = 0.32f),
                            lightPalette.primary.copy(alpha = 0.08f)
                        )
                    ),
                    actionButtonBg = Color.White.copy(alpha = 0.84f),
                    actionButtonBorder = BorderStroke(1.dp, lightPalette.primary.copy(alpha = 0.24f)),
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
                    useDynamicWallpaperColor = true,
                    isDark = false,
                    windowAlignment = alignment,
                    cornerRadiusDp = cornerRadiusDp,
                    tileCornerRadiusDp = tileCornerRadiusDp,
                    showDragHandle = false,
                    showHeaderBand = showHeaderBand,
                    headerBandColor = if (showHeaderBand) lightPalette.container.copy(alpha = 0.55f) else Color.Transparent
                )
            }

            fun buildWallpaperDarkConfig(
                id: String,
                alignment: Alignment = Alignment.Center,
                cornerRadiusDp: Int = 28,
                tileCornerRadiusDp: Int = 16,
                showDragHandle: Boolean = false
            ): FloatingThemeConfig {
                val baseDark = lerp(Color(0xFF0B101A), darkPalette.surface, 0.55f)
                val midDark = lerp(Color(0xFF080C14), darkPalette.container, 0.32f)
                val deepDark = Color(0xFF05080F)
                val safeDarkAccent = if (contrastRatio(darkPalette.primary, baseDark) >= 4.5f) {
                    darkPalette.primary
                } else {
                    Color(0xFF93C5FD)
                }
                val topAlpha = (clampedOpacity + 0.18f).coerceAtMost(0.96f)
                val midAlpha = (clampedOpacity + 0.12f).coerceAtMost(0.95f)
                val botAlpha = (clampedOpacity + 0.16f).coerceAtMost(0.96f)

                return FloatingThemeConfig(
                    presetId = id,
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            baseDark.copy(alpha = topAlpha),
                            midDark.copy(alpha = midAlpha),
                            deepDark.copy(alpha = botAlpha)
                        )
                    ),
                    cardBorder = BorderStroke(
                        1.1.dp,
                        Brush.verticalGradient(
                            listOf(
                                darkPalette.primary.copy(alpha = 0.34f),
                                Color.White.copy(alpha = 0.14f)
                            )
                        )
                    ),
                    cardElevationDp = 0,
                    titleColor = Color(0xFFF8FAFC),
                    subtitleColor = Color(0xFFCBD5E1),
                    accentColor = safeDarkAccent,
                    tileBackgroundColor = lerp(Color(0xFF161E2E), darkPalette.container, 0.35f),
                    tileBorder = BorderStroke(1.dp, darkPalette.primary.copy(alpha = 0.24f)),
                    statusBorderColor = baseDark,
                    dividerBrush = Brush.horizontalGradient(
                        listOf(
                            darkPalette.primary.copy(alpha = 0.10f),
                            darkPalette.primary.copy(alpha = 0.38f),
                            darkPalette.primary.copy(alpha = 0.10f)
                        )
                    ),
                    actionButtonBg = Color.White.copy(alpha = 0.12f),
                    actionButtonBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                    actionButtonIconColor = Color(0xFFF8FAFC),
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
                    useDynamicWallpaperColor = true,
                    isDark = true,
                    windowAlignment = alignment,
                    cornerRadiusDp = cornerRadiusDp,
                    tileCornerRadiusDp = tileCornerRadiusDp,
                    showDragHandle = showDragHandle,
                    showHeaderBand = false,
                    headerBandColor = Color.Transparent
                )
            }

            // Normalize legacy removed presets into the clean wallpaper presets
            val normalizedId = when (presetId) {
                PRESET_DARK_SMOKE, PRESET_PURE_DARK -> PRESET_DARK_SMOKE
                PRESET_TOP_DOCK -> PRESET_TOP_DOCK
                PRESET_BOTTOM_SHEET -> PRESET_BOTTOM_SHEET
                PRESET_COMPACT_HALO -> PRESET_COMPACT_HALO
                PRESET_CUSTOM -> PRESET_CUSTOM
                else -> PRESET_DYNAMIC_MONET
            }

            return when (normalizedId) {
                PRESET_DARK_SMOKE -> buildWallpaperDarkConfig(
                    id = PRESET_DARK_SMOKE,
                    alignment = Alignment.Center,
                    cornerRadiusDp = 28,
                    tileCornerRadiusDp = 16
                )

                PRESET_TOP_DOCK -> buildWallpaperLightConfig(
                    id = PRESET_TOP_DOCK,
                    alignment = Alignment.TopCenter,
                    cornerRadiusDp = 24,
                    tileCornerRadiusDp = 20,
                    showHeaderBand = false,
                    alphaBoost = (clampedOpacity + 0.16f).coerceIn(0.84f, 0.96f)
                )

                PRESET_BOTTOM_SHEET -> buildWallpaperDarkConfig(
                    id = PRESET_BOTTOM_SHEET,
                    alignment = Alignment.BottomCenter,
                    cornerRadiusDp = 30,
                    tileCornerRadiusDp = 18,
                    showDragHandle = true
                )

                PRESET_COMPACT_HALO -> buildWallpaperLightConfig(
                    id = PRESET_COMPACT_HALO,
                    alignment = Alignment.Center,
                    cornerRadiusDp = 32,
                    tileCornerRadiusDp = 50, // circular icon tiles
                    showHeaderBand = true,
                    alphaBoost = 0.95f
                )

                PRESET_CUSTOM -> {
                    // Custom Studio preserves full layout customization while keeping colors wallpaper-driven
                    if (customBgColor == 0xFF0F172A || customBgColor == 0xFF1E293B) {
                        buildWallpaperDarkConfig(
                            id = PRESET_CUSTOM,
                            alignment = Alignment.Center,
                            cornerRadiusDp = 28,
                            tileCornerRadiusDp = 16
                        )
                    } else {
                        buildWallpaperLightConfig(
                            id = PRESET_CUSTOM,
                            alignment = Alignment.Center,
                            cornerRadiusDp = 28,
                            tileCornerRadiusDp = 16,
                            alphaBoost = (clampedOpacity + 0.16f).coerceIn(0.82f, 0.98f)
                        )
                    }
                }

                else -> buildWallpaperLightConfig(
                    id = PRESET_DYNAMIC_MONET,
                    alignment = Alignment.Center,
                    cornerRadiusDp = 28,
                    tileCornerRadiusDp = 16
                )
            }
        }
    }
}
