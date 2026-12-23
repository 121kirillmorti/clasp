/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * DTO ↔ Entity ↔ Domain mapping. Label trimming and null-safety happen here.
 * Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.mapper

import com.github.kirillmorti.bilimclass.core.util.cleanComment
import com.github.kirillmorti.bilimclass.core.util.cleanLabel
import com.github.kirillmorti.bilimclass.core.util.parseDateOrNull
import com.github.kirillmorti.bilimclass.core.util.parseTimeOrNull
import com.github.kirillmorti.bilimclass.data.local.db.CustomLessonEntity
import com.github.kirillmorti.bilimclass.data.local.db.LessonEntity
import com.github.kirillmorti.bilimclass.data.local.db.MarkEntity
import com.github.kirillmorti.bilimclass.data.remote.dto.LessonDto
import com.github.kirillmorti.bilimclass.data.remote.dto.MarkBlockDto
import com.github.kirillmorti.bilimclass.data.remote.dto.MarkEntryDto
import com.github.kirillmorti.bilimclass.data.remote.dto.ScheduleDayDto
import com.github.kirillmorti.bilimclass.data.remote.dto.asFlexibleString
import com.github.kirillmorti.bilimclass.domain.model.CustomLesson
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.model.Mark
import com.github.kirillmorti.bilimclass.domain.model.MarkValue
import com.github.kirillmorti.bilimclass.domain.model.toAttendance
import com.github.kirillmorti.bilimclass.domain.model.toLessonType
import com.github.kirillmorti.bilimclass.domain.model.toMarkKind
import java.time.format.DateTimeFormatter

private fun java.time.LocalDate?.iso(): String? =
    this?.format(DateTimeFormatter.ISO_LOCAL_DATE)

private fun java.time.LocalTime?.iso(): String? =
    this?.format(DateTimeFormatter.ISO_LOCAL_TIME)

/** timeslot может быть "09:00–09:45" или просто "09:00". */
private fun splitTimeslot(slot: String?, start: String?, end: String?): Pair<java.time.LocalTime?, java.time.LocalTime?> {
    val directStart = parseTimeOrNull(start)
    val directEnd = parseTimeOrNull(end)
    if (directStart != null || directEnd != null) return directStart to directEnd
    val raw = slot?.trim().orEmpty()
    val parts = raw.split(Regex("[–—-]")).map { it.trim() }
    return when (parts.size) {
        2 -> parseTimeOrNull(parts[0]) to parseTimeOrNull(parts[1])
        1 -> parseTimeOrNull(parts[0]) to null
        else -> null to null
    }
}

fun List<ScheduleDayDto>.toLessonEntities(): List<LessonEntity> = flatMap { day ->
    val date = parseDateOrNull(day.pickDate()).iso()
    day.pickLessons().map { lesson -> lesson.toEntity(date) }
}

fun LessonDto.toEntity(date: String?): LessonEntity {
    val (start, end) = splitTimeslot(timeslotOrNull(), timeStartText(), timeEndText())
    return LessonEntity(
        scheduleUuid = stableUuid(),
        subjectId = subjectIdString(),
        title = title().cleanLabel(), // тримим лишний пробел в конце!
        type = (type ?: lessonType ?: "regular").trim().ifBlank { "regular" },
        maxScore = maxScoreDouble(),
        theme = themeText(),
        teacher = teacherText(),
        cabinet = cabinetText(),
        homework = homeworkText(),
        hasFiles = filesPresent(),
        hasBooks = booksPresent(),
        date = date,
        timeStart = start.iso(),
        timeEnd = end.iso(),
    )
}

fun LessonEntity.toDomain(): Lesson = Lesson(
    scheduleUuid = scheduleUuid,
    subjectId = subjectId,
    title = title.cleanLabel(),
    type = type.toLessonType(),
    maxScore = maxScore,
    theme = theme,
    teacher = teacher,
    cabinet = cabinet?.takeIf { it.isNotBlank() }, // null/пустой кабинет безопасно
    homework = homework,
    hasFiles = hasFiles,
    hasBooks = hasBooks,
    date = parseDateOrNull(date),
    timeStart = parseTimeOrNull(timeStart),
    timeEnd = parseTimeOrNull(timeEnd),
)

