package com.example.core.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SalahSlExtendedColors(
    val isDark: Boolean,
    val background: Color,       // bg-canvas
    val card: Color,             // bg-surface-1
    val secondary: Color,        // bg-surface-2
    val popover: Color,
    val foreground: Color,
    val mutedForeground: Color,
    val border: Color,           // border-hairline
    val accent: Color,           // readable emerald text/icons
    val accentSolid: Color,      // saturated emerald CTA/bars (#10B981)
    val accentFill: Color,       // bg-accent-tint (#0D261D)
    val accentBorder: Color,     // border-active (rgba(16, 185, 129, 0.35))
    val stickyTodayBg: Color,
    val indicatorDot: Color,
    val warningFill: Color,
    val warningBorder: Color,
    val warningText: Color,
    val success: Color,
    val error: Color,
    val fridayWash: Color,
    val fridayIndicator: Color,
    val sunriseSurface: Color,
    val primaryButtonBg: Color,
    val primaryButtonFg: Color,
)

val DarkSalahSlColors = SalahSlExtendedColors(
    isDark = true,
    background = Color(0xFF070A09),      // bg-canvas: true OLED-friendly with subtle cool-green undertone
    card = Color(0xFF0F1412),            // bg-surface-1: grouped containers
    secondary = Color(0xFF161E1B),       // bg-surface-2: elevated controls, chips, secondary buttons
    popover = Color(0xFF121816),
    foreground = Color(0xFFF3F6F4),
    mutedForeground = Color(0xFF93A19B),
    border = Color(0x10FFFFFF),          // border-hairline: rgba(255, 255, 255, 0.06)
    accent = Color(0xFF34D399),          // crisp emerald text/icons on dark emerald surfaces
    accentSolid = Color(0xFF10B981),     // primary emerald accent
    accentFill = Color(0xFF0D261D),      // bg-accent-tint: active prayer & hero surface
    accentBorder = Color(0x5910B981),    // border-active: rgba(16, 185, 129, 0.35)
    stickyTodayBg = Color(0xFF0D261D),
    indicatorDot = Color(0xFF22C55E),
    warningFill = Color(0x1CF59E0B),
    warningBorder = Color(0x52F59E0B),
    warningText = Color(0xFFFCD34D),
    success = Color(0xFF22C55E),
    error = Color(0xFFEF4444),
    fridayWash = Color(0xFF131915),
    fridayIndicator = Color(0xFFF59E0B), // warm gold Jumu'ah indicator
    sunriseSurface = Color(0xFF0B100E),
    primaryButtonBg = Color(0xFF10B981), // saturated emerald CTA
    primaryButtonFg = Color(0xFF04140E), // deep dark-emerald legible text
)

val LightSalahSlColors = SalahSlExtendedColors(
    isDark = false,
    background = Color(0xFFF4F6F5),
    card = Color(0xFFFFFFFF),
    secondary = Color(0xFFEAF0ED),
    popover = Color(0xFFFFFFFF),
    foreground = Color(0xFF0C1411),
    mutedForeground = Color(0xFF55645E), // >= 5.5:1 contrast on #FFFFFF
    border = Color(0x14000000),          // hairline rgba(0, 0, 0, 0.08)
    accent = Color(0xFF047857),
    accentSolid = Color(0xFF059669),
    accentFill = Color(0xFFE6F7F0),
    accentBorder = Color(0x59059669),
    stickyTodayBg = Color(0xFFE6F7F0),
    indicatorDot = Color(0xFF10B981),
    warningFill = Color(0x1AF59E0B),
    warningBorder = Color(0x59D97706),
    warningText = Color(0xFF92400E),
    success = Color(0xFF16A34A),
    error = Color(0xFFDC2626),
    fridayWash = Color(0xFFFBF8F0),
    fridayIndicator = Color(0xFFD97706),
    sunriseSurface = Color(0xFFF7FAF8),
    primaryButtonBg = Color(0xFF059669),
    primaryButtonFg = Color(0xFFFFFFFF),
)

val SalahSlDarkColorScheme = darkColorScheme(
    primary = Color(0xFF10B981),
    onPrimary = Color(0xFF04140E),
    primaryContainer = Color(0xFF0D261D),
    onPrimaryContainer = Color(0xFF6EE7B7),
    secondary = Color(0xFF161E1B),
    onSecondary = Color(0xFFF3F6F4),
    secondaryContainer = Color(0xFF161E1B),
    onSecondaryContainer = Color(0xFFE2EBE7),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF04140E),
    background = Color(0xFF070A09),
    onBackground = Color(0xFFF3F6F4),
    surface = Color(0xFF0F1412),
    onSurface = Color(0xFFF3F6F4),
    surfaceVariant = Color(0xFF161E1B),
    onSurfaceVariant = Color(0xFF93A19B),
    outline = Color(0x1FFFFFFF),
    outlineVariant = Color(0x10FFFFFF),
    error = Color(0xFFEF4444),
    onError = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFF070A09),
    surfaceContainerLow = Color(0xFF0C100E),
    surfaceContainer = Color(0xFF0F1412),
    surfaceContainerHigh = Color(0xFF161E1B),
    surfaceContainerHighest = Color(0xFF1D2723),
)

val SalahSlLightColorScheme = lightColorScheme(
    primary = Color(0xFF059669),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6F7F0),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFFEAF0ED),
    onSecondary = Color(0xFF0C1411),
    secondaryContainer = Color(0xFFE1EAE6),
    onSecondaryContainer = Color(0xFF14211C),
    tertiary = Color(0xFF10B981),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F6F5),
    onBackground = Color(0xFF0C1411),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0C1411),
    surfaceVariant = Color(0xFFEAF0ED),
    onSurfaceVariant = Color(0xFF55645E),
    outline = Color(0x24000000),
    outlineVariant = Color(0x14000000),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFCFB),
    surfaceContainer = Color(0xFFF4F6F5),
    surfaceContainerHigh = Color(0xFFEAF0ED),
    surfaceContainerHighest = Color(0xFFE1EAE6),
)

val LocalSalahSlColors = staticCompositionLocalOf { DarkSalahSlColors }
