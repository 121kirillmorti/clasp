/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Оформление: цвета, размер текста, форма карточек, язык и выход.
 * Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.settings

import androidx.compose.material3.FilledTonalButton
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.github.kirillmorti.bilimclass.core.designsystem.AccentTheme
import com.github.kirillmorti.bilimclass.core.designsystem.dynamicColorSupported
import com.github.kirillmorti.bilimclass.core.designsystem.previewColor
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.AppShapeStyle
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.ThemeMode
import com.github.kirillmorti.bilimclass.core.designsystem.ThemeSettings
import com.github.kirillmorti.bilimclass.core.util.findActivity
import com.github.kirillmorti.bilimclass.core.util.saveLanguage
import com.github.kirillmorti.bilimclass.core.util.savedLanguage
import com.github.kirillmorti.bilimclass.domain.repository.SettingsRepository
import com.github.kirillmorti.bilimclass.domain.usecase.LogoutUseCase
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface SettingsEvent {
    data class Mode(val mode: ThemeMode) : SettingsEvent
    data class Accent(val accent: AccentTheme) : SettingsEvent
    data class Amoled(val enabled: Boolean) : SettingsEvent
    data class TextScale(val value: Float) : SettingsEvent
    data class ShapeStyleChanged(val style: AppShapeStyle) : SettingsEvent
    data object Logout : SettingsEvent
}

class SettingsViewModel(
    private val settings: SettingsRepository,
    private val logoutUseCase: LogoutUseCase,
) : ViewModel() {
    val ui: StateFlow<ThemeSettings> = settings.observeTheme()

    fun onEvent(event: SettingsEvent) {
        viewModelScope.launch {
            when (event) {
                is SettingsEvent.Mode -> settings.setThemeMode(event.mode)
                is SettingsEvent.Accent -> settings.setAccent(event.accent)
                is SettingsEvent.Amoled -> settings.setAmoled(event.enabled)
                is SettingsEvent.TextScale -> settings.setTextScale(event.value)
                is SettingsEvent.ShapeStyleChanged -> settings.setShapeStyle(event.style)
                SettingsEvent.Logout -> logoutUseCase()
            }
        }
    }
}

@Composable
fun SettingsScreen(
    factory: ViewModelProvider.Factory,
    modifier: Modifier = Modifier,
    onLoggedOut: () -> Unit = {},
    onOpenBells: () -> Unit = {},
) {
    val vm: SettingsViewModel = viewModel(factory = factory)
    val theme by vm.ui.collectAsState()
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle(
            title = stringResource(R.string.settings_appearance_title),
            subtitle = stringResource(R.string.settings_appearance_hint),
        )

        Text(stringResource(R.string.language_title), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExpressiveCapsule(
                text = stringResource(R.string.lang_ru),
                selected = savedLanguage(context) == "ru",
                onClick = {
                    saveLanguage(context, "ru")
                    context.findActivity()?.recreate()
                },
            )
            ExpressiveCapsule(
                text = stringResource(R.string.lang_kk),
                selected = savedLanguage(context) == "kk",
                onClick = {
                    saveLanguage(context, "kk")
                    context.findActivity()?.recreate()
                },
            )
        }

        Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemeMode.entries.forEach { mode ->
                ExpressiveCapsule(
                    text = stringResource(
                        when (mode) {
                            ThemeMode.SYSTEM -> R.string.settings_theme_system
                            ThemeMode.LIGHT -> R.string.settings_theme_light
                            ThemeMode.DARK -> R.string.settings_theme_dark
                        },
                    ),
                    selected = theme.mode == mode,
                    onClick = { vm.onEvent(SettingsEvent.Mode(mode)) },
                )
            }
        }

        Text(stringResource(R.string.settings_accent), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccentTheme.entries.filter { it != AccentTheme.DYNAMIC || dynamicColorSupported }.forEach { accent ->
                AccentSwatch(accent, theme.accent == accent) { vm.onEvent(SettingsEvent.Accent(accent)) }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_amoled), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.settings_amoled_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = theme.amoled,
                onCheckedChange = { vm.onEvent(SettingsEvent.Amoled(it)) },
                enabled = theme.mode != ThemeMode.LIGHT,
            )
        }

        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_text_size), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.settings_text_size_value, (theme.textScale * 100).toInt()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = theme.textScale,
            onValueChange = { vm.onEvent(SettingsEvent.TextScale(it)) },
            valueRange = 0.85f..1.3f,
            steps = 8,
        )

        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_shape), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.settings_shape_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppShapeStyle.entries.forEach { style ->
                ExpressiveCapsule(
                    text = stringResource(
                        when (style) {
                            AppShapeStyle.ROUNDED -> R.string.settings_shape_rounded
                            AppShapeStyle.SOFT -> R.string.settings_shape_soft
                            AppShapeStyle.EXPRESSIVE -> R.string.settings_shape_expressive
                        },
                    ),
                    selected = theme.shapeStyle == style,
                    onClick = { vm.onEvent(SettingsEvent.ShapeStyleChanged(style)) },
                )
            }
        }

        Text(stringResource(R.string.bells_title), style = MaterialTheme.typography.titleMedium)
        FilledTonalButton(onClick = onOpenBells) { Text(stringResource(R.string.bells_title)) }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                vm.onEvent(SettingsEvent.Logout)
                onLoggedOut()
            },
            modifier = Modifier.height(48.dp),
        ) {
            Text(stringResource(R.string.settings_logout))
        }
    }
}

@Composable
private fun AccentSwatch(accent: AccentTheme, selected: Boolean, onClick: () -> Unit) {
    val label = stringResource(
        when (accent) {
            AccentTheme.BLOSSOM -> R.string.accent_blossom
            AccentTheme.OCEAN -> R.string.accent_ocean
            AccentTheme.FOREST -> R.string.accent_forest
            AccentTheme.SUNSET -> R.string.accent_sunset
            AccentTheme.GRAPE -> R.string.accent_grape
            AccentTheme.DYNAMIC -> R.string.accent_dynamic
        },
    )
    val color = if (accent == AccentTheme.DYNAMIC) {
        MaterialTheme.colorScheme.tertiary
    } else {
        accent.previewColor(isSystemInDarkTheme())
    }
    val ring by animateDpAsState(if (selected) 4.dp else 0.dp, label = "accent")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(6.dp),
    ) {
        Box(
            Modifier
                .size(56.dp)
                .border(ring, MaterialTheme.colorScheme.onSurface, CircleShape)
                .padding(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
    }
}
