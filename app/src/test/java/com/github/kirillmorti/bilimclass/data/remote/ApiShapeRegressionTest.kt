/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Regression tests for nested objects in real API responses.
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.data.remote

import com.github.kirillmorti.bilimclass.data.remote.dto.MarksResponseDto
import com.github.kirillmorti.bilimclass.data.remote.dto.ScheduleResponseDto
import com.github.kirillmorti.bilimclass.data.remote.dto.asFlexibleString
import org.junit.Assert.assertEquals
import org.junit.Test

class ApiShapeRegressionTest {

    @Test
    fun `schedule parses subject and theme objects`() {
        val raw = """
            {
              "data": {
                "days": [
                  {
                    "dateFormat": "29.11.2026",
                    "schedule": [
                      {
                        "scheduleUuid": "lesson-1",
                        "type": "regular",
                        "subject": {"subjectId": 73, "label": "Казахский язык и литература"},
                        "theme": {"label": "Кім пайдалы?"},
                        "teacherFio": "Айнур Жанатовна"
                      }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val day = AppJson.decodeFromString<ScheduleResponseDto>(raw).pickDays().single()
        val lesson = day.pickLessons().single()

        assertEquals("29.11.2026", day.pickDate())
        assertEquals("Казахский язык и литература", lesson.title())
        assertEquals("Кім пайдалы?", lesson.themeText())
        assertEquals("Айнур Жанатовна", lesson.teacherText())
    }

    @Test
    fun `marks parses data map with formattedScore object`() {
        val raw = """
            {
              "data": {
                "lesson-1": {
                  "attendance": "was_in_class",
                  "formattedScore": {
                    "mark": 8,
                    "markType": "formattedScore",
                    "markMax": 10,
                    "subjectId": 73,
                    "comment": "Слабый пересказ"
                  },
                  "sor": {"mark": null, "markMax": null, "subjectId": null, "comment": null}
                }
              }
            }
        """.trimIndent()

        val marks = AppJson.decodeFromString<MarksResponseDto>(raw).pickMarks()
        val mark = marks.getValue("lesson-1")
        val block = mark.formattedBlock()!!

        assertEquals(1, marks.size)
        assertEquals(8.0, block.number()!!, 1e-9)
        assertEquals(10.0, block.maxNumber()!!, 1e-9)
        assertEquals("73", block.subjectId.asFlexibleString())
        assertEquals("Слабый пересказ", mark.effectiveComment())
    }
}
