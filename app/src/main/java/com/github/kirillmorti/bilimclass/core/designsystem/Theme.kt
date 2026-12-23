/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Material You / Material 3 Expressive styling matching Clasp Figma spec.
 * Contains no code from the official app.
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.github.kirillmorti.bilimclass.core.util.findActivity

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AppShapeStyle { ROUNDED, SOFT, EXPRESSIVE }

data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.DARK,
    val amoled: Boolean = false,
    val textScale: Float = 1f,
    val shapeStyle: AppShapeStyle = AppShapeStyle.EXPRESSIVE,
    val accent: AccentTheme = AccentTheme.BLOSSOM,
)

val LocalAppShapeStyle = staticCompositionLocalOf { AppShapeStyle.EXPRESSIVE }

/**
 * Цвета, которых нет в Material-схеме: оценки, приглушённый текст, дорожки прогресса.
 * У тёмной и светлой темы свои значения, поэтому читаются только из композиции.
 */
@Immutable
data class ClaspPalette(
    val textMuted: Color,
    val outline: Color,
    val progressTrack: Color,
    val grade5Text: Color,
    val grade5Container: Color,
    val grade4Text: Color,
    val grade4Container: Color,
    val grade3Text: Color,
    val grade3Container: Color,
    val grade2Text: Color,
    val grade2Container: Color,
)

private val DarkGrades = ClaspPalette(
    textMuted = Color(0xFFA19CA8),
    outline = Color(0xFF49454F),
    progressTrack = Color(0xFF3A3740),
    grade5Text = Color(0xFF8FD9A0),
    grade5Container = Color(0xFF1F4A2E),
    grade4Text = Color(0xFFA9C8FF),
    grade4Container = Color(0xFF1F3A5C),
    grade3Text = Color(0xFFF5C27A),
    grade3Container = Color(0xFF5A4220),
    grade2Text = Color(0xFFFFAFA8),
    grade2Container = Color(0xFF5C2A27),
)

private val LightGrades = ClaspPalette(
    textMuted = Color(0xFF6B6673),
    outline = Color(0xFFCAC4D0),
    progressTrack = Color(0xFFE4DEE8),
    grade5Text = Color(0xFF14602D),
    grade5Container = Color(0xFFC9F0D1),
    grade4Text = Color(0xFF17477F),
    grade4Container = Color(0xFFD3E4FF),
    grade3Text = Color(0xFF6F4600),
    grade3Container = Color(0xFFFFE0B2),
    grade2Text = Color(0xFF8C1D18),
    grade2Container = Color(0xFFFFDAD6),
)

private val LocalClaspPalette = staticCompositionLocalOf { DarkGrades }

object ClaspColors {
    val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.textMuted
    val Outline: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.outline
    val ProgressTrack: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.progressTrack
    val PrimaryContainer: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val OnPrimaryContainer: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onPrimaryContainer
    val Grade5Text: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.grade5Text
    val Grade5Container: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.grade5Container
    val Grade4Text: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.grade4Text
    val Grade4Container: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.grade4Container
    val Grade3Text: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.grade3Text
    val Grade3Container: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.grade3Container
    val Grade2Text: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.grade2Text
    val Grade2Container: Color @Composable @ReadOnlyComposable get() = LocalClaspPalette.current.grade2Container
}

/** Акцент темы. DYNAMIC берёт цвета обоев (Material You, Android 12+). */
enum class AccentTheme { BLOSSOM, OCEAN, FOREST, SUNSET, GRAPE, DYNAMIC }

val dynamicColorSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Опорные цвета акцента: всё остальное в схеме выводится из них. */
private data class AccentTones(
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkContainer: Color,
    val darkOnContainer: Color,
    val lightPrimary: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
)

private fun AccentTheme.tones(): AccentTones = when (this) {
    AccentTheme.OCEAN -> AccentTones(
        Color(0xFF9CCBFB), Color(0xFF003352), Color(0xFF1D4A6E), Color(0xFFD0E5FF),
        Color(0xFF1F6294), Color(0xFFCFE5FF), Color(0xFF001D33),
    )
    AccentTheme.FOREST -> AccentTones(
        Color(0xFF9BD6A5), Color(0xFF003917), Color(0xFF275235), Color(0xFFC5EFCB),
        Color(0xFF2C6A43), Color(0xFFC3EFCD), Color(0xFF00210E),
    )
    AccentTheme.SUNSET -> AccentTones(
        Color(0xFFFFB68E), Color(0xFF552000), Color(0xFF703A1C), Color(0xFFFFDBC9),
        Color(0xFF9A4521), Color(0xFFFFDBCC), Color(0xFF370E00),
    )
    AccentTheme.GRAPE -> AccentTones(
        Color(0xFFCDBDFF), Color(0xFF35167E), Color(0xFF4B3C85), Color(0xFFE8DDFF),
        Color(0xFF6348B0), Color(0xFFE8DDFF), Color(0xFF1F0061),
    )
    AccentTheme.BLOSSOM, AccentTheme.DYNAMIC -> AccentTones(
        Color(0xFFF2B8D6), Color(0xFF4F2140), Color(0xFF6A4358), Color(0xFFF7D9EA),
        Color(0xFF8B4A6B), Color(0xFFF7D9EC), Color(0xFF3A2230),
    )
}

