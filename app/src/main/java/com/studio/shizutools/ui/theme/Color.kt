package com.studio.shizutools.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val PurplePrimary = Color(0xFF6750A4)
val PurpleOnPrimary = Color(0xFFFFFFFF)
val PurplePrimaryContainer = Color(0xFFEADDFF)
val PurpleOnPrimaryContainer = Color(0xFF21005D)

val BlueSecondaryContainer = Color(0xFFD0E4FF)
val BlueOnSecondaryContainer = Color(0xFF001D35)

val DarkBackground = Color(0xFF141218)
val DarkSurface = Color(0xFF1D1B20)
val DarkSurfaceVariant = Color(0xFF49454F)

val LightBackground = Color(0xFFFDF8FF)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF3EDF7)
val LightOutline = Color(0xFFCAC4D0)

// Light-surface WCAG AA (>= 4.5:1) status colors
val StatusGreen = Color(0xFF146C2E)
val StatusRed = Color(0xFFB3261E)
val StatusOrange = Color(0xFFB45309)

// Dark-surface WCAG AA (>= 4.5:1) status colors
val StatusGreenDark = Color(0xFF4ADE80)
val StatusRedDark = Color(0xFFF87171)

// High-contrast status indicator dot colors
val StatusDotFrozenLight = Color(0xFFB91C1C)
val StatusDotActiveLight = Color(0xFF15803D)
val StatusDotFrozenDark = Color(0xFFF87171)
val StatusDotActiveDark = Color(0xFF4ADE80)

val FrozenBadgeBg = Color(0xFFF2B8B5)
val FrozenBadgeText = Color(0xFF601410)
val ActiveBadgeBg = Color(0xFFC2E7FF)
val ActiveBadgeText = Color(0xFF004A77)

// High-contrast tonal colors for Dark Mode
val FrozenBadgeBgDark = Color(0xFF93000A)
val FrozenBadgeTextDark = Color(0xFFFFB4AB)
val ActiveBadgeBgDark = Color(0xFF14532D)
val ActiveBadgeTextDark = Color(0xFF86EFAC)

@Composable
fun adaptiveStatusGreen(): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (isDark) StatusGreenDark else StatusGreen
}

@Composable
fun adaptiveStatusRed(): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (isDark) StatusRedDark else StatusRed
}

@Composable
fun adaptiveStatusRedContent(): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (isDark) Color(0xFF2D0606) else Color.White
}
