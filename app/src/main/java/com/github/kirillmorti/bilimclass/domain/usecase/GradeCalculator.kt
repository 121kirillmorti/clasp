/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Grade math: weighted percentages, 5-point scale, "how many fives/fours" planner.
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.domain.usecase

import com.github.kirillmorti.bilimclass.domain.model.MarkKind
import com.github.kirillmorti.bilimclass.domain.model.MarkValue
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Чистая логика перевода баллов. Никаких Android-зависимостей — легко покрыть юнит-тестами.
 *
 * Нормализация: каждая оценка превращается в долю value/max (0..1), затем умножается на вес
 * типа оценки. markMax может быть 5, 10, 12 или 15 — в расчёте это не имеет значения.
 * mark == null вообще не попадает в сумму (но остаётся в UI как комментарий).
 */
object GradeCalculator {

    const val FIVE_RATIO: Double = 1.0
    const val FOUR_RATIO: Double = 0.8
    const val DEFAULT_MAX: Double = 5.0

    // Официальная шкала BilimClass / Типовые правила РК, приказ №125:
    // 0–39% → 2, 40–64% → 3, 65–84% → 4, 85–100% → 5.
    const val THIRD_PERCENT: Double = 40.0
    const val FOURTH_PERCENT: Double = 65.0
    const val FIFTH_PERCENT: Double = 85.0

    data class AverageState(val sum: Double = 0.0, val weight: Double = 0.0) {
        /** Средняя доля выполнения (0..1); null, если оценок ещё нет. */
        val ratio: Double? get() = if (weight > 0.0) (sum / weight).coerceIn(0.0, 1.0) else null
        val percent: Double? get() = ratio?.times(100.0)
        val five: Double? get() = ratio?.times(5.0)
        val gradedCount: Int get() = weight.toInt()
        val isEmpty: Boolean get() = weight <= 0.0
    }

    fun stateOf(values: List<Pair<MarkKind, MarkValue>>): AverageState {
        var sum = 0.0
        var weight = 0.0
        values.forEach { (kind, mark) ->
            val value = mark.value ?: return@forEach // null — не ноль!
            val max = mark.max?.takeIf { it > 0.0 } ?: DEFAULT_MAX
            sum += (value / max).coerceIn(0.0, 1.0) * kind.weight
            weight += kind.weight
        }
        return AverageState(sum, weight)
    }

    fun withVirtualGrades(
        base: AverageState,
        virtual: List<Pair<MarkKind, MarkValue>>,
    ): AverageState {
        var state = base
        virtual.forEach { (kind, mark) ->
            val value = mark.value ?: return@forEach
            val max = mark.max?.takeIf { it > 0.0 } ?: DEFAULT_MAX
            val w = kind.weight
            state = AverageState(
                sum = state.sum + (value / max).coerceIn(0.0, 1.0) * w,
                weight = state.weight + w,
            )
        }
        return state
    }

    /** Школьная оценка по официальной шкале BilimClass (принимает процент 0..100). */
    fun gradeFromPercent(percent: Double?): Int? {
        if (percent == null) return null
        return when {
            percent >= FIFTH_PERCENT -> 5
            percent >= FOURTH_PERCENT -> 4
            percent >= THIRD_PERCENT -> 3
            else -> 2
        }
    }

    /** Школьная оценка по официальной шкале BilimClass (принимает долю 0..1). */
    fun schoolGrade(ratio: Double?): Int? = gradeFromPercent(ratio?.times(100.0))

    fun fivePoint(ratio: Double?): Double? = ratio?.let { (it * 5.0 * 100.0).roundToInt() / 100.0 }

    /** Значение в «сырых» баллах для выбранной доли и markMax (для подписи в UI). */
    fun rawForRatio(ratio: Double, maxScore: Double): Double =
        (ratio * maxScore * 100.0).roundToInt() / 100.0

    data class Combination(
        val fives: Int,
        val fours: Int,
        val total: Int,
        val resultingRatio: Double,
    ) {
        val resultingPercent: Double get() = resultingRatio * 100.0
        val resultingFive: Double get() = resultingRatio * 5.0
    }

