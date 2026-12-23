/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Нижнее меню: одна фигура переезжает между вкладками и превращается на ходу.
 */
package com.github.kirillmorti.bilimclass.presentation.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes
import kotlin.math.abs

private val BarHeight = 72.dp
private val BarMargin = 8.dp
private val ShapeSize = 46.dp
private val IconTop = 6.dp
private const val TURN_PER_TAB = 50f

/** Сколько места внизу экрана занимает меню вместе с отступами (без системной панели). */
internal val NavBarSpace = BarHeight + BarMargin * 2

@Composable
internal fun ShapeNavBar(tabs: List<Tab>, current: String?, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val selected = tabs.indexOfFirst { it.route == current }.coerceAtLeast(0)
    // Дробный номер вкладки: по нему считаются и место, и форма, и поворот. Поэтому
    // новое нажатие посреди движения подхватывает фигуру там, где она сейчас.
    val position = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) {
        position.animateTo(selected.toFloat(), spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
    }
    val morphs = remember { ExpressiveShapes.Tabs.zipWithNext { from, to -> Morph(from, to) } }
    val path = remember { Path() }
    val haptics = LocalHapticFeedback.current
    val indicator = MaterialTheme.colorScheme.primary

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = BarMargin)
            .fillMaxWidth()
            .height(BarHeight),
    ) {
        Row(
            Modifier
                .padding(horizontal = 4.dp)
                .drawBehind {
                    // Читаем position только при рисовании: анимация не вызывает рекомпозицию.
                    val value = position.value
                    val shapeValue = value.coerceIn(0f, morphs.size.toFloat())
                    val index = shapeValue.toInt().coerceAtMost(morphs.lastIndex)
                    path.rewind()
                    morphs[index].toPath(shapeValue - index, path.asAndroidPath())
                    val radius = ShapeSize.toPx() / 2
                    val centerY = IconTop.toPx() + radius
                    val cell = size.width / tabs.size
                    withTransform({
                        translate(cell * (value + 0.5f), centerY)
                        rotate(value * TURN_PER_TAB, pivot = Offset.Zero)
                        scale(radius, radius, pivot = Offset.Zero)
                    }) { drawPath(path, indicator) }
                }
                .selectableGroup(),
        ) {
            tabs.forEachIndexed { index, tab ->
                val active = index == selected
                val colors = MaterialTheme.colorScheme
                val tint by animateColorAsState(if (active) colors.onPrimary else colors.onSurfaceVariant, label = "tabTint")
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(BarHeight)
                        .selectable(
                            selected = active,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                        ) {
                            if (!active) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(tab)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top,
                ) {
                    Icon(
                        tab.icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier
                            .padding(top = IconTop + (ShapeSize - 22.dp) / 2)
                            .size(22.dp)
                            .graphicsLayer {
                                val near = (1f - abs(position.value - index)).coerceIn(0f, 1f)
                                scaleX = 1f + 0.12f * near
                                scaleY = scaleX
                            },
                    )
                    Text(
                        stringResource(tab.titleRes),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (active) colors.primary else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = (ShapeSize - 22.dp) / 2),
                    )
                }
            }
        }
    }
}
