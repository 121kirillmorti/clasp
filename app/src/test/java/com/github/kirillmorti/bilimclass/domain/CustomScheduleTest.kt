package com.github.kirillmorti.bilimclass.domain

import com.github.kirillmorti.bilimclass.data.local.secure.eduYearOf
import com.github.kirillmorti.bilimclass.data.local.secure.normalizeEduYear
import com.github.kirillmorti.bilimclass.domain.model.CustomLesson
import com.github.kirillmorti.bilimclass.domain.model.CustomScheduleMode
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.usecase.customId
import com.github.kirillmorti.bilimclass.domain.usecase.mergeCustomLessons
import com.github.kirillmorti.bilimclass.domain.usecase.weekTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class CustomScheduleTest {
    private val wednesday = LocalDate.of(2026, 12, 23)
    private val server = Lesson("s1", title = "Алгебра", date = wednesday, timeStart = LocalTime.of(9, 0))
    private val weekly = CustomLesson("w", "Музыка", DayOfWeek.WEDNESDAY, LocalTime.of(8, 0), LocalTime.of(8, 40))
    private val once = weekly.copy(id = "o", title = "Кружок", date = wednesday)

    private fun titles(mode: CustomScheduleMode, date: LocalDate) =
        mergeCustomLessons(listOf(server), listOf(weekly, once), mode, wednesday)
            .filter { it.date == date }.map { it.title }

    @Test
    fun `weekly lessons fill only the days the server left empty`() {
        assertEquals(setOf("Кружок", "Алгебра"), titles(CustomScheduleMode.WHEN_EMPTY, wednesday).toSet())
        assertEquals(listOf("Музыка"), titles(CustomScheduleMode.WHEN_EMPTY, wednesday.plusWeeks(1)))
    }

    @Test
    fun `other modes show weekly lessons always or never`() {
        assertEquals("Алгебра", titles(CustomScheduleMode.ALWAYS, wednesday).last())
        assertEquals(3, titles(CustomScheduleMode.ALWAYS, wednesday).size)
        assertTrue(titles(CustomScheduleMode.OFF, wednesday.plusWeeks(1)).isEmpty())
        assertTrue("Кружок" in titles(CustomScheduleMode.OFF, wednesday))
    }

    @Test
    fun `ids are unique per date and lead back to the record`() {
        val merged = mergeCustomLessons(emptyList(), listOf(weekly), CustomScheduleMode.ALWAYS, wednesday)
        assertEquals(merged.size, merged.map { it.scheduleUuid }.toSet().size)
        assertTrue(merged.all { it.customId() == "w" })
        assertNull(server.customId())
    }

    @Test
    fun `week template skips lessons without time`() {
        val copy = weekTemplate(listOf(server, server.copy(scheduleUuid = "s2", timeStart = null)))
        assertEquals(1, copy.size)
        assertEquals(DayOfWeek.WEDNESDAY, copy[0].day)
        assertEquals(LocalTime.of(9, 45), copy[0].timeEnd)
    }

    @Test
    fun `education year is one number and starts in august`() {
        assertEquals("2026", normalizeEduYear("2026-2027"))
        assertNull(normalizeEduYear("null"))
        assertEquals("2026", eduYearOf(LocalDate.of(2027, 5, 1)))
        assertEquals("2026", eduYearOf(LocalDate.of(2026, 8, 20)))
    }
}

class BellsTest {
    private val day = LocalDate.of(2026, 12, 23)
    private fun lesson(id: String, start: String?) =
        Lesson(id, title = id, date = day, timeStart = start?.let(LocalTime::parse), timeEnd = null)

    @Test
    fun `own time replaces only the numbers that are set`() {
        val bells = com.github.kirillmorti.bilimclass.domain.usecase.BellSettings(mapOf(2 to LocalTime.of(14, 50)))
        val result = com.github.kirillmorti.bilimclass.domain.usecase.applyBells(
            listOf(lesson("c", "15:35"), lesson("a", "14:00"), lesson("b", "14:45"), lesson("b2", "14:45")), bells,
        ).associate { it.title to it.timeStart }
        assertEquals(LocalTime.of(14, 0), result["a"])
        assertEquals(LocalTime.of(14, 50), result["b"])
        assertEquals(LocalTime.of(14, 50), result["b2"])
        assertEquals(LocalTime.of(15, 35), result["c"])
    }

    @Test
    fun `lessons without server time are numbered in order`() {
        val bells = com.github.kirillmorti.bilimclass.domain.usecase.BellSettings(
            mapOf(1 to LocalTime.of(14, 0), 2 to LocalTime.of(14, 50)), lessonMinutes = 45,
        )
        val result = com.github.kirillmorti.bilimclass.domain.usecase.applyBells(listOf(lesson("a", null), lesson("b", null)), bells)
        assertEquals(listOf(LocalTime.of(14, 0), LocalTime.of(14, 50)), result.map { it.timeStart })
        assertEquals(LocalTime.of(15, 35), result[1].timeEnd)
    }
}
