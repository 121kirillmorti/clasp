/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Expressive UI components with haptic feedback. Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.core.util.safePercent

/**
 * Волнообразный «медальон» оценки: форма зависит от процента выполнения,
 * при нажатии форма плавно морфится и срабатывает тактильный отклик.
 */
@Composable
fun ScoreMedallion(
    value: Double?,
    max: Double?,
    label: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val percent = value.safePercent(max)

    val expressiveShape = morphOnPressShape(
        resting = ExpressiveShapes.forScore(percent),
        pressed = ExpressiveShapes.Cookie,
        active = pressed,
    )
    // По умолчанию медальон — обычный скруглённый пунктик: у «звёзд» выемки
    // срезали края цифр, и текст было не видно. Фигуры можно вернуть в настройках.
    val shape = when (LocalAppShapeStyle.current) {
        AppShapeStyle.EXPRESSIVE -> expressiveShape
        AppShapeStyle.SOFT -> RoundedCornerShape(24.dp)
        AppShapeStyle.ROUNDED -> RoundedCornerShape(16.dp)
    }
    val colors = MaterialTheme.colorScheme
    val container = when {
        percent == null -> colors.surfaceVariant
        percent >= 80.0 -> colors.primaryContainer
        percent >= 60.0 -> colors.secondaryContainer
        else -> colors.errorContainer
    }
    val foreground = when {
        percent == null -> colors.onSurfaceVariant
        percent >= 80.0 -> colors.onPrimaryContainer
        percent >= 60.0 -> colors.onSecondaryContainer
        else -> colors.onErrorContainer
    }

    Box(
        modifier = modifier
            .size(76.dp)
            .clip(shape)
            .background(container)
            .clickable(interactionSource = interaction, indication = null) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick?.invoke()
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value.pretty(),
                style = MaterialTheme.typography.titleLarge,
                color = foreground,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = label ?: (percent?.let { "${it.toInt()}%" } ?: "—"),
                style = MaterialTheme.typography.labelSmall,
                color = foreground,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Капсульный индикатор с haptic-откликом — фильтры, теги типов оценок. */
@Composable
fun ExpressiveCapsule(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        )
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null) {
    Column {
        Text(text = title, style = MaterialTheme.typography.headlineMedium)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun StatPill(label: String, value: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
