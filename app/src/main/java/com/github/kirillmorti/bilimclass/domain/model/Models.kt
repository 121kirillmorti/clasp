/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Domain layer: pure Kotlin, no Android dependencies.
 */
package com.github.kirillmorti.bilimclass.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

enum class LessonType { REGULAR, SOR, SOCH, PO, UNKNOWN }

enum class Attendance { PRESENT, MISSING_BY_SICK, ABSENT, UNKNOWN }

enum class MarkKind(val weight: Double) {
    REGULAR(1.0),
    SOR(2.0),
    SOCH(3.0),
    PO(1.0),
}

fun String?.toLessonType(): LessonType = when (this?.trim()?.lowercase()) {
    "regular", "lesson", "usual" -> LessonType.REGULAR
    "sor" -> LessonType.SOR
    "soch" -> LessonType.SOCH
    "po" -> LessonType.PO
    else -> LessonType.UNKNOWN
}

fun String?.toMarkKind(): MarkKind = when (this?.trim()?.lowercase()) {
    "sor" -> MarkKind.SOR
    "soch" -> MarkKind.SOCH
    "po" -> MarkKind.PO
    else -> MarkKind.REGULAR
}

fun String?.toAttendance(): Attendance = when (this?.trim()?.lowercase()) {
    null, "", "null" -> Attendance.UNKNOWN
    "was_in_class", "present", "was" -> Attendance.PRESENT
    "missing_by_sick", "sick", "by_sick" -> Attendance.MISSING_BY_SICK
    else -> Attendance.ABSENT
}

/**
 * Одна оценка в ответе сервера. null — это НЕ ноль: карточка сохраняется,
 * если есть comment или оценка в любом из блоков.
 */
data class MarkValue(
    val value: Double? = null,
    val max: Double? = null,
    val comment: String? = null,
    val formatted: String? = null,
) {
    val isPresent: Boolean get() = value != null || !comment.isNullOrBlank() || !formatted.isNullOrBlank()
}

data class Mark(
    val scheduleUuid: String? = null,
    val subjectId: String? = null,
    val attendance: Attendance = Attendance.UNKNOWN,
    val regular: MarkValue = MarkValue(),
    val sor: MarkValue = MarkValue(),
    val soch: MarkValue = MarkValue(),
    val po: MarkValue = MarkValue(),
    val comment: String? = null,
) {
    /** Все реально заполненные оценки урока (обычная, СОР, СОЧ, ПО). */
    fun filledValues(): List<Pair<MarkKind, MarkValue>> = buildList {
        if (regular.isPresent) add(MarkKind.REGULAR to regular)
        if (sor.isPresent) add(MarkKind.SOR to sor)
        if (soch.isPresent) add(MarkKind.SOCH to soch)
        if (po.isPresent) add(MarkKind.PO to po)
    }

    /** Комментарий учителя может быть даже при mark == null. */
    fun effectiveComment(): String? = comment?.takeIf { it.isNotBlank() }
        ?: regular.comment ?: sor.comment ?: soch.comment ?: po.comment
}

data class Lesson(
    val scheduleUuid: String = "",
    val subjectId: String? = null,
    val title: String = "",
    val type: LessonType = LessonType.REGULAR,
    val maxScore: Double? = null,
    val theme: String? = null,
    val teacher: String? = null,
    val cabinet: String? = null,
    val homework: String? = null,
    val hasFiles: Boolean = false,
    val hasBooks: Boolean = false,
    val date: LocalDate? = null,
    val timeStart: LocalTime? = null,
    val timeEnd: LocalTime? = null,
    /** Урок добавлен пользователем вручную: сервер о нём не знает. */
    val custom: Boolean = false,
)

/** Запись ручного расписания: еженедельная или на одну дату. */
data class CustomLesson(
    val id: String,
    val title: String,
    val day: DayOfWeek,
    val timeStart: LocalTime,
    val timeEnd: LocalTime,
    val date: LocalDate? = null,
    val cabinet: String? = null,
    val teacher: String? = null,
    val note: String? = null,
)

/** Когда показывать еженедельные уроки из ручного расписания. */
enum class CustomScheduleMode { WHEN_EMPTY, ALWAYS, OFF }

data class ScheduleDay(val date: LocalDate? = null, val lessons: List<Lesson> = emptyList())

data class DiarySubject(
    val subjectId: String,
    val name: String,
    val lessons: List<Lesson> = emptyList(),
    val marks: List<Mark> = emptyList(),
    val averagePercent: Double? = null,
    val averageFive: Double? = null,
    val gradedCount: Int = 0,
)

data class DistributionBucket(val label: String, val count: Int)

data class AnalyticsSnapshot(
    val perSubject: List<DiarySubject> = emptyList(),
    val distribution: List<DistributionBucket> = emptyList(),
    val bestSubjects: List<DiarySubject> = emptyList(),
    val weakestSubjects: List<DiarySubject> = emptyList(),
    val missedBySick: Int = 0,
    val otherAbsences: Int = 0,
    val commentsCount: Int = 0,
)

data class RadarItem(
    val lesson: Lesson,
    val reason: Reason,
) {
    enum class Reason { SOR, HOMEWORK, FILES, BOOKS }
    val dueDate: LocalDate? get() = lesson.date
}

data class SessionInfo(
    val loggedIn: Boolean,
    /** Сервер отказался продлить сеанс: кэш виден, но обновления нет до нового входа. */
    val expired: Boolean = false,
    val login: String? = null,
    val displayName: String? = null,
    val schoolName: String? = null,
    val className: String? = null,
)