fun CustomLessonEntity.toDomain(): CustomLesson? {
    val start = parseTimeOrNull(timeStart) ?: return null
    return CustomLesson(
        id = id,
        title = title,
        day = java.time.DayOfWeek.of(dayOfWeek.coerceIn(1, 7)),
        timeStart = start,
        timeEnd = parseTimeOrNull(timeEnd) ?: start.plusMinutes(45),
        date = parseDateOrNull(date),
        cabinet = cabinet,
        teacher = teacher,
        note = note,
    )
}

fun CustomLesson.toEntity(): CustomLessonEntity = CustomLessonEntity(
    id = id,
    title = title.cleanLabel(),
    dayOfWeek = (date?.dayOfWeek ?: day).value,
    timeStart = timeStart.iso().orEmpty(),
    timeEnd = timeEnd.iso().orEmpty(),
    date = date.iso(),
    cabinet = cabinet?.trim()?.takeIf { it.isNotEmpty() },
    teacher = teacher?.trim()?.takeIf { it.isNotEmpty() },
    note = note?.trim()?.takeIf { it.isNotEmpty() },
)

private fun MarkBlockDto.asValue(): MarkValue = MarkValue(
    value = number(),
    max = maxNumber(),
    comment = comment.cleanComment(),
    formatted = formattedScore,
)

fun MarkEntryDto.toEntity(key: String): MarkEntity {
    val kind = markType.toMarkKind()
    val scoreBlock = formattedBlock()
    val flat: MarkBlockDto? = if (mark != null || markMax != null || comment != null || scoreBlock != null) {
        MarkBlockDto(
            mark = mark ?: scoreBlock?.mark,
            value = null,
            markMax = markMax ?: scoreBlock?.markMax,
            max = null,
            markType = markType ?: scoreBlock?.markType,
            type = null,
            subjectId = subjectId ?: scoreBlock?.subjectId,
            comment = comment ?: commentText ?: scoreBlock?.comment,
            formattedScore = score.asFlexibleString() ?: formattedScore.asFlexibleString(),
        )
    } else null
    val flatValue = flat?.asValue()

    fun pick(block: MarkBlockDto?, isTargetKind: Boolean, fallback: MarkValue?): MarkValue =
        block?.asValue() ?: if (isTargetKind) (fallback ?: MarkValue()) else MarkValue()

    val regularBlock = pick(regular, kind == com.github.kirillmorti.bilimclass.domain.model.MarkKind.REGULAR, flatValue)
    val sorBlock = pick(sor, kind == com.github.kirillmorti.bilimclass.domain.model.MarkKind.SOR, flatValue)
    val sochBlock = pick(soch, kind == com.github.kirillmorti.bilimclass.domain.model.MarkKind.SOCH, flatValue)
    val poBlock = pick(po, kind == com.github.kirillmorti.bilimclass.domain.model.MarkKind.PO, flatValue)

    val sid = subjectId.asFlexibleString()
        ?: scoreBlock?.subjectId.asFlexibleString()
        ?: sor?.subjectId.asFlexibleString()
        ?: soch?.subjectId.asFlexibleString()
        ?: po?.subjectId.asFlexibleString()

    return MarkEntity(
        scheduleUuid = stableUuid()?.takeIf { it.isNotBlank() } ?: key,
        subjectId = sid,
        attendance = attendance,
        formattedScore = score.asFlexibleString() ?: formattedScore.asFlexibleString(),
        regularValue = regularBlock.value,
        regularFormatted = regularBlock.formatted,
        regularMax = regularBlock.max,
        regularComment = regularBlock.comment,
        sorValue = sorBlock.value,
        sorFormatted = sorBlock.formatted,
        sorMax = sorBlock.max,
        sorComment = sorBlock.comment,
        sochValue = sochBlock.value,
        sochFormatted = sochBlock.formatted,
        sochMax = sochBlock.max,
        sochComment = sochBlock.comment,
        poValue = poBlock.value,
        poFormatted = poBlock.formatted,
        poMax = poBlock.max,
        poComment = poBlock.comment,
        comment = (comment ?: commentText).cleanComment(),
    )
}

fun MarkEntity.toDomain(): Mark = Mark(
    scheduleUuid = scheduleUuid,
    subjectId = subjectId,
    attendance = attendance.toAttendance(),
    regular = MarkValue(regularValue, regularMax, regularComment, regularFormatted),
    sor = MarkValue(sorValue, sorMax, sorComment, sorFormatted),
    soch = MarkValue(sochValue, sochMax, sochComment, sochFormatted),
    po = MarkValue(poValue, poMax, poComment, poFormatted),
    comment = comment.cleanComment(),
)
