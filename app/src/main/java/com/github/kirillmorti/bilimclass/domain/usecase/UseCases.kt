/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Use cases: diary grouping, schedule timer, radar, analytics, anti-gap. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.domain.usecase

import com.github.kirillmorti.bilimclass.core.util.cleanLabel
import com.github.kirillmorti.bilimclass.domain.model.Attendance
import com.github.kirillmorti.bilimclass.domain.model.DiarySubject
import com.github.kirillmorti.bilimclass.domain.model.DistributionBucket
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.model.LessonType
import com.github.kirillmorti.bilimclass.domain.model.Mark
import com.github.kirillmorti.bilimclass.domain.model.AnalyticsSnapshot
import com.github.kirillmorti.bilimclass.domain.model.RadarItem
import com.github.kirillmorti.bilimclass.domain.model.ScheduleDay
import com.github.kirillmorti.bilimclass.domain.model.SessionInfo
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.max

class LoginUseCase(private val repo: BilimClassRepository) {
    suspend operator fun invoke(
        login: String,
        password: String,
        turnstileToken: String? = null,
        mathrix: String? = null,
    ): Result<SessionInfo> = repo.login(login.trim(), password, turnstileToken, mathrix)
}

class LogoutUseCase(private val repo: BilimClassRepository) {
    suspend operator fun invoke() = repo.logout()
}

class SyncUseCase(private val repo: BilimClassRepository) {
    suspend operator fun invoke(): Result<Unit> {
        val today = LocalDate.now()
        return repo.sync(today.minusMonths(2), today.plusMonths(2))
    }
}

/** Группируем по subjectId (надёжно), затем по очищенному названию предмета. */
class ObserveDiaryUseCase(private val repo: BilimClassRepository) {
    operator fun invoke(): Flow<List<DiarySubject>> =
        combine(repo.observeLessons(), repo.observeMarks()) { allLessons, marks ->
            // Ручные уроки не предметы дневника: оценок по ним на сервере нет.
            val lessons = allLessons.filterNot { it.custom }
            val lessonsByUuid = lessons.associateBy { it.scheduleUuid }
            fun lessonKey(lesson: Lesson): String =
                lesson.subjectId?.takeIf { it.isNotBlank() } ?: lesson.title.cleanLabel().ifBlank { "Без предмета" }

            fun markKey(mark: Mark): String {
                val linkedLesson = mark.scheduleUuid?.let { lessonsByUuid[it] }
                return mark.subjectId?.takeIf { it.isNotBlank() }
                    ?: linkedLesson?.let(::lessonKey)
                    ?: "Без предмета"
            }

            val groupedLessons = lessons.groupBy(::lessonKey)
            val groupedMarks = marks.groupBy(::markKey)
            val keys = (groupedLessons.keys + groupedMarks.keys).sorted()

            keys.map { key ->
                val subjectLessons = groupedLessons[key].orEmpty()
                val subjectMarks = groupedMarks[key].orEmpty()
                val values = subjectMarks.flatMap { it.filledValues() }
                val state = GradeCalculator.stateOf(values)
                // Среднее показываем по официальной формуле BilimClass: ФО/СОР/СОЧ.
                val officialPercent = GradeCalculator.officialRatio(values)?.times(100.0)
                DiarySubject(
                    subjectId = key,
                    name = subjectLessons.firstOrNull()?.title?.cleanLabel()?.takeIf { it.isNotBlank() }
                        ?: key.cleanLabel().ifBlank { "Без предмета" },
                    lessons = subjectLessons,
                    marks = subjectMarks,
                    averagePercent = officialPercent,
                    averageFive = officialPercent?.div(20.0),
                    gradedCount = state.gradedCount,
                )
            }
        }
}

class ObserveScheduleUseCase(private val repo: BilimClassRepository) {
    operator fun invoke(): Flow<List<ScheduleDay>> = repo.observeLessons().mapListToDays()
}

private fun Flow<List<Lesson>>.mapListToDays(): Flow<List<ScheduleDay>> = map { lessons ->
    lessons.groupBy { it.date }
        .toSortedMap(compareBy { it ?: LocalDate.MAX })
        .map { (date, items) -> ScheduleDay(date, items) }
}

