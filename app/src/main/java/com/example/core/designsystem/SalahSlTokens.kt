package com.example.core.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SalahSlExtendedColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val secondary: Color,
    val popover: Color,
    val foreground: Color,
    val mutedForeground: Color,
    val border: Color,
    val accent: Color,
    val accentFill: Color,
    val accentBorder: Color,
    val stickyTodayBg: Color,
    val indicatorDot: Color,
    val warningFill: Color,
    val warningBorder: Color,
    val warningText: Color,
    val success: Color,
    val error: Color,
    val fridayWash: Color,
    val sunriseSurface: Color,
    val primaryButtonBg: Color,
    val primaryButtonFg: Color,
)

val DarkSalahSlColors = SalahSlExtendedColors(
    isDark = true,
    background = Color(0xFF000000),
    card = Color(0xFF0A0A0A),
    secondary = Color(0xFF121212),
    popover = Color(0xFF0A0A0A),
    foreground = Color(0xFFF5F5F5),
    mutedForeground = Color(0xFFA1A1AA),
    border = Color(0xFF212121),
    accent = Color(0xFF34D399),
    accentFill = Color(0x1410B981),      // rgba(16, 185, 129, 0.08)
    accentBorder = Color(0x7310B981),    // rgba(16, 185, 129, 0.45)
    stickyTodayBg = Color(0xFF07261D),   // opaque dark emerald
    indicatorDot = Color(0xFF10B981),
    warningFill = Color(0x1AF59E0B),     // rgba(245, 158, 11, 0.10)
    warningBorder = Color(0x4DF59E0B),   // rgba(245, 158, 11, 0.30)
    warningText = Color(0xFFFCD34D),
    success = Color(0xFF22C55E),
    error = Color(0xFFEF4444),
    fridayWash = Color(0xFF111315),
    sunriseSurface = Color(0xFF070707),
    primaryButtonBg = Color(0xFFF5F5F5),
    primaryButtonFg = Color(0xFF000000),
)

val LightSalahSlColors = SalahSlExtendedColors(
    isDark = false,
    background = Color(0xFFF5F5F5),
    card = Color(0xFFF2F2F2),
    secondary = Color(0xFFEDEDED),
    popover = Color(0xFFFAFAFA),
    foreground = Color(0xFF0A0A0A),
    mutedForeground = Color(0xFF63636B), // >= 5.2:1 contrast on #F2F2F2
    border = Color(0xFFD4D4D4),
    accent = Color(0xFF047857),
    accentFill = Color(0x1410B981),
    accentBorder = Color(0x7310B981),
    stickyTodayBg = Color(0xFFECFDF5),   // opaque light emerald
    indicatorDot = Color(0xFF10B981),
    warningFill = Color(0x1AF59E0B),
    warningBorder = Color(0x59D97706),
    warningText = Color(0xFF92400E),
    success = Color(0xFF16A34A),
    error = Color(0xFFDC2626),
    fridayWash = Color(0xFFEAECEF),
    sunriseSurface = Color(0xFFF7F7F7),
    primaryButtonBg = Color(0xFF171717),
    primaryButtonFg = Color(0xFFFAFAFA),
)

val SalahSlDarkColorScheme = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF002116),
    primaryContainer = Color(0xFF07261D),
    onPrimaryContainer = Color(0xFF6EE7B7),
    secondary = Color(0xFF18181B),
    onSecondary = Color(0xFFF5F5F5),
    secondaryContainer = Color(0xFF121212),
    onSecondaryContainer = Color(0xFFE4E4E7),
    tertiary = Color(0xFF10B981),
    onTertiary = Color(0xFF002116),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF121212),
    onSurfaceVariant = Color(0xFFA1A1AA),
    outline = Color(0xFF212121),
    outlineVariant = Color(0xFF27272A),
    error = Color(0xFFEF4444),
    onError = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF0E0E0E),
    surfaceContainerHigh = Color(0xFF141414),
    surfaceContainerHighest = Color(0xFF1A1A1A),
)

val SalahSlLightColorScheme = lightColorScheme(
    primary = Color(0xFF047857),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFECFDF5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFFEDEDED),
    onSecondary = Color(0xFF0A0A0A),
    secondaryContainer = Color(0xFFE5E5E5),
    onSecondaryContainer = Color(0xFF171717),
    tertiary = Color(0xFF10B981),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F5F5),
    onBackground = Color(0xFF0A0A0A),
    surface = Color(0xFFF2F2F2),
    onSurface = Color(0xFF0A0A0A),
    surfaceVariant = Color(0xFFEDEDED),
    onSurfaceVariant = Color(0xFF63636B),
    outline = Color(0xFFD4D4D4),
    outlineVariant = Color(0xFFE5E5E5),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainer = Color(0xFFF2F2F2),
    surfaceContainerHigh = Color(0xFFEDEDED),
    surfaceContainerHighest = Color(0xFFE5E5E5),
)

val LocalSalahSlColors = staticCompositionLocalOf { DarkSalahSlColors }
