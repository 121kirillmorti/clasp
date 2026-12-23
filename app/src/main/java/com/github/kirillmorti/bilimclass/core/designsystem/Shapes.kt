/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * MaterialShapes via androidx.graphics:graphics-shapes. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import kotlin.math.cos
import kotlin.math.sin

/**
 * Набор «фигур Material Shapes». В graphics-shapes 1.0.1 нет фабрики star(),
 * поэтому звёзды строим вручную из чередующихся радиусов.
 */
object ExpressiveShapes {
    val Pill: RoundedPolygon = RoundedPolygon(4, rounding = CornerRounding(0.5f, 0.2f))
    val Squircle: RoundedPolygon = RoundedPolygon(4, rounding = CornerRounding(0.25f, 0.4f))
    val Cookie: RoundedPolygon = RoundedPolygon(12, rounding = CornerRounding(0.45f, 0.25f))
    val Cookie9: RoundedPolygon = RoundedPolygon(9, rounding = CornerRounding(0.45f, 0.25f))
    val Clover: RoundedPolygon = RoundedPolygon(6, rounding = CornerRounding(0.62f, 0.2f))
    val Sunny: RoundedPolygon = starPolygon(8, 0.78f, CornerRounding(0.32f, 0.25f))
    val Flower: RoundedPolygon = starPolygon(8, 0.65f, CornerRounding(0.45f, 0.3f))
    val Puffy: RoundedPolygon = RoundedPolygon(4, rounding = CornerRounding(0.65f, 0.35f))
    val Burst: RoundedPolygon = starPolygon(6, 0.55f, CornerRounding(0.12f, 0.1f))
    val SoftBurst: RoundedPolygon = starPolygon(8, 0.76f, CornerRounding(0.38f, 0.3f))

    /** Фигуры вкладок: соседние заметно отличаются, чтобы превращение было видно. */
    val Tabs: List<RoundedPolygon> = listOf(
        starPolygon(9, 0.86f, CornerRounding(0.4f, 0.5f)),
        starPolygon(4, 0.68f, CornerRounding(0.45f, 0.5f)),
        starPolygon(8, 0.80f, CornerRounding(0.12f)),
        starPolygon(6, 0.76f, CornerRounding(0.5f, 0.5f)),
        starPolygon(12, 0.86f, CornerRounding(0.2f, 0.3f)),
        starPolygon(7, 0.80f, CornerRounding(0.45f, 0.5f)),
    )

    fun forScore(percent: Double?): RoundedPolygon = when {
        percent == null -> Squircle
        percent >= 95.0 -> Clover
        percent >= 80.0 -> Cookie
        percent >= 60.0 -> SoftBurst
        else -> Cookie9
    }
}

/** Чередует внешний радиус 1f и внутренний innerRadius. */
private fun starPolygon(
    pointsPerRadius: Int,
    innerRadius: Float,
    rounding: CornerRounding,
): RoundedPolygon {
    val total = pointsPerRadius * 2
    val vertices = FloatArray(total * 2)
    for (i in 0 until total) {
        val angle = (2.0 * Math.PI * i / total - Math.PI / 2).toFloat()
        val radius = if (i % 2 == 0) 1f else innerRadius
        vertices[i * 2] = cos(angle) * radius
        vertices[i * 2 + 1] = sin(angle) * radius
    }
    return RoundedPolygon(vertices, rounding)
}

/** Морфинг между двумя фигурами; технология описана в документации graphics-shapes. */
class MorphPolygonShape(
    private val morph: Morph,
    private val percentage: Float,
) : Shape {
    private val matrix = Matrix()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        matrix.reset()
        matrix.scale(size.width / 2f, size.height / 2f)
        matrix.translate(1f, 1f)
        val path = morph.toPath(progress = percentage).asComposePath()
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

/** Плавный морфинг при нажатии: обычная форма → «нажатая» форма. */
@Composable
fun morphOnPressShape(
    resting: RoundedPolygon = ExpressiveShapes.Squircle,
    pressed: RoundedPolygon = ExpressiveShapes.Cookie,
    active: Boolean,
): Shape {
    val animatable = remember { Animatable(0f) }
    LaunchedEffect(active) {
        animatable.animateTo(
            targetValue = if (active) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
        )
    }
    val progress by animatable.asState()
    val morph = remember(resting, pressed) { Morph(start = resting, end = pressed) }
    return remember(morph, progress) { MorphPolygonShape(morph, progress) }
}

/** Статичная фигурная форма для карточек/медальонов. */
@Composable
fun polygonShape(polygon: RoundedPolygon): Shape = remember(polygon) {
    MorphPolygonShape(Morph(polygon, polygon), 0f)
}

/**
 * Форма, которая зависит от настройки пользователя. По умолчанию — обычные
 * скругления: многоугольники с выемками срезали края текста в медальонах.
 */
@Composable
fun appShape(polygon: RoundedPolygon, corner: Dp = 20.dp): Shape = when (LocalAppShapeStyle.current) {
    AppShapeStyle.EXPRESSIVE -> polygonShape(polygon)
    AppShapeStyle.SOFT -> RoundedCornerShape(28.dp)
    AppShapeStyle.ROUNDED -> RoundedCornerShape(corner)
}