class ObserveRadarUseCase(private val repo: BilimClassRepository) {
    operator fun invoke(): Flow<List<RadarItem>> =
        combine(repo.observeLessons(), repo.observeHomeworkStates()) { lessons, done ->
            buildList {
                lessons.forEach { lesson ->
                    if (lesson.type == LessonType.SOR) {
                        add(RadarItem(lesson, RadarItem.Reason.SOR))
                    }
                    if (!lesson.homework.isNullOrBlank() && done[lesson.scheduleUuid] != true) {
                        add(RadarItem(lesson, RadarItem.Reason.HOMEWORK))
                    } else {
                        if (lesson.hasFiles && done[lesson.scheduleUuid] != true) {
                            add(RadarItem(lesson, RadarItem.Reason.FILES))
                        }
                        if (lesson.hasBooks && done[lesson.scheduleUuid] != true) {
                            add(RadarItem(lesson, RadarItem.Reason.BOOKS))
                        }
                    }
                }
            }.sortedWith(
                compareBy<RadarItem> { it.dueDate ?: LocalDate.MAX }
                    .thenBy { it.lesson.timeStart ?: java.time.LocalTime.MAX },
            )
        }
}

class ObserveAnalyticsUseCase(
    private val diary: ObserveDiaryUseCase,
    private val repo: BilimClassRepository,
) {
    operator fun invoke(): Flow<AnalyticsSnapshot> = combine(diary(), repo.observeMarks()) { subjects, marks ->
        val withAverage = subjects.filter { it.averagePercent != null }
        val buckets = listOf(5, 4, 3, 2).map { grade ->
            val count = marks.sumOf { mark ->
                mark.filledValues().count { (_, value) ->
                    GradeCalculator.schoolGrade(
                        value.value?.let { v -> v / (value.max?.takeIf { it > 0.0 } ?: GradeCalculator.DEFAULT_MAX) },
                    ) == grade
                }
            }
            DistributionBucket("$grade", count)
        }
        AnalyticsSnapshot(
            perSubject = subjects,
            distribution = buckets,
            bestSubjects = withAverage.sortedByDescending { it.averagePercent }.take(3),
            weakestSubjects = withAverage.sortedBy { it.averagePercent }.take(3),
            missedBySick = marks.count { it.attendance == Attendance.MISSING_BY_SICK },
            otherAbsences = marks.count { it.attendance == Attendance.ABSENT },
            commentsCount = marks.count { !it.effectiveComment().isNullOrBlank() },
        )
    }
}

class SetHomeworkDoneUseCase(private val repo: BilimClassRepository) {
    suspend operator fun invoke(uuid: String, done: Boolean) = repo.setHomeworkDone(uuid, done)
}

/** Таймер урока/перемены для расписания. */
data class TimerState(
    val remainingSeconds: Long,
    val label: String,
    val progress: Float,
    val isBreak: Boolean,
)

object LessonTimer {
    /**
     * Считаем по дате самого урока, а не по «сегодня»: иначе Cards за завтра
     * показывали таймер как будто урок уже идёт сейчас.
     */
    fun calculate(
        lesson: Lesson,
        next: Lesson?,
        now: LocalDateTime = LocalDateTime.now(),
    ): TimerState? {
        val timeStart = lesson.timeStart ?: return null
        val timeEnd = lesson.timeEnd ?: return null
        val date = lesson.date ?: now.toLocalDate()
        val start = date.atTime(timeStart)
        val end = date.atTime(timeEnd)

        if (!now.isBefore(start) && now.isBefore(end)) {
            val total = max(1L, java.time.Duration.between(start, end).seconds)
            val left = java.time.Duration.between(now, end).seconds.coerceAtLeast(0)
            return TimerState(left, "До звонка", ((total - left).toFloat() / total).coerceIn(0f, 1f), false)
        }
        if (now.isBefore(start)) {
            val left = java.time.Duration.between(now, start).seconds.coerceAtLeast(0)
            return TimerState(left, "До начала урока", 0f, true)
        }
        val nextStart = next?.let { upcoming ->
            val nextTime = upcoming.timeStart ?: return@let null
            (upcoming.date ?: date).atTime(nextTime)
        }
        if (nextStart != null && now.isBefore(nextStart)) {
            val total = max(1L, java.time.Duration.between(end, nextStart).seconds)
            val left = java.time.Duration.between(now, nextStart).seconds.coerceAtLeast(0)
            return TimerState(left, "До следующего урока", ((total - left).toFloat() / total).coerceIn(0f, 1f), true)
        }
        return null
    }

    fun format(seconds: Long): String {
        val days = seconds / 86400
        val h = (seconds % 86400) / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            days > 0 -> String.format("%d д %d:%02d", days, h, m)
            h > 0 -> String.format("%d:%02d:%02d", h, m, s)
            else -> String.format("%02d:%02d", m, s)
        }
    }
}
