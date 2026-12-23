/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Своё время уроков по номеру урока в дне.
 */
package com.github.kirillmorti.bilimclass.domain.usecase

import com.github.kirillmorti.bilimclass.domain.model.Lesson
import java.time.LocalTime

const val DEFAULT_LESSON_MINUTES = 40

data class BellSettings(
    val starts: Map<Int, LocalTime> = emptyMap(),
    val lessonMinutes: Int = DEFAULT_LESSON_MINUTES,
)

/**
 * Номер — порядковый номер урока в дне, как на экране расписания. Уроки подгрупп
 * с одним и тем же временем считаются одним номером.
 */
fun applyBells(lessons: List<Lesson>, bells: BellSettings): List<Lesson> {
    if (bells.starts.isEmpty()) return lessons
    return lessons.groupBy { it.date }.flatMap { (date, day) ->
        if (date == null) return@flatMap day
        var number = 0
        var previous: LocalTime? = null
        day.sortedBy { it.timeStart ?: LocalTime.MAX }.map { lesson ->
            if (number == 0 || lesson.timeStart == null || lesson.timeStart != previous) number++
            previous = lesson.timeStart
            val start = bells.starts[number] ?: return@map lesson
            lesson.copy(timeStart = start, timeEnd = start.plusMinutes(bells.lessonMinutes.toLong()))
        }
    }
}