    data class GradePlan(
        val targetFive: Double,
        val targetRatio: Double,
        val neededFives: Int?,
        val neededFours: Int?,
        val bestCombinations: List<Combination>,
        val alreadyReached: Boolean,
        val kind: MarkKind,
        val maxScore: Double,
    ) {
        val achievable: Boolean get() = bestCombinations.isNotEmpty() || alreadyReached
        val summary: String
            get() = when {
                alreadyReached -> "Цель уже достигнута — можно не переживать"
                !achievable -> "Этими оценками цель недостижима, попробуйте другой тип"
                else -> bestCombinations.joinToString(" · ") {
                    "${it.fives}×5 + ${it.fours}×4 → ${(it.resultingPercent * 100).roundToInt() / 100.0}%"
                }
            }
    }

    /**
     * Сколько будущих оценок нужно, чтобы среднее стало не ниже targetFive.
     * Формула: (S + n·r·w) / (W + n·w) ≥ T  ⇒  n ≥ (T·W − S) / (w·(r − T)), r > T.
     * r = 1.0 для пятёрки, r = 0.8 для четвёрки, T = targetFive/5.
     */
    fun plan(
        state: AverageState,
        targetFive: Double,
        kind: MarkKind = MarkKind.REGULAR,
        maxScore: Double = DEFAULT_MAX,
    ): GradePlan {
        val target = (targetFive.coerceIn(0.0, 5.0) / 5.0)
        val w = kind.weight
        val effectiveMax = maxScore.takeIf { it > 0.0 } ?: DEFAULT_MAX

        if (state.isEmpty) {
            val needFive = if (FIVE_RATIO + 1e-9 >= target && target > 0.0) 1 else 0
            val needFour = if (FOUR_RATIO + 1e-9 >= target && target > 0.0) 1 else if (target <= 0.0) 0 else null
            // Четвёрка дешевле: если её хватает, пятёрка как обязательный план не нужна.
            val effectiveNeedFive = if (needFour != null) null else needFive
            return GradePlan(
                targetFive = targetFive,
                targetRatio = target,
                neededFives = effectiveNeedFive,
                neededFours = needFour,
                bestCombinations = listOfNotNull(
                    combination(1, 0, state, w, target).takeIf { effectiveNeedFive == 1 },
                    combination(0, 1, state, w, target).takeIf { needFour == 1 },
                ),
                alreadyReached = target <= 0.0,
                kind = kind,
                maxScore = effectiveMax,
            )
        }

        val deficit = target * state.weight - state.sum
        if (deficit <= 1e-9) {
            return GradePlan(targetFive, target, 0, 0, emptyList(), true, kind, effectiveMax)
        }

        val needFive = if (FIVE_RATIO > target + 1e-9) {
            ceilUp(deficit / (w * (FIVE_RATIO - target)))
        } else null
        val needFour = if (FOUR_RATIO > target + 1e-9) {
            ceilUp(deficit / (w * (FOUR_RATIO - target)))
        } else null
        val effectiveNeedFive = if (needFour != null) null else needFive

        val upper = maxOf(needFive ?: 0, needFour ?: 0).coerceAtMost(60) + 2
        val combos = mutableListOf<Combination>()
        for (total in 1..upper) {
            for (fives in 0..total) {
                val fours = total - fives
                val candidate = combination(fives, fours, state, w, target)
                if (candidate.resultingRatio + 1e-9 >= target) combos += candidate
            }
            if (combos.isNotEmpty()) break // минимальное количество оценок
        }
        // Сначала больше пятёрок (быстрее и приятнее), потом меньше оценок.
        val best = combos.sortedWith(compareByDescending<Combination> { it.fives }.thenBy { it.total }).take(4)

        return GradePlan(targetFive, target, effectiveNeedFive, needFour, best, false, kind, effectiveMax)
    }

    private fun combination(
        fives: Int,
        fours: Int,
        state: AverageState,
        w: Double,
        target: Double,
    ): Combination {
        val total = fives + fours
        val numerator = state.sum + (fives * FIVE_RATIO + fours * FOUR_RATIO) * w
        val denominator = state.weight + total * w
        val ratio = if (denominator > 0.0) (numerator / denominator).coerceIn(0.0, 1.0) else target
        return Combination(fives, fours, total, ratio)
    }

    // ---------------------------------------------------------------------
    // Официальный расчёт BilimClass (ФО 25% / СОР 25% / СОЧ 50%).
    // Если СОЧ ещё нет — 50/50 между ФО и СОР; если нет и СОР — только ФО.
    // Источник: help.bilimland.kz, «Как рассчитывается текущая успеваемость?».
    // ---------------------------------------------------------------------

