/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Schedule by dates and time, bell countdown, homework flags and local Room state.
 */
package com.github.kirillmorti.bilimclass.presentation.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.appShape
import com.github.kirillmorti.bilimclass.core.util.formatDate
import com.github.kirillmorti.bilimclass.core.util.formatTime
import com.github.kirillmorti.bilimclass.core.util.orPlaceholder
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.model.ScheduleDay
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import com.github.kirillmorti.bilimclass.domain.usecase.LessonTimer
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveScheduleUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SetHomeworkDoneUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SyncUseCase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

data class ScheduleUiState(
    /** Всегда 7 последовательных дней от «сегодня», даже если в БД нет занятий. */
    val displayDays: List<ScheduleDay> = emptyList(),
    val homeworkDone: Map<String, Boolean> = emptyMap(),
    val marksByLesson: Map<String, Int> = emptyMap(),
    val today: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = today,
    val now: LocalDateTime = LocalDateTime.now(),
    val refreshing: Boolean = false,
    val error: String? = null,
)

sealed interface ScheduleEvent {
    data object Refresh : ScheduleEvent
    data class DateSelected(val date: LocalDate) : ScheduleEvent
    data class HomeworkToggled(val uuid: String, val done: Boolean) : ScheduleEvent
    data object ErrorDismissed : ScheduleEvent
}

class ScheduleViewModel(
    private val observeSchedule: ObserveScheduleUseCase,
    private val setHomeworkDone: SetHomeworkDoneUseCase,
    private val syncUseCase: SyncUseCase,
    repo: BilimClassRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(ScheduleUiState())
    val ui: StateFlow<ScheduleUiState> = _ui.asStateFlow()

    @Volatile private var sourceDays: List<ScheduleDay> = emptyList()
    @Volatile private var sourceHomework: Map<String, Boolean> = emptyMap()
    @Volatile private var sourceMarks: Map<String, Int> = emptyMap()

    init {
        viewModelScope.launch {
            combine(observeSchedule(), repo.observeHomeworkStates(), repo.observeMarks()) { days, done, marks ->
                sourceDays = days
                sourceHomework = done
                sourceMarks = marks.associate { m ->
                    val grade = com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator.schoolGrade(
                        m.filledValues().mapNotNull { (_, v) ->
                            v.value?.let { it / (v.max?.takeIf { mx -> mx > 0.0 } ?: 5.0) }
                        }.average().takeIf { it.isFinite() }
                    )
                    (m.scheduleUuid ?: "") to (grade ?: 0)
                }
                buildState(LocalDateTime.now(), _ui.value)
            }.collect { _ui.emit(it) }
        }
        viewModelScope.launch {
            while (true) {
                val now = LocalDateTime.now()
                _ui.update { current ->
                    // После полуночи чипы и заголовок перестраиваются от нового «сегодня».
                    if (current.now.toLocalDate() != now.toLocalDate()) buildState(now, current)
                    else current.copy(now = now)
                }
                delay(15_000)
            }
        }
        refresh()
    }

    /** Единый источник «сегодня» — VM; пустые дни остаются в списке как emptyList. */
    private fun buildState(now: LocalDateTime, current: ScheduleUiState): ScheduleUiState {
        val today = now.toLocalDate()
        val lessonsByDate = sourceDays.groupBy { it.date }.mapValues { (_, list) -> list.flatMap { it.lessons } }
        val displayDays = (0 until DISPLAY_DAY_COUNT).map { offset ->
            val date = today.plusDays(offset.toLong())
            ScheduleDay(date = date, lessons = lessonsByDate[date].orEmpty())
        }
        val selected = displayDays.firstOrNull { it.date == current.selectedDate }?.date ?: today
        return ScheduleUiState(
            displayDays = displayDays,
            homeworkDone = sourceHomework,
            marksByLesson = sourceMarks,
            today = today,
            selectedDate = selected,
            now = now,
            refreshing = current.refreshing,
            error = current.error,
        )
    }

    private companion object {
        const val DISPLAY_DAY_COUNT = 7
    }

    fun onEvent(event: ScheduleEvent) {
        when (event) {
            ScheduleEvent.Refresh -> refresh()
            is ScheduleEvent.DateSelected -> _ui.update { it.copy(selectedDate = event.date) }
            is ScheduleEvent.HomeworkToggled -> viewModelScope.launch {
                setHomeworkDone(event.uuid, event.done)
            }
            ScheduleEvent.ErrorDismissed -> _ui.update { it.copy(error = null) }
        }
    }

    private fun refresh() {
        viewModelScope.launch {
            _ui.update { it.copy(refreshing = true) }
            syncUseCase().onFailure { error -> _ui.update { it.copy(error = error.message) } }
            _ui.update { it.copy(refreshing = false) }
        }
    }
}

