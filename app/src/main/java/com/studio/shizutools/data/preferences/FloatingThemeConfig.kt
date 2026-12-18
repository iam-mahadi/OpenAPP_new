package com.studio.shizutools.data.preferences

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class FloatingThemePreset(
    val id: String,
    val name: String,
    val description: String,
    val swatchColor: Color,
    val accentColor: Color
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
    val iconTileSizeDp: Int = 54,
    val iconSizeDp: Int = 40,
    val gridColumns: Int = 3
) {
    companion object {
        const val PRESET_FROSTED_GLASS = "FROSTED_GLASS"
        const val PRESET_DARK_SMOKE = "DARK_SMOKE"
        const val PRESET_PURE_DARK = "PURE_DARK"
        const val PRESET_OCEAN_CYAN = "OCEAN_CYAN"
        const val PRESET_LAVENDER_FROST = "LAVENDER_FROST"
        const val PRESET_EMERALD_MINT = "EMERALD_MINT"
        const val PRESET_CUSTOM = "CUSTOM"

        val AVAILABLE_PRESETS = listOf(
            FloatingThemePreset(
                id = PRESET_FROSTED_GLASS,
                name = "Frosted Glass",
                description = "Soft translucent acrylic with clean blue accents",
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
            ),
            FloatingThemePreset(
                id = PRESET_OCEAN_CYAN,
                name = "Ocean Cyan",
                description = "Vibrant deep cyan glass with neon glow",
                swatchColor = Color(0xFF0C4A6E),
                accentColor = Color(0xFF38BDF8)
            ),
            FloatingThemePreset(
                id = PRESET_LAVENDER_FROST,
                name = "Lavender Frost",
                description = "Soft violet-purple pastel translucent glass",
                swatchColor = Color(0xFFEDE9FE),
                accentColor = Color(0xFF7C3AED)
            ),
            FloatingThemePreset(
                id = PRESET_EMERALD_MINT,
                name = "Emerald Mint",
                description = "Fresh botanical glass with bright accents",
                swatchColor = Color(0xFFD1FAE5),
                accentColor = Color(0xFF059669)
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

        fun createConfig(
            presetId: String,
            customBgColor: Long = 0xFFF1F5F9,
            customOpacity: Float = 0.72f,
            customScrimDim: Float = 0.28f,
            customWidthDp: Int = 340,
            customIconTileDp: Int = 54,
            customColumns: Int = 3
        ): FloatingThemeConfig {
            val clampedOpacity = customOpacity.coerceIn(0.20f, 1.0f)
            val clampedScrimDim = customScrimDim.coerceIn(0.0f, 0.65f)
            val scrimColor = Color.Black.copy(alpha = clampedScrimDim)

            val iconTileSize = customIconTileDp.coerceIn(44, 64)
            val iconSize = (iconTileSize * 0.74f).toInt()
            val windowWidth = customWidthDp.coerceIn(280, 380)
            val columns = customColumns.coerceIn(3, 4)

            return when (presetId) {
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
                    accentColor = Color(0xFF60A5FA),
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
                    iconTileSizeDp = iconTileSize,
                    iconSizeDp = iconSize,
                    gridColumns = columns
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
                    accentColor = Color(0xFF10B981),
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
                    iconTileSizeDp = iconTileSize,
                    iconSizeDp = iconSize,
                    gridColumns = columns
                )

                PRESET_OCEAN_CYAN -> FloatingThemeConfig(
                    presetId = PRESET_OCEAN_CYAN,
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            Color(0xE60C4A6E),
                            Color(0xD9082F49),
                            Color(0xCC041F33)
                        )
                    ),
                    cardBorder = BorderStroke(1.2.dp, Color(0x7038BDF8)),
                    titleColor = Color(0xFFF0F9FF),
                    subtitleColor = Color(0xFF7DD3FC),
                    accentColor = Color(0xFF38BDF8),
                    tileBackgroundColor = Color(0x3038BDF8),
                    tileBorder = BorderStroke(1.dp, Color(0x5038BDF8)),
                    statusBorderColor = Color(0xFF082F49),
                    dividerBrush = Brush.horizontalGradient(
                        listOf(Color(0x1038BDF8), Color(0x5038BDF8), Color(0x1038BDF8))
                    ),
                    actionButtonBg = Color(0x3538BDF8),
                    actionButtonBorder = BorderStroke(1.dp, Color(0x6038BDF8)),
                    actionButtonIconColor = Color(0xFFE0F2FE),
                    scrimColor = Color.Black.copy(alpha = 0.38f),
                    windowWidthDp = windowWidth,
                    iconTileSizeDp = iconTileSize,
                    iconSizeDp = iconSize,
                    gridColumns = columns
                )

                PRESET_LAVENDER_FROST -> FloatingThemeConfig(
                    presetId = PRESET_LAVENDER_FROST,
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            Color(0xDEFAF5FF),
                            Color(0xCDF3E8FF),
                            Color(0xBAE9D5FF)
                        )
                    ),
                    cardBorder = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.90f)),
                    titleColor = Color(0xFF2E1065),
                    subtitleColor = Color(0xFF6B21A8),
                    accentColor = Color(0xFF7C3AED),
                    tileBackgroundColor = Color.White.copy(alpha = 0.65f),
                    tileBorder = BorderStroke(1.dp, Color(0x70C084FC)),
                    statusBorderColor = Color.White,
                    dividerBrush = Brush.horizontalGradient(
                        listOf(Color(0x157C3AED), Color(0x407C3AED), Color(0x157C3AED))
                    ),
                    actionButtonBg = Color.White.copy(alpha = 0.70f),
                    actionButtonBorder = BorderStroke(1.dp, Color(0x60C084FC)),
                    actionButtonIconColor = Color(0xFF4C1D95),
                    scrimColor = Color.Black.copy(alpha = 0.28f),
                    windowWidthDp = windowWidth,
                    iconTileSizeDp = iconTileSize,
                    iconSizeDp = iconSize,
                    gridColumns = columns
                )

                PRESET_EMERALD_MINT -> FloatingThemeConfig(
                    presetId = PRESET_EMERALD_MINT,
                    backgroundBrush = Brush.verticalGradient(
                        listOf(
                            Color(0xDEF0FDF4),
                            Color(0xCDDCFCE7),
                            Color(0xBABBF7D0)
                        )
                    ),
                    cardBorder = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.90f)),
                    titleColor = Color(0xFF064E3B),
                    subtitleColor = Color(0xFF047857),
                    accentColor = Color(0xFF059669),
                    tileBackgroundColor = Color.White.copy(alpha = 0.65f),
                    tileBorder = BorderStroke(1.dp, Color(0x7034D399)),
                    statusBorderColor = Color.White,
                    dividerBrush = Brush.horizontalGradient(
                        listOf(Color(0x15059669), Color(0x40059669), Color(0x15059669))
                    ),
                    actionButtonBg = Color.White.copy(alpha = 0.70f),
                    actionButtonBorder = BorderStroke(1.dp, Color(0x6034D399)),
                    actionButtonIconColor = Color(0xFF064E3B),
                    scrimColor = Color.Black.copy(alpha = 0.28f),
                    windowWidthDp = windowWidth,
                    iconTileSizeDp = iconTileSize,
                    iconSizeDp = iconSize,
                    gridColumns = columns
                )

                PRESET_CUSTOM -> {
                    val baseColor = Color(customBgColor)
                    // Compute luminance to determine optimal dark/light contrast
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
                        accentColor = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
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
                        iconTileSizeDp = iconTileSize,
                        iconSizeDp = iconSize,
                        gridColumns = columns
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
                    accentColor = Color(0xFF2563EB),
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
                    iconTileSizeDp = iconTileSize,
                    iconSizeDp = iconSize,
                    gridColumns = columns
                )
            }
        }
    }
}