    private data class Bucket(var sum: Double = 0.0, var max: Double = 0.0) {
        val ratio: Double? get() = if (max > 0.0) (sum / max).coerceIn(0.0, 1.0) else null
        fun copyBucket(): Bucket = Bucket(sum, max)
    }

    private data class Buckets(val fo: Bucket, val sor: Bucket, val soch: Bucket) {
        /** Итоговый процент по официальной формуле с перераспределением весов. */
        fun percent(): Double? {
            val parts = mutableListOf<Pair<Double, Double>>()
            fo.ratio?.let { parts += it to 1.0 }
            sor.ratio?.let { parts += it to 1.0 }
            soch.ratio?.let { parts += it to 2.0 }
            if (parts.isEmpty()) return null
            val weight = parts.sumOf { it.second }
            return parts.sumOf { it.first * it.second } / weight * 100.0
        }

        /** Добавляем к ФО ещё count оценок с максимальным баллом 10. */
        fun withExtraFo(count: Int, value: Double): Buckets = Buckets(
            fo = Bucket(fo.sum + count * value, fo.max + count * 10.0),
            sor = sor.copyBucket(),
            soch = soch.copyBucket(),
        )
    }

    private fun bucketsOf(values: List<Pair<MarkKind, MarkValue>>): Buckets {
        val fo = Bucket()
        val sor = Bucket()
        val soch = Bucket()
        values.forEach { (kind, mark) ->
            val value = mark.value ?: return@forEach // null — не ноль
            val max = mark.max?.takeIf { it > 0.0 } ?: DEFAULT_MAX
            val safe = value.coerceIn(0.0, max)
            when (kind) {
                MarkKind.REGULAR, MarkKind.PO -> {
                    fo.sum += safe
                    fo.max += max
                }
                MarkKind.SOR -> {
                    sor.sum += safe
                    sor.max += max
                }
                MarkKind.SOCH -> {
                    soch.sum += safe
                    soch.max += max
                }
            }
        }
        return Buckets(fo, sor, soch)
    }

    /** Доля выполнения по официальной формуле BilimClass (0..1). */
    fun officialRatio(values: List<Pair<MarkKind, MarkValue>>): Double? =
        bucketsOf(values).percent()?.div(100.0)?.coerceIn(0.0, 1.0)

    data class NextGradeInfo(
        val currentPercent: Double?,
        val currentGrade: Int?,
        val nextGrade: Int?,
        val nextThreshold: Double?,
        val pointsLeft: Double?,
        val tensNeeded: Int?,
        val ninesNeeded: Int?,
        val afterTenPercent: Double?,
        val afterNinePercent: Double?,
        val maxReached: Boolean,
    )

    /**
     * Сколько ещё обычных оценок «10» или «9» нужно, чтобы перейти в следующий
     * балл по официальной шкале. Плюс сколько процентных пунктов осталось.
     */
    fun nextGradeInfo(values: List<Pair<MarkKind, MarkValue>>): NextGradeInfo {
        val buckets = bucketsOf(values)
        val current = buckets.percent()
        val grade = schoolGrade(current?.div(100.0))
        val target: Pair<Int, Double>? = when {
            current == null -> null
            current < THIRD_PERCENT -> 3 to THIRD_PERCENT
            current < FOURTH_PERCENT -> 4 to FOURTH_PERCENT
            current < FIFTH_PERCENT -> 5 to FIFTH_PERCENT
            else -> null // пятёрка уже есть
        }
        if (current == null || target == null) {
            return NextGradeInfo(current, grade, null, null, null, null, null, null, null, current != null)
        }
        val (nextGrade, threshold) = target

        fun needed(value: Double): Int? {
            for (count in 0..200) {
                val after = buckets.withExtraFo(count, value).percent() ?: continue
                if (after + 1e-9 >= threshold) return count
            }
            return null
        }

        val tens = needed(10.0)
        val nines = needed(9.0)
        return NextGradeInfo(
            currentPercent = current,
            currentGrade = grade,
            nextGrade = nextGrade,
            nextThreshold = threshold,
            pointsLeft = threshold - current,
            tensNeeded = tens,
            ninesNeeded = nines,
            afterTenPercent = tens?.let { buckets.withExtraFo(it, 10.0).percent() },
            afterNinePercent = nines?.let { buckets.withExtraFo(it, 9.0).percent() },
            maxReached = false,
        )
    }

    private fun ceilUp(value: Double): Int = ceil(value - 1e-9).toInt().coerceAtLeast(0)
}
