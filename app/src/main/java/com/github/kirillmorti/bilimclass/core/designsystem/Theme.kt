/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Material You / Material 3 Expressive styling. Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** По умолчанию безопасные скругления: фигурные «лепестки» могут срезать текст. */
enum class AppShapeStyle { ROUNDED, SOFT, EXPRESSIVE }

data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val amoled: Boolean = false,
    val textScale: Float = 1f,
    val shapeStyle: AppShapeStyle = AppShapeStyle.ROUNDED,
)

val LocalAppShapeStyle = staticCompositionLocalOf { AppShapeStyle.ROUNDED }

private val FallbackDark = darkColorScheme(
    primary = Color(0xFFF2C6E2),
    onPrimary = Color(0xFF3A2230),
    primaryContainer = Color(0xFF5C3F4F),
    onPrimaryContainer = Color(0xFFF7D9EC),
    secondary = Color(0xFFCCC2DC),
    onSecondary = Color(0xFF2E2A36),
    secondaryContainer = Color(0xFF3A3740),
    onSecondaryContainer = Color(0xFFE6E1E5),
    tertiary = Color(0xFF8FD694),
    onTertiary = Color(0xFF1F3524),
    tertiaryContainer = Color(0xFF2E4A33),
    onTertiaryContainer = Color(0xFFB7ECBC),
    background = Color(0xFF1A191D),
    onBackground = Color(0xFFE6E1E5),
    surface = Color(0xFF2A282E),
    onSurface = Color(0xFFE6E1E5),
    surfaceVariant = Color(0xFF333037),
    onSurfaceVariant = Color(0xFFB9B3BC),
    outline = Color(0xFF7A7580),
    outlineVariant = Color(0xFF49454F),
    error = Color(0xFFE89A9A),
    onError = Color(0xFF3B1A1A),
    errorContainer = Color(0xFF4A2A2A),
    onErrorContainer = Color(0xFFF7C7C7),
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

/**
 * На Android 12+ (API 31) схема берётся из обоев пользователя — Material You.
 * AMOLED-режим делает фон чисто чёрным (#000000), а поверхности — почти чёрными.
 */
@Composable
fun BilimClassTheme(
    settings: ThemeSettings = ThemeSettings(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // Дизайн зафиксирован: используем собственную палитру, чтобы интерфейс
    // выглядел одинаково на всех устройствах (без «случайных» цветов обоев).
    val base: ColorScheme = if (dark) FallbackDark else FallbackLight

    val resolved = if (dark && settings.amoled) {
        base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceVariant = Color(0xFF0B0B0D),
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

/** Крупная, «выразительная» типографика Material 3 Expressive. */
val ExpressiveTypography = Typography(
    displayLarge = TextStyle(fontSize = 57.sp, fontWeight = FontWeight.Bold, lineHeight = 64.sp),
    displayMedium = TextStyle(fontSize = 45.sp, fontWeight = FontWeight.Bold, lineHeight = 52.sp),
    displaySmall = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.Bold, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
)

/** Масштабируем все стили, включая те, что идут от Material по умолчанию. */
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
