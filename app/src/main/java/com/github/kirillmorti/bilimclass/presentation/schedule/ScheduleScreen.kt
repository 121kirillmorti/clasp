/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Schedule screen matching Clasp Figma specification. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.schedule

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
import java.time.temporal.ChronoUnit
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.DayOfWeek
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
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
    /** Понедельник–воскресенье недели [selectedDate], даже если в БД нет занятий. */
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
        // Если был открыт «сегодня», после полуночи переходим на новый день.
        val selected = if (current.selectedDate == current.today) today else current.selectedDate
        val monday = selected.with(DayOfWeek.MONDAY)
        val displayDays = (0 until DISPLAY_DAY_COUNT).map { offset ->
            val date = monday.plusDays(offset.toLong())
            ScheduleDay(date = date, lessons = lessonsByDate[date].orEmpty())
        }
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
            is ScheduleEvent.DateSelected -> _ui.update { buildState(it.now, it.copy(selectedDate = event.date)) }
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
    data class Break(val minutes: Int, val before: Int) : ScheduleListItem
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
fun ScheduleScreen(
    factory: ViewModelProvider.Factory,
    onOpenTimetable: () -> Unit,
    onOpenBells: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: ScheduleViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()

    var opened by remember { mutableStateOf<Lesson?>(null) }
    var editing by remember { mutableStateOf<LessonDraft?>(null) }
    opened?.let { lesson ->
        LessonSheet(
            lesson = lesson,
            grade = state.marksByLesson[lesson.scheduleUuid]?.takeIf { it > 0 },
            onEdit = { draft ->
                opened = null
                editing = draft
            },
            onDismiss = { opened = null },
        )
    }
    editing?.let { LessonEditor(it, onDismiss = { editing = null }) }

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
            WeekSwitcher(
                monday = state.selectedDate.with(DayOfWeek.MONDAY),
                onShift = { vm.onEvent(ScheduleEvent.DateSelected(state.selectedDate.plusWeeks(it))) },
                onToday = { vm.onEvent(ScheduleEvent.DateSelected(state.today)) },
                showToday = state.selectedDate != state.today,
            )
        }

        item {
            WeekPager(
                selected = state.selectedDate,
                today = state.today,
                onSelect = { vm.onEvent(ScheduleEvent.DateSelected(it)) },
            )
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

            if (state.selectedDate == state.today && lessons.isNotEmpty()) {
                item { NextBellBanner(lessons = lessons, now = state.now) }
            }

            if (lessons.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_empty_day),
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
                                add(ScheduleListItem.Break(gap.toInt(), before = index))
                            }
                        }
                    }
                    add(ScheduleListItem.LessonItem(index + 1, lesson, lessons.getOrNull(index + 1)))
                }
            }
            items(scheduleItems, key = { item ->
                when (item) {
                    is ScheduleListItem.Break -> "break-${item.before}"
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
                        onClick = { opened = item.lesson },
                        onHomeworkChange = {
                            vm.onEvent(ScheduleEvent.HomeworkToggled(item.lesson.scheduleUuid, it))
                        },
                    )
                }
            }
        }

        item(key = "own-lessons") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = { editing = LessonDraft(date = state.selectedDate) }) {
                    Text(stringResource(R.string.lesson_add))
                }
                Row {
                    TextButton(onClick = onOpenTimetable) { Text(stringResource(R.string.timetable_title)) }
                    TextButton(onClick = onOpenBells) { Text(stringResource(R.string.bells_title)) }
                }
            }
        }
    }
}

@Composable
private fun WeekSwitcher(monday: LocalDate, onShift: (Long) -> Unit, onToday: () -> Unit, showToday: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onShift(-1) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.week_prev))
        }
        Text(
            "${formatDate(monday)} — ${formatDate(monday.plusDays(6))}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        IconButton(onClick = { onShift(1) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.week_next))
        }
        Spacer(Modifier.weight(1f))
        if (showToday) TextButton(onClick = onToday) { Text(stringResource(R.string.home_today)) }
    }
}

private const val WEEK_PAGES = 2_000

/** Недели листаются свайпом; день недели при перелистывании сохраняется. */
@Composable
private fun WeekPager(selected: LocalDate, today: LocalDate, onSelect: (LocalDate) -> Unit) {
    val anchor = remember { today.with(DayOfWeek.MONDAY).minusWeeks(WEEK_PAGES / 2L) }
    fun pageOf(date: LocalDate) = ChronoUnit.WEEKS.between(anchor, date.with(DayOfWeek.MONDAY)).toInt()
    val pager = rememberPagerState(pageOf(selected)) { WEEK_PAGES }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            val shift = page - pageOf(currentSelected)
            if (shift != 0) currentOnSelect(currentSelected.plusWeeks(shift.toLong()))
        }
    }
    LaunchedEffect(pageOf(selected)) {
        if (pager.currentPage != pageOf(selected)) pager.animateScrollToPage(pageOf(selected))
    }
    HorizontalPager(state = pager, pageSpacing = 12.dp) { page ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (offset in 0L..6L) {
                val date = anchor.plusWeeks(page.toLong()).plusDays(offset)
                DayChip(
                    date = date,
                    isToday = date == today,
                    selected = date == selected,
                    onClick = { onSelect(date) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DayChip(date: LocalDate, isToday: Boolean, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val locale = Locale.getDefault()
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).replaceFirstChar { it.uppercase(locale) }
    Column(
        modifier = modifier
            .height(76.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(vertical = 8.dp),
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
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        // Точка вместо слова «Сегодня»: семь дней помещаются без прокрутки.
        Box(
            Modifier
                .padding(top = 4.dp)
                .size(5.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    when {
                        !isToday -> Color.Transparent
                        selected -> MaterialTheme.colorScheme.onPrimary
                        else -> MaterialTheme.colorScheme.primary
                    },
                ),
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
    onClick: () -> Unit,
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
        onClick = onClick,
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