sealed interface ScheduleListItem {
    data class Break(val minutes: Int) : ScheduleListItem
    data class Lesson(val number: Int, val lesson: com.github.kirillmorti.bilimclass.domain.model.Lesson, val next: com.github.kirillmorti.bilimclass.domain.model.Lesson?) : ScheduleListItem
}

@Composable
private fun BreakRow(minutes: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Окно · $minutes мин", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text("Время на домашку", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ScheduleScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    val vm: ScheduleViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val selectedDate = state.selectedDate
            val locale = Locale.getDefault()
            SectionTitle(
                "Расписание",
                stringResource(
                    R.string.schedule_selected_day,
                    selectedDate.dayOfWeek.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.uppercase(locale) },
                    selectedDate.dayOfMonth,
                    selectedDate.month.getDisplayName(TextStyle.FULL, locale),
                ),
            )
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.displayDays.forEach { day ->
                    val date = day.date ?: return@forEach
                    DayChip(
                        date = date,
                        isToday = date == state.today,
                        selected = date == state.selectedDate,
                        onClick = { vm.onEvent(ScheduleEvent.DateSelected(date)) },
                    )
                }
            }
        }

        val selectedDay = state.displayDays.firstOrNull { it.date == state.selectedDate }
        if (selectedDay == null) {
            item {
                Text(
                    "На выбранную дату уроков нет. Выберите другой день выше.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val lessons = selectedDay.lessons.sortedBy { it.timeStart ?: LocalTime.MAX }

            item { NextBellBanner(lessons = lessons, now = state.now) }

            if (lessons.isEmpty()) {
                item {
                    Text(
                        "Выходной — уроков нет.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val scheduleItems = buildList {
                lessons.forEachIndexed { index, lesson ->
                    if (index > 0) {
                        val prev = lessons[index - 1]
                        val prevEnd = prev.timeEnd
                        val currStart = lesson.timeStart
                        if (prevEnd != null && currStart != null && prev.date == lesson.date) {
                            val gap = java.time.Duration.between(prevEnd, currStart).toMinutes()
                            if (gap >= 20) {
                                add(ScheduleListItem.Break(gap.toInt()))
                            }
                        }
                    }
                    add(ScheduleListItem.Lesson(index + 1, lesson, lessons.getOrNull(index + 1)))
                }
            }
            items(scheduleItems, key = { item ->
                when (item) {
                    is ScheduleListItem.Break -> "break-${item.minutes}"
                    is ScheduleListItem.Lesson -> item.lesson.scheduleUuid
                }
            }) { item ->
                when (item) {
                    is ScheduleListItem.Break -> BreakRow(item.minutes)
                    is ScheduleListItem.Lesson -> LessonCard(
                        number = item.number,
                        lesson = item.lesson,
                        next = item.next,
                        now = state.now,
                        grade = state.marksByLesson[item.lesson.scheduleUuid]?.takeIf { it > 0 },
                        done = state.homeworkDone[item.lesson.scheduleUuid] == true,
                        onHomeworkChange = {
                            vm.onEvent(ScheduleEvent.HomeworkToggled(item.lesson.scheduleUuid, it))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DayChip(date: LocalDate, isToday: Boolean, selected: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val locale = Locale.getDefault()
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).uppercase(locale)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLowest,
            )
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(weekday, style = MaterialTheme.typography.labelMedium)
        Text(
            formatDate(date) + if (isToday) stringResource(R.string.schedule_today_marker) else "",
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
private fun NextBellBanner(lessons: List<Lesson>, now: LocalDateTime) {
    val timers = lessons.mapIndexed { index, lesson ->
        LessonTimer.calculate(lesson, lessons.getOrNull(index + 1), now)
    }.filterNotNull()
    val nearest = timers.minByOrNull { it.remainingSeconds }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = appShape(ExpressiveShapes.Pill, 20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Ближайший звонок", style = MaterialTheme.typography.titleMedium)
            if (nearest == null) {
                Text(
                    "Сегодня звонков больше нет.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            } else {
                Text(
                    "${nearest.label}: ${LessonTimer.format(nearest.remainingSeconds)}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { nearest.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                )
            }
        }
    }
}

@Composable
private fun LessonCard(
    number: Int,
    lesson: Lesson,
    next: Lesson?,
    now: LocalDateTime,
    grade: Int? = null,
    done: Boolean,
    onHomeworkChange: (Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val timer = LessonTimer.calculate(lesson, next, now)
    val isNow = run {
        val date = lesson.date ?: return@run false
        val startTime = lesson.timeStart ?: return@run false
        val endTime = lesson.timeEnd ?: return@run false
        val start = date.atTime(startTime)
        val end = date.atTime(endTime)
        !now.isBefore(start) && now.isBefore(end)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = appShape(ExpressiveShapes.Pill, 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isNow) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(com.github.kirillmorti.bilimclass.core.designsystem.polygonShape(com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes.SoftBurst))
                    .background(
                        if (isNow) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    number.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isNow) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.width(56.dp)) {
                Text(formatTime(lesson.timeStart), style = MaterialTheme.typography.titleMedium)
                Text(
                    formatTime(lesson.timeEnd),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    lesson.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isNow) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                "Идёт сейчас",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                    grade?.let { g ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (g >= 5) MaterialTheme.colorScheme.tertiaryContainer
                                    else if (g >= 4) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.errorContainer
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text("Оценка: $g", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    ExpressiveCapsule(lesson.type.name, true, {})
                    val cabinet = lesson.cabinet?.takeIf { it.isNotBlank() }
                    ExpressiveCapsule(
                        if (cabinet == null) stringResource(R.string.cabinet_unspecified)
                        else stringResource(R.string.cabinet_format, cabinet),
                        false,
                        {},
                    )
                }
                val theme = lesson.theme.orPlaceholder().takeIf { it != "—" }
                if (theme != null) {
                    Text(
                        theme,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                lesson.teacher?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                timer?.let { t ->
                    val nowTime = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            if (t.label == "До звонка") "Осталось ${LessonTimer.format(t.remainingSeconds)}"
                            else "${t.label}: ${LessonTimer.format(t.remainingSeconds)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        if (t.label == "До звонка") {
                            Text(
                                "Сейчас $nowTime · конец ${formatTime(lesson.timeEnd)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                            )
                        }
                    }
                }

                lesson.homework?.takeIf { it.isNotBlank() }?.let { homework ->
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = done,
                            onCheckedChange = { checked ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onHomeworkChange(checked)
                            },
                        )
                        Column(Modifier.weight(1f)) {
                            Text("Домашнее задание", style = MaterialTheme.typography.labelMedium)
                            Text(
                                homework,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (lesson.hasFiles) ExpressiveCapsule("📎 Файлы", false, {})
                        if (lesson.hasBooks) ExpressiveCapsule("📖 Учебник", false, {})
                    }
                }
            }
        }
    }
}