/** Основной цвет для кружка выбора в настройках. */
fun AccentTheme.previewColor(dark: Boolean): Color = tones().let { if (dark) it.darkPrimary else it.lightPrimary }

/** Нейтральные поверхности чуть подкрашены акцентом, чтобы карточки не выглядели чужими. */
private fun accentScheme(accent: AccentTheme, dark: Boolean): ColorScheme {
    val tone = accent.tones()
    return if (dark) {
        fun tint(base: Long, amount: Float) = lerp(Color(base), tone.darkPrimary, amount)
        darkColorScheme(
            primary = tone.darkPrimary,
            onPrimary = tone.darkOnPrimary,
            primaryContainer = tone.darkContainer,
            onPrimaryContainer = tone.darkOnContainer,
            secondary = DarkGrades.grade4Text,
            onSecondary = Color(0xFF102A47),
            secondaryContainer = lerp(tone.darkContainer, Color(0xFF2B2A2E), 0.45f),
            onSecondaryContainer = tone.darkOnContainer,
            tertiary = DarkGrades.grade5Text,
            onTertiary = Color(0xFF0E331A),
            tertiaryContainer = DarkGrades.grade5Container,
            onTertiaryContainer = DarkGrades.grade5Text,
            background = tint(0xFF151416, 0.02f),
            onBackground = Color(0xFFE9E4E8),
            surface = tint(0xFF232225, 0.04f),
            onSurface = Color(0xFFE9E4E8),
            surfaceVariant = tint(0xFF322F35, 0.06f),
            onSurfaceVariant = Color(0xFFCBC5D0),
            surfaceContainerLowest = tint(0xFF1C1B1D, 0.03f),
            surfaceContainerLow = tint(0xFF232225, 0.04f),
            surfaceContainer = tint(0xFF262428, 0.05f),
            surfaceContainerHigh = tint(0xFF2E2B31, 0.06f),
            surfaceContainerHighest = tint(0xFF38353B, 0.06f),
            outline = Color(0xFF8D8893),
            outlineVariant = DarkGrades.outline,
            error = DarkGrades.grade2Text,
            onError = Color(0xFF451210),
            errorContainer = DarkGrades.grade2Container,
            onErrorContainer = DarkGrades.grade2Text,
        )
    } else {
        fun tint(amount: Float) = lerp(Color.White, tone.lightPrimary, amount)
        lightColorScheme(
            primary = tone.lightPrimary,
            onPrimary = Color.White,
            primaryContainer = tone.lightContainer,
            onPrimaryContainer = tone.lightOnContainer,
            secondary = Color(0xFF625B71),
            secondaryContainer = lerp(tone.lightContainer, Color.White, 0.35f),
            onSecondaryContainer = tone.lightOnContainer,
            tertiary = Color(0xFF3F6B47),
            tertiaryContainer = LightGrades.grade5Container,
            onTertiaryContainer = LightGrades.grade5Text,
            background = tint(0.05f),
            onBackground = Color(0xFF1D1B1F),
            surface = Color.White,
            onSurface = Color(0xFF1D1B1F),
            surfaceVariant = tint(0.10f),
            onSurfaceVariant = Color(0xFF49454F),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color.White,
            surfaceContainer = tint(0.07f),
            surfaceContainerHigh = tint(0.10f),
            surfaceContainerHighest = tint(0.13f),
            outline = Color(0xFF7A7580),
            outlineVariant = LightGrades.outline,
            error = Color(0xFFB3261E),
            errorContainer = LightGrades.grade2Container,
            onErrorContainer = LightGrades.grade2Text,
        )
    }
}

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
    val context = LocalContext.current
    val base = remember(settings.accent, dark, context) {
        if (settings.accent == AccentTheme.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            accentScheme(settings.accent, dark)
        }
    }

    val resolved = if (dark && settings.amoled) {
        base.copy(
            background = Color.Black,
            surface = Color(0xFF0E0E11),
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0E0E11),
            surfaceContainer = Color(0xFF101013),
            surfaceContainerHigh = Color(0xFF161619),
            surfaceContainerHighest = Color(0xFF1C1C21),
            surfaceVariant = Color(0xFF1A1A1F),
            surfaceTint = Color.Black,
        )
    } else {
        base
    }

    // Значки статус-бара должны следовать теме приложения, а не системы.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            view.context.findActivity()?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }

    val typography = remember(settings.textScale) { scaledTypography(settings.textScale) }
    CompositionLocalProvider(
        LocalAppShapeStyle provides settings.shapeStyle,
        LocalClaspPalette provides if (dark) DarkGrades else LightGrades,
    ) {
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
