/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Theme settings: colors, text size, safe shapes, AMOLED and logout.
 */
package com.github.kirillmorti.bilimclass.presentation.settings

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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.core.designsystem.AppShapeStyle
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.ThemeMode
import com.github.kirillmorti.bilimclass.core.designsystem.ThemeSettings
import com.github.kirillmorti.bilimclass.domain.repository.SettingsRepository
import com.github.kirillmorti.bilimclass.domain.usecase.LogoutUseCase
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface SettingsEvent {
    data class Mode(val mode: ThemeMode) : SettingsEvent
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
) {
    val vm: SettingsViewModel = viewModel(factory = factory)
    val theme by vm.ui.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle("Оформление", "Динамические цвета обоев доступны на Android 12+.")

        Text(androidx.compose.ui.res.stringResource(com.github.kirillmorti.bilimclass.R.string.language_title), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExpressiveCapsule(
                text = androidx.compose.ui.res.stringResource(com.github.kirillmorti.bilimclass.R.string.lang_ru),
                selected = com.github.kirillmorti.bilimclass.core.util.savedLanguage(context) == "ru",
                onClick = {
                    com.github.kirillmorti.bilimclass.core.util.saveLanguage(context, "ru")
                    context.findActivity()?.recreate()
                },
            )
            ExpressiveCapsule(
                text = androidx.compose.ui.res.stringResource(com.github.kirillmorti.bilimclass.R.string.lang_kk),
                selected = com.github.kirillmorti.bilimclass.core.util.savedLanguage(context) == "kk",
                onClick = {
                    com.github.kirillmorti.bilimclass.core.util.saveLanguage(context, "kk")
                    context.findActivity()?.recreate()
                },
            )
        }

        Text("Тема", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemeMode.entries.forEach { mode ->
                ExpressiveCapsule(
                    text = when (mode) {
                        ThemeMode.SYSTEM -> "Системная"
                        ThemeMode.LIGHT -> "Светлая"
                        ThemeMode.DARK -> "Тёмная"
                    },
                    selected = theme.mode == mode,
                    onClick = { vm.onEvent(SettingsEvent.Mode(mode)) },
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("AMOLED-тёмная", style = MaterialTheme.typography.titleMedium)
                Text("Чисто чёрный фон #000000", style = MaterialTheme.typography.bodySmall)
            }
            Switch(
                checked = theme.amoled,
                onCheckedChange = { vm.onEvent(SettingsEvent.Amoled(it)) },
                enabled = theme.mode != ThemeMode.LIGHT,
            )
        }

        Spacer(Modifier.height(4.dp))
        Text("Размер текста", style = MaterialTheme.typography.titleMedium)
        Text(
            " ${(theme.textScale * 100).toInt()}% — применяется ко всем экранам",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = theme.textScale,
            onValueChange = { vm.onEvent(SettingsEvent.TextScale(it)) },
            valueRange = 0.85f..1.35f,
            steps = 10,
        )

        Spacer(Modifier.height(4.dp))
        Text("Форма карточек", style = MaterialTheme.typography.titleMedium)
        Text(
            "Скруглённая — текст не срезается. Фигурная — эффект Material 3 Expressive.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppShapeStyle.entries.forEach { style ->
                ExpressiveCapsule(
                    text = when (style) {
                        AppShapeStyle.ROUNDED -> "Скруглённая"
                        AppShapeStyle.SOFT -> "Мягкая"
                        AppShapeStyle.EXPRESSIVE -> "Фигурная"
                    },
                    selected = theme.shapeStyle == style,
                    onClick = { vm.onEvent(SettingsEvent.ShapeStyleChanged(style)) },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(onClick = {
            vm.onEvent(SettingsEvent.Logout)
            onLoggedOut()
        }) {
            Text("Выйти из аккаунта")
        }
    }
}

private fun android.content.Context.findActivity(): android.app.Activity? {
    var ctx = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
