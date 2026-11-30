/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Unit-тесты калькулятора оценок. Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.domain.usecase

import com.github.kirillmorti.bilimclass.domain.model.MarkKind
import com.github.kirillmorti.bilimclass.domain.model.MarkValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradeCalculatorTest {

    @Test
    fun `null mark is not zero and comment-only entry stays present`() {
        val commentOnly = MarkValue(value = null, max = 10.0, comment = "Не готов полностью")
        assertTrue(commentOnly.isPresent)

        val state = GradeCalculator.stateOf(listOf(MarkKind.REGULAR to commentOnly))
        assertNull(state.ratio)
        assertTrue(state.isEmpty)
    }

    @Test
    fun `weighted average respects markMax and SOR weight`() {
        val state = GradeCalculator.stateOf(
            listOf(
                MarkKind.REGULAR to MarkValue(value = 5.0, max = 5.0),
                MarkKind.SOR to MarkValue(value = 8.0, max = 10.0),
            ),
        )
        // (1.0*1 + 0.8*2) / 3 = 0.8666…
        assertEquals(2.6, state.sum, 1e-9)
        assertEquals(3.0, state.weight, 1e-9)
        assertEquals(86.67, state.percent!!, 0.01)
        assertEquals(4.33, state.five!!, 0.01)
    }

    @Test
    fun `one five is enough for 4 comma 5 from 4`() {
        val state = GradeCalculator.stateOf(
            listOf(MarkKind.REGULAR to MarkValue(value = 4.0, max = 5.0)),
        )
        val plan = GradeCalculator.plan(state, targetFive = 4.5)
        assertEquals(1, plan.neededFives)
        assertNull(plan.neededFours)
        assertTrue(plan.bestCombinations.any { it.fives == 1 && it.total == 1 })
    }

    @Test
    fun `one four is enough for 3 comma 5 from 3`() {
        val state = GradeCalculator.stateOf(
            listOf(MarkKind.REGULAR to MarkValue(value = 3.0, max = 5.0)),
        )
        val plan = GradeCalculator.plan(state, targetFive = 3.5)
        assertEquals(1, plan.neededFours)
        assertNull(plan.neededFives)
    }

    @Test
    fun `exact five is unreachable when lower grades exist`() {
        val state = GradeCalculator.stateOf(
            listOf(MarkKind.REGULAR to MarkValue(value = 4.0, max = 5.0)),
        )
        val plan = GradeCalculator.plan(state, targetFive = 5.0)
        assertTrue(!plan.achievable)
    }

    @Test
    fun `virtual grades change the average immediately`() {
        val base = GradeCalculator.stateOf(
            listOf(MarkKind.REGULAR to MarkValue(value = 3.0, max = 5.0)),
        )
        val virtual = GradeCalculator.withVirtualGrades(
            base,
            listOf(MarkKind.SOR to MarkValue(value = 10.0, max = 10.0)),
        )
        // (0.6*1 + 1.0*2) / 3 = 0.8666…
        assertEquals(86.67, virtual.percent!!, 0.01)
    }

    @Test
    fun `official formula uses 25 25 50 and official school grade`() {
        val values = listOf(
            MarkKind.REGULAR to MarkValue(value = 8.0, max = 10.0),
            MarkKind.SOR to MarkValue(value = 16.0, max = 20.0),
            MarkKind.SOCH to MarkValue(value = 40.0, max = 50.0),
        )
        val percent = GradeCalculator.officialRatio(values)!! * 100.0
        assertEquals(80.0, percent, 1e-9)
        assertEquals(4, GradeCalculator.schoolGrade(percent / 100.0))
    }

    @Test
    fun `official thresholds map 40 to 3 65 to 4 and 85 to 5`() {
        assertEquals(2, GradeCalculator.schoolGrade(0.399))
        assertEquals(3, GradeCalculator.schoolGrade(0.40))
        assertEquals(3, GradeCalculator.schoolGrade(0.649))
        assertEquals(4, GradeCalculator.schoolGrade(0.65))
        assertEquals(4, GradeCalculator.schoolGrade(0.849))
        assertEquals(5, GradeCalculator.schoolGrade(0.85))
    }

    @Test
    fun `next grade counter shows remaining points and needed tens`() {
        val info = GradeCalculator.nextGradeInfo(
            listOf(MarkKind.REGULAR to MarkValue(value = 6.0, max = 10.0)),
        )
        assertEquals(60.0, info.currentPercent!!, 1e-9)
        assertEquals(3, info.currentGrade)
        assertEquals(4, info.nextGrade)
        assertEquals(65.0, info.nextThreshold!!, 1e-9)
        assertEquals(5.0, info.pointsLeft!!, 1e-9)
        assertEquals(1, info.tensNeeded)
        assertEquals(1, info.ninesNeeded)
        assertEquals(80.0, info.afterTenPercent!!, 1e-9)
    }
}
