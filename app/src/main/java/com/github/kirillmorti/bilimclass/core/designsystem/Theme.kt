/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Material You / Material 3 Expressive styling matching Clasp Figma spec.
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AppShapeStyle { ROUNDED, SOFT, EXPRESSIVE }

data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.DARK,
    val amoled: Boolean = false,
    val textScale: Float = 1f,
    val shapeStyle: AppShapeStyle = AppShapeStyle.EXPRESSIVE,
)

val LocalAppShapeStyle = staticCompositionLocalOf { AppShapeStyle.EXPRESSIVE }

/** Палитра из раздела 6 макета Figma (тёмная тема Clasp). */
object ClaspColors {
    val Background = Color(0xFF1C1B1F)
    val Surface = Color(0xFF2B2930)
    val SurfaceVariant = Color(0xFF36343B)
    val PrimaryContainer = Color(0xFF6A4358)
    val Primary = Color(0xFFF2B8D6)
    val OnPrimary = Color(0xFF4F2140)
    val OnPrimaryContainer = Color(0xFFF7D9EA)
    val TextPrimary = Color(0xFFE6E1E5)
    val TextSecondary = Color(0xFFCAC4D0)
    val TextMuted = Color(0xFF938F99)
    val Outline = Color(0xFF49454F)
    val NavBarBackground = Color(0xFF211F26)
    val ProgressTrack = Color(0xFF3A3740)

    val Grade5Text = Color(0xFF8FD9A0)
    val Grade5Container = Color(0xFF1F4A2E)
    val Grade4Text = Color(0xFFA9C8FF)
    val Grade4Container = Color(0xFF1F3A5C)
    val Grade3Text = Color(0xFFF5C27A)
    val Grade3Container = Color(0xFF5A4220)
    val Grade2Text = Color(0xFFFFAFA8)
    val Grade2Container = Color(0xFF5C2A27)

    val LogoTile = Color(0xFF594163)
    val LogoRingAccent = Color(0xFFE2B4E8)
}

private val FallbackDark = darkColorScheme(
    primary = ClaspColors.Primary,
    onPrimary = ClaspColors.OnPrimary,
    primaryContainer = ClaspColors.PrimaryContainer,
    onPrimaryContainer = ClaspColors.OnPrimaryContainer,
    secondary = ClaspColors.Grade4Text,
    onSecondary = Color(0xFF102A47),
    secondaryContainer = ClaspColors.Grade4Container,
    onSecondaryContainer = ClaspColors.Grade4Text,
    tertiary = ClaspColors.Grade5Text,
    onTertiary = Color(0xFF0E331A),
    tertiaryContainer = ClaspColors.Grade5Container,
    onTertiaryContainer = ClaspColors.Grade5Text,
    background = ClaspColors.Background,
    onBackground = ClaspColors.TextPrimary,
    surface = ClaspColors.Surface,
    onSurface = ClaspColors.TextPrimary,
    surfaceVariant = ClaspColors.SurfaceVariant,
    onSurfaceVariant = ClaspColors.TextSecondary,
    surfaceContainerLowest = ClaspColors.NavBarBackground,
    surfaceContainerLow = ClaspColors.Surface,
    surfaceContainer = ClaspColors.Surface,
    surfaceContainerHigh = ClaspColors.SurfaceVariant,
    surfaceContainerHighest = ClaspColors.SurfaceVariant,
    outline = ClaspColors.Outline,
    outlineVariant = ClaspColors.Outline,
    error = ClaspColors.Grade2Text,
    onError = Color(0xFF451210),
    errorContainer = ClaspColors.Grade2Container,
    onErrorContainer = ClaspColors.Grade2Text,
)

private val FallbackLight = lightColorScheme(
    primary = Color(0xFF8B4A6B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF7D9EC),
    onPrimaryContainer = Color(0xFF3A2230),
    secondary = Color(0xFF625B71),
    secondaryContainer = Color(0xFFE8DEF8),
    onSecondaryContainer = Color(0xFF1D192B),
    tertiary = Color(0xFF3F6B47),
    tertiaryContainer = Color(0xFFB7ECBC),
    onTertiaryContainer = Color(0xFF1F3524),
    background = Color(0xFFFDF7FB),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF3EDF7),
    onSurfaceVariant = Color(0xFF49454F),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

@Composable
fun BilimClassTheme(
    settings: ThemeSettings = ThemeSettings(),
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val base: ColorScheme = if (dark) FallbackDark else FallbackLight

    val resolved = if (dark && settings.amoled) {
        base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0C),
            surfaceContainer = Color(0xFF0E0E11),
            surfaceContainerHigh = Color(0xFF141418),
            surfaceContainerHighest = Color(0xFF19191E),
            surfaceVariant = Color(0xFF141418),
            surfaceTint = Color.Black,
            outline = Color(0xFF2A2A2E),
            outlineVariant = Color(0xFF1C1C20),
        )
    } else base

    val typography = remember(settings.textScale) { scaledTypography(settings.textScale) }
    CompositionLocalProvider(LocalAppShapeStyle provides settings.shapeStyle) {
        MaterialTheme(
            colorScheme = resolved,
            typography = typography,
            content = content,
        )
    }
}

/** Типографика Roboto по спецификации раздела 5 макета Figma (Medium 500 для заголовков и акцентов). */
val ExpressiveTypography = Typography(
    displayLarge = TextStyle(fontSize = 56.sp, fontWeight = FontWeight.Medium, lineHeight = 64.sp),
    displayMedium = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Medium, lineHeight = 48.sp),
    displaySmall = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.Medium, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Medium, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Medium, lineHeight = 28.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Medium, lineHeight = 26.sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp),
    titleSmall = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp),
)

private fun scaledTypography(scale: Float): Typography {
    if (scale == 1f) return ExpressiveTypography
    fun TextStyle.rescale(): TextStyle = copy(
        fontSize = if (fontSize == TextUnit.Unspecified) fontSize else fontSize * scale,
        lineHeight = if (lineHeight == TextUnit.Unspecified) lineHeight else lineHeight * scale,
    )
    return ExpressiveTypography.copy(
        displayLarge = ExpressiveTypography.displayLarge.rescale(),
        displayMedium = ExpressiveTypography.displayMedium.rescale(),
        displaySmall = ExpressiveTypography.displaySmall.rescale(),
        headlineLarge = ExpressiveTypography.headlineLarge.rescale(),
        headlineMedium = ExpressiveTypography.headlineMedium.rescale(),
        headlineSmall = ExpressiveTypography.headlineSmall.rescale(),
        titleLarge = ExpressiveTypography.titleLarge.rescale(),
        titleMedium = ExpressiveTypography.titleMedium.rescale(),
        titleSmall = ExpressiveTypography.titleSmall.rescale(),
        bodyLarge = ExpressiveTypography.bodyLarge.rescale(),
        bodyMedium = ExpressiveTypography.bodyMedium.rescale(),
        bodySmall = ExpressiveTypography.bodySmall.rescale(),
        labelLarge = ExpressiveTypography.labelLarge.rescale(),
        labelMedium = ExpressiveTypography.labelMedium.rescale(),
        labelSmall = ExpressiveTypography.labelSmall.rescale(),
    )
}
