package com.github.kirillmorti.bilimclass.data.remote

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficeParserTest {
    private fun json(text: String) = Json.parseToJsonElement(text)

    @Test
    fun `quarter counts summative works and keeps missing score empty`() {
        val rows = OfficeParser.quarter(
            json("""[{"subjectName":"Физика","finalScore":null,"schedules":[{"type":"sor"},{"type":"lesson"},{"type":"SOCH"}]},{"x":1}]"""),
        )
        assertEquals(listOf(QuarterGrade("Физика", null, 3, 2)), rows)
    }

    @Test
    fun `year always has four quarters`() {
        val row = OfficeParser.year(
            json("""{"rows":[{"subjectName":"Химия","attestations":{"quarter1":"5"},"yearScores":{},"attendances":{"totalMissCount":2}}]}"""),
        ).single()
        assertEquals(listOf("5", null, null, null), row.quarters)
        assertEquals(2, row.missed)
    }

    @Test
    fun `only https files are offered`() {
        val files = OfficeParser.files(
            json("""{"files":[{"name":"Лист","extension":"pdf","link":"https://a.kz/1"},{"name":"b","link":"javascript:alert(1)"}]}"""),
        )
        assertEquals(listOf(RemoteFile("Лист.pdf", "https://a.kz/1")), files)
    }

    @Test
    fun `broken answers give empty lists`() {
        assertTrue(OfficeParser.news(null).isEmpty())
        assertTrue(OfficeParser.periods(json("[]")).isEmpty())
        assertTrue(OfficeParser.homework(json("""[{"month":"Май","homeworks":[]}]""")).isEmpty())
    }
}

class LessonTimeTest {
    @Test
    fun `time is read from the nested block of the schedule section`() {
        val lesson = AppJson.decodeFromString<com.github.kirillmorti.bilimclass.data.remote.dto.LessonDto>(
            """{"scheduleUuid":"a","time":{"label":"14:00 - 14:40","timeStart":"14:00","timeEnd":"14:40"},"homework":{"body":"x","hasFiles":true}}""",
        )
        assertEquals("14:00", lesson.timeStartText())
        assertEquals("14:40", lesson.timeEndText())
        assertTrue(lesson.filesPresent())
    }
}

class HomeworkFromLessonsTest {
    @Test
    fun `homework is grouped by month, newest first, without empty and own lessons`() {
        fun lesson(id: String, date: String, homework: String?, custom: Boolean = false) =
            com.github.kirillmorti.bilimclass.domain.model.Lesson(
                id, title = id, date = java.time.LocalDate.parse(date), timeStart = null, timeEnd = null,
                homework = homework, custom = custom,
            )
        val result = homeworkFromLessons(
            listOf(
                lesson("a", "2026-11-30", "1"), lesson("b", "2026-12-22", "2"), lesson("c", "2026-12-23", "3"),
                lesson("d", "2026-12-23", " "), lesson("e", "2026-12-23", "5", custom = true),
            ),
            java.time.LocalDate.of(2026, 12, 23),
        )
        assertEquals(listOf(listOf("c", "b"), listOf("a")), result.map { month -> month.items.map { it.subject } })
    }
}
