/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Expressive UI components with haptic feedback and Clasp grade color helpers.
 * Official APK is not modified or decompiled.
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.core.util.safePercent
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator

data class GradePalette(val container: Color, val content: Color)

/** Единая палитра оценок из раздела 6 макета Figma (5/4/3/2). */
@Composable
fun gradePalette(grade: Int?): GradePalette = when (grade) {
    5 -> GradePalette(ClaspColors.Grade5Container, ClaspColors.Grade5Text)
    4 -> GradePalette(ClaspColors.Grade4Container, ClaspColors.Grade4Text)
    3 -> GradePalette(ClaspColors.Grade3Container, ClaspColors.Grade3Text)
    2 -> GradePalette(ClaspColors.Grade2Container, ClaspColors.Grade2Text)
    else -> GradePalette(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun gradePaletteForPercent(percent: Double?): GradePalette =
    gradePalette(GradeCalculator.gradeFromPercent(percent))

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
        pressed = ExpressiveShapes.Cookie9,
        active = pressed,
    )
    val shape = when (LocalAppShapeStyle.current) {
        AppShapeStyle.EXPRESSIVE -> expressiveShape
        AppShapeStyle.SOFT -> RoundedCornerShape(24.dp)
        AppShapeStyle.ROUNDED -> RoundedCornerShape(16.dp)
    }
    val palette = gradePaletteForPercent(percent)

    Box(
        modifier = modifier
            .size(80.dp)
            .clip(shape)
            .background(palette.container)
            .clickable(interactionSource = interaction, indication = null) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick?.invoke()
            }
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = value.pretty(),
                style = MaterialTheme.typography.titleLarge,
                color = palette.content,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label ?: (percent?.let { "${it.toInt()}%" } ?: "—"),
                style = MaterialTheme.typography.labelSmall,
                color = palette.content,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/** Капсульный индикатор (высота 40 dp, зона касания >= 48 dp по вертикали при необходимости). */
@Composable
fun ExpressiveCapsule(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    usePrimaryActive: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val bg = when {
        selected && usePrimaryActive -> colors.primary
        selected -> colors.primaryContainer
        else -> colors.surface
    }
    val fg = when {
        selected && usePrimaryActive -> colors.onPrimary
        selected -> colors.onPrimaryContainer
        else -> colors.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .defaultMinSize(minWidth = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
fun StatPill(label: String, value: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
