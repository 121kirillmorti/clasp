/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Theme settings (system / light / dark / AMOLED, text scale, shape style).
 * Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.repository

import android.content.Context
import com.github.kirillmorti.bilimclass.core.designsystem.AccentTheme
import com.github.kirillmorti.bilimclass.core.designsystem.AppShapeStyle
import com.github.kirillmorti.bilimclass.core.designsystem.ThemeMode
import com.github.kirillmorti.bilimclass.core.designsystem.ThemeSettings
import com.github.kirillmorti.bilimclass.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class SettingsRepositoryImpl(context: Context) : SettingsRepository {
    private val prefs = context.getSharedPreferences("bilimclass_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(
        ThemeSettings(
            mode = runCatching {
                ThemeMode.valueOf(prefs.getString(KEY_MODE, ThemeMode.DARK.name) ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            amoled = prefs.getBoolean(KEY_AMOLED, false),
            textScale = prefs.getFloat(KEY_TEXT_SCALE, 1f).coerceIn(0.85f, 1.3f),
            shapeStyle = runCatching {
                AppShapeStyle.valueOf(
                    prefs.getString(KEY_SHAPE_STYLE, AppShapeStyle.EXPRESSIVE.name) ?: AppShapeStyle.EXPRESSIVE.name,
                )
            }.getOrDefault(AppShapeStyle.EXPRESSIVE),
            accent = AccentTheme.entries.firstOrNull { it.name == prefs.getString(KEY_ACCENT, null) }
                ?: AccentTheme.BLOSSOM,
        ),
    )

    override fun observeTheme(): StateFlow<ThemeSettings> = _settings.asStateFlow()

    override suspend fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
        _settings.update { it.copy(mode = mode) }
    }

    override suspend fun setAmoled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AMOLED, enabled).apply()
        _settings.update { it.copy(amoled = enabled) }
    }

    override suspend fun setTextScale(scale: Float) {
        val safe = scale.coerceIn(0.85f, 1.35f)
        prefs.edit().putFloat(KEY_TEXT_SCALE, safe).apply()
        _settings.update { it.copy(textScale = safe) }
    }

    override suspend fun setShapeStyle(style: AppShapeStyle) {
        prefs.edit().putString(KEY_SHAPE_STYLE, style.name).apply()
        _settings.update { it.copy(shapeStyle = style) }
    }

    override suspend fun setAccent(accent: AccentTheme) {
        prefs.edit().putString(KEY_ACCENT, accent.name).apply()
        _settings.update { it.copy(accent = accent) }
    }

    private companion object {
        const val KEY_ACCENT = "accent"
        const val KEY_MODE = "theme_mode"
        const val KEY_AMOLED = "amoled"
        const val KEY_TEXT_SCALE = "text_scale"
        const val KEY_SHAPE_STYLE = "shape_style"
    }
}
