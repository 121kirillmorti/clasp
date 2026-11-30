/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Unit-тесты таймера расписания. Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.domain.usecase

import com.github.kirillmorti.bilimclass.domain.model.Lesson
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class LessonTimerTest {

    private val lessonDate = LocalDate.of(2026, 11, 29)

    @Test
    fun `current lesson shows time left until the bell`() {
        val lesson = Lesson(
            date = lessonDate,
            timeStart = LocalTime.of(10, 0),
            timeEnd = LocalTime.of(10, 45),
        )
        val timer = LessonTimer.calculate(lesson, null, LocalDateTime.of(2026, 11, 29, 10, 30))!!

        assertEquals("До звонка", timer.label)
        assertEquals(900L, timer.remainingSeconds)
    }

    @Test
    fun `future lesson countdown uses lesson date not today`() {
        val lesson = Lesson(
            date = lessonDate.plusDays(1),
            timeStart = LocalTime.of(9, 0),
            timeEnd = LocalTime.of(9, 45),
        )
        val timer = LessonTimer.calculate(lesson, null, LocalDateTime.of(2026, 11, 29, 23, 30))!!

        assertEquals("До начала урока", timer.label)
        assertEquals(34200L, timer.remainingSeconds)
    }
}
