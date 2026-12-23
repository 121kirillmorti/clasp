/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Ручное расписание: слияние с официальным и шаблон недели.
 * Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.domain.usecase

import com.github.kirillmorti.bilimclass.domain.model.CustomLesson
import com.github.kirillmorti.bilimclass.domain.model.CustomScheduleMode
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import java.time.LocalDate
import java.time.LocalTime

/** Столько же, сколько хранит синхронизация: два месяца в обе стороны. */
private const val WINDOW_DAYS = 62L
private const val CUSTOM_PREFIX = "custom:"

/** id ручной записи по uuid урока, развёрнутого на конкретную дату. */
fun Lesson.customId(): String? =
    scheduleUuid.takeIf { custom }?.removePrefix(CUSTOM_PREFIX)?.substringBeforeLast('@')

fun CustomLesson.onDate(target: LocalDate): Lesson = Lesson(
    scheduleUuid = "$CUSTOM_PREFIX$id@$target",
    title = title,
    cabinet = cabinet,
    teacher = teacher,
    homework = note,
    date = target,
    timeStart = timeStart,
    timeEnd = timeEnd,
    custom = true,
)

/**
 * Разовые уроки видны всегда. Еженедельные — по [mode]: либо только в дни,
 * на которые сервер ничего не прислал, либо вместе с официальными.
 */
fun mergeCustomLessons(
    server: List<Lesson>,
    custom: List<CustomLesson>,
    mode: CustomScheduleMode,
    today: LocalDate,
): List<Lesson> {
    if (custom.isEmpty()) return server
    val busyDates = server.mapNotNullTo(HashSet()) { it.date }
    val (oneOff, weekly) = custom.partition { it.date != null }
    val extra = buildList {
        oneOff.forEach { lesson -> lesson.date?.let { add(lesson.onDate(it)) } }
        if (mode != CustomScheduleMode.OFF && weekly.isNotEmpty()) {
            val byDay = weekly.groupBy { it.day }
            for (offset in -WINDOW_DAYS..WINDOW_DAYS) {
                val date = today.plusDays(offset)
                if (mode == CustomScheduleMode.WHEN_EMPTY && date in busyDates) continue
                byDay[date.dayOfWeek]?.forEach { add(it.onDate(date)) }
            }
        }
    }
    return (server + extra).sortedWith(
        compareBy<Lesson> { it.date ?: LocalDate.MAX }.thenBy { it.timeStart ?: LocalTime.MAX },
    )
}

/** Официальная неделя → еженедельные записи. Уроки без времени пропускаем: их некуда поставить. */
fun weekTemplate(week: List<Lesson>): List<CustomLesson> = week.mapNotNull { lesson ->
    val date = lesson.date ?: return@mapNotNull null
    val start = lesson.timeStart ?: return@mapNotNull null
    CustomLesson(
        id = java.util.UUID.randomUUID().toString(),
        title = lesson.title,
        day = date.dayOfWeek,
        timeStart = start,
        timeEnd = lesson.timeEnd ?: start.plusMinutes(45),
        cabinet = lesson.cabinet,
        teacher = lesson.teacher,
    )
}
