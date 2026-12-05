/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Schedule screen matching Clasp Figma specification. Official APK untouched.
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ClaspColors
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.appShape
import com.github.kirillmorti.bilimclass.core.designsystem.gradePalette
import com.github.kirillmorti.bilimclass.core.util.formatDate
import com.github.kirillmorti.bilimclass.core.util.formatTime
import com.github.kirillmorti.bilimclass.core.util.orPlaceholder
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.model.LessonType
import com.github.kirillmorti.bilimclass.domain.model.ScheduleDay
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator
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
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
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
                    val grade = GradeCalculator.schoolGrade(
                        m.filledValues().mapNotNull { (_, v) ->
                            v.value?.let { it / (v.max?.takeIf { mx -> mx > 0.0 } ?: GradeCalculator.DEFAULT_MAX) }
                        }.average().takeIf { it.isFinite() },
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
    data class LessonItem(val number: Int, val lesson: Lesson, val next: Lesson?) : ScheduleListItem
}

@Composable
private fun BreakRow(minutes: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.schedule_window_minutes, minutes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = stringResource(R.string.schedule_window_hint),
            style = MaterialTheme.typography.labelMedium,
            color = ClaspColors.TextMuted,
        )
    }
}

@Composable
fun ScheduleScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    val vm: ScheduleViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val selectedDate = state.selectedDate
            val locale = Locale.getDefault()
            SectionTitle(
                stringResource(R.string.title_schedule),
                stringResource(
                    R.string.schedule_selected_day,
                    selectedDate.dayOfWeek.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.uppercase(locale) },
                    selectedDate.dayOfMonth,
                    selectedDate.month.getDisplayName(TextStyle.FULL, locale),
                ),
            )
            state.error?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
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
                    text = stringResource(R.string.schedule_no_lessons_day),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClaspColors.TextMuted,
                )
            }
        } else {
            val lessons = selectedDay.lessons.sortedBy { it.timeStart ?: LocalTime.MAX }

            item { NextBellBanner(lessons = lessons, now = state.now) }

            if (lessons.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_weekend),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ClaspColors.TextMuted,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            val scheduleItems = buildList {
                lessons.forEachIndexed { index, lesson ->
                    if (index > 0) {
                        val prev = lessons[index - 1]
                        val prevEnd = prev.timeEnd
                        val currStart = lesson.timeStart
                        if (prevEnd != null && currStart != null && prev.date == lesson.date) {
                            val gap = Duration.between(prevEnd, currStart).toMinutes()
                            if (gap >= 20) {
                                add(ScheduleListItem.Break(gap.toInt()))
                            }
                        }
                    }
                    add(ScheduleListItem.LessonItem(index + 1, lesson, lessons.getOrNull(index + 1)))
                }
            }
            items(scheduleItems, key = { item ->
                when (item) {
                    is ScheduleListItem.Break -> "break-${item.minutes}"
                    is ScheduleListItem.LessonItem -> item.lesson.scheduleUuid
                }
            }) { item ->
                when (item) {
                    is ScheduleListItem.Break -> BreakRow(item.minutes)
                    is ScheduleListItem.LessonItem -> LessonCard(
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
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).replaceFirstChar { it.uppercase(locale) }
    Column(
        modifier = Modifier
            .width(81.dp)
            .height(80.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = weekday,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else ClaspColors.TextMuted,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = formatDate(date),
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (isToday) {
            Text(
                text = stringResource(R.string.home_today),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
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
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.schedule_next_bell),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (nearest == null) {
                Text(
                    text = stringResource(R.string.schedule_no_more_bells),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ClaspColors.TextMuted,
                )
            } else {
                Text(
                    text = "${nearest.label}: ${LessonTimer.format(nearest.remainingSeconds)}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                LinearProgressIndicator(
                    progress = { nearest.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = ClaspColors.ProgressTrack,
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
    val cabinet = lesson.cabinet?.takeIf { it.isNotBlank() }
    val cabinetText = if (cabinet == null) {
        stringResource(R.string.cabinet_unspecified)
    } else {
        cabinet
    }
    val subtitleParts = listOfNotNull(
        cabinetText,
        lesson.teacher?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isNow) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.width(52.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = formatTime(lesson.timeStart),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isNow) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = formatTime(lesson.timeEnd),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isNow) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else ClaspColors.TextMuted,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(appShape(if (isNow) ExpressiveShapes.Flower else ExpressiveShapes.Squircle, 10.dp))
                        .background(if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = number.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isNow) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = lesson.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isNow) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isNow) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.home_live_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    } else if (grade != null) {
                        val palette = gradePalette(grade)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.container)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.schedule_grade_badge, grade),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.content,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = subtitleParts,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isNow) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else ClaspColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (lesson.type != LessonType.REGULAR) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = lesson.type.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                val theme = lesson.theme.orPlaceholder().takeIf { it != "—" }
                if (theme != null) {
                    Text(
                        text = theme,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isNow) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (isNow && timer != null && !timer.isBreak) {
                    val minsLeft = ((timer.remainingSeconds + 59) / 60).toInt().coerceAtLeast(1)
                    val nowTime = now.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.home_left_minutes, minsLeft),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.home_now_end, nowTime, formatTime(lesson.timeEnd)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                    LinearProgressIndicator(
                        progress = { timer.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = ClaspColors.ProgressTrack,
                    )
                }

                lesson.homework?.takeIf { it.isNotBlank() }?.let { homework ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_hw_prefix, homework),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isNow) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Checkbox(
                            checked = done,
                            onCheckedChange = { checked ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onHomeworkChange(checked)
                            },
                            modifier = Modifier.size(48.dp),
                        )
                    }
                    if (lesson.hasFiles || lesson.hasBooks) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (lesson.hasFiles) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.schedule_files_chip),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (lesson.hasBooks) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.schedule_books_chip),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
