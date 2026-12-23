/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Home screen matching Clasp Figma specification. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.home

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import com.github.kirillmorti.bilimclass.presentation.common.rememberContainer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ClaspColors
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes
import com.github.kirillmorti.bilimclass.core.designsystem.appShape
import com.github.kirillmorti.bilimclass.core.designsystem.gradePalette
import com.github.kirillmorti.bilimclass.core.util.formatTime
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.data.local.profile.GrowthPlanStore
import com.github.kirillmorti.bilimclass.data.local.profile.LocalProfileStore
import com.github.kirillmorti.bilimclass.domain.model.DiarySubject
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator
import com.github.kirillmorti.bilimclass.domain.usecase.LessonTimer
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveDiaryUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveScheduleUseCase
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
import java.time.format.DateTimeFormatter
import java.util.Locale

data class HomeUiState(
    val userName: String = "Ученик",
    val avatarUri: String? = null,
    val className: String = "",
    val schoolNumber: String = "",
    val subjects: List<DiarySubject> = emptyList(),
    val todayLessons: List<Lesson> = emptyList(),
    val tomorrowLessons: List<Lesson> = emptyList(),
    val marksByLesson: Map<String, Int> = emptyMap(),
    val selectedDayOffset: Int = 0,
    val homeworkCount: Int = 0,
    val now: LocalDateTime = LocalDateTime.now(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
)

class HomeViewModel(
    private val profileStore: LocalProfileStore,
    private val growthPlanStore: GrowthPlanStore,
    private val observeDiary: ObserveDiaryUseCase,
    private val observeSchedule: ObserveScheduleUseCase,
    private val repository: BilimClassRepository,
    private val syncUseCase: SyncUseCase,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        HomeUiState(
            userName = profileStore.profile.value.name,
            avatarUri = profileStore.profile.value.avatarUri,
            className = profileStore.profile.value.className,
            schoolNumber = profileStore.profile.value.schoolNumber,
        ),
    )
    val ui: StateFlow<HomeUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            profileStore.profile.collect { p ->
                _ui.update {
                    it.copy(
                        userName = p.name,
                        avatarUri = p.avatarUri,
                        className = p.className,
                        schoolNumber = p.schoolNumber,
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                observeDiary(),
                observeSchedule(),
                repository.observeHomeworkStates(),
                repository.observeMarks(),
            ) { subjects, days, done, marks ->
                val today = LocalDate.now()
                val tomorrow = today.plusDays(1)
                val todayDay = days.firstOrNull { it.date == today }
                val tomorrowDay = days.firstOrNull { it.date == tomorrow }
                val todayLessons = todayDay?.lessons?.sortedBy { it.timeStart ?: LocalTime.MAX } ?: emptyList()
                val tomorrowLessons = tomorrowDay?.lessons?.sortedBy { it.timeStart ?: LocalTime.MAX } ?: emptyList()
                val hwCount = todayLessons.count { !it.homework.isNullOrBlank() && done[it.scheduleUuid] != true }
                val marksByLesson = marks.associate { m ->
                    val grade = GradeCalculator.schoolGrade(
                        m.filledValues().mapNotNull { (_, v) ->
                            v.value?.let { it / (v.max?.takeIf { mx -> mx > 0.0 } ?: GradeCalculator.DEFAULT_MAX) }
                        }.average().takeIf { it.isFinite() },
                    )
                    (m.scheduleUuid ?: "") to (grade ?: 0)
                }
                _ui.value.copy(
                    subjects = subjects,
                    todayLessons = todayLessons,
                    tomorrowLessons = tomorrowLessons,
                    marksByLesson = marksByLesson,
                    homeworkCount = hwCount,
                    now = LocalDateTime.now(),
                    loading = false,
                )
            }.collect { _ui.value = it }
        }
        viewModelScope.launch {
            while (true) {
                delay(15_000)
                _ui.update { it.copy(now = LocalDateTime.now()) }
            }
        }
        refresh()
    }

    fun updateName(name: String) = profileStore.setName(name)
    fun updateAvatar(uri: Uri?) = profileStore.setAvatar(uri)
    fun addAdviceToPlan(title: String) = growthPlanStore.addTask(title)

    fun onEvent(event: HomeEvent) {
        when (event) {
            HomeEvent.Refresh -> refresh()
            is HomeEvent.DaySelected -> _ui.update { it.copy(selectedDayOffset = event.offset) }
        }
    }

    private fun refresh() {
        viewModelScope.launch {
            _ui.update { it.copy(refreshing = true) }
            syncUseCase().onFailure {
                _ui.update { s -> s.copy(error = s.error ?: it.message) }
            }
            _ui.update { it.copy(refreshing = false) }
        }
    }
}

sealed interface HomeEvent {
    data object Refresh : HomeEvent
    data class DaySelected(val offset: Int) : HomeEvent
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    factory: ViewModelProvider.Factory,
    modifier: Modifier = Modifier,
    onOpenSchedule: () -> Unit = {},
    onOpenGrowth: () -> Unit = {},
    onOpenRoute: (String) -> Unit = {},
    onRelogin: () -> Unit = {},
) {
    val vm: HomeViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri -> uri?.let { vm.updateAvatar(it) } }
    var showNameDialog by remember { mutableStateOf(false) }
    var nameInput by remember(state.userName) { mutableStateOf(state.userName) }
    var planAddedBanner by remember { mutableStateOf(false) }

    val weakest = state.subjects.filter { it.averagePercent != null }.minByOrNull { it.averagePercent!! }
    val visibleLessons = if (state.selectedDayOffset == 0) state.todayLessons else state.tomorrowLessons
    val homeworkLessons = state.todayLessons.filter { !it.homework.isNullOrBlank() }

    val expired by rememberContainer().session.expired.collectAsState()

    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = { vm.onEvent(HomeEvent.Refresh) },
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            GreetingCard(
                name = state.userName,
                className = state.className,
                schoolNumber = state.schoolNumber,
                avatarUri = state.avatarUri,
                onPickAvatar = { launcher.launch("image/*") },
                lessons = state.todayLessons,
                now = state.now,
                onEditName = {
                    nameInput = state.userName
                    showNameDialog = true
                },
            )
        }
        if (expired) item { ExpiredCard(onRelogin) }
        item { QuickActions(onOpenRoute) }
        item {
            val averageFive = state.subjects.mapNotNull { it.averageFive }.takeIf { it.isNotEmpty() }?.average()
            StatCardsRow(averageFive = averageFive, homeworkCount = state.homeworkCount)
        }
        item {
            val planText = weakest?.let { context.getString(R.string.growth_plan_repeat, it.name) }
                ?: stringResource(R.string.home_advice_good)
            AdviceCard(
                subject = weakest?.name,
                added = planAddedBanner,
                onToPlan = {
                    if (weakest != null) {
                        vm.addAdviceToPlan(planText)
                        planAddedBanner = true
                    }
                    onOpenGrowth()
                },
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.title_schedule),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayTogglePill(
                        text = stringResource(R.string.home_today),
                        selected = state.selectedDayOffset == 0,
                        onClick = { vm.onEvent(HomeEvent.DaySelected(0)) },
                    )
                    DayTogglePill(
                        text = stringResource(R.string.home_tomorrow),
                        selected = state.selectedDayOffset == 1,
                        onClick = { vm.onEvent(HomeEvent.DaySelected(1)) },
                    )
                }
            }
        }
        if (visibleLessons.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Text(
                        text = stringResource(R.string.home_no_lessons),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClaspColors.TextMuted,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            val previewLessons = visibleLessons.take(4)
            itemsIndexed(previewLessons, key = { _, lesson -> lesson.scheduleUuid }) { index, lesson ->
                HomeLessonRow(
                    number = index + 1,
                    lesson = lesson,
                    next = previewLessons.getOrNull(index + 1),
                    now = state.now,
                    grade = state.marksByLesson[lesson.scheduleUuid]?.takeIf { it > 0 },
                )
            }
        }
        item {
            HomeworkPreviewSection(
                lessons = homeworkLessons,
                onSeeAll = onOpenSchedule,
            )
        }
    }
    }

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text(stringResource(R.string.home_edit_name)) },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (nameInput.isNotBlank()) vm.updateName(nameInput)
                    showNameDialog = false
                }) { Text(stringResource(R.string.home_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) { Text(stringResource(R.string.home_cancel)) }
            },
        )
    }
}

@Composable
private fun DayTogglePill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .defaultMinSize(minWidth = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun GreetingCard(
    name: String,
    className: String,
    schoolNumber: String,
    avatarUri: String?,
    lessons: List<Lesson>,
    now: LocalDateTime,
    onPickAvatar: () -> Unit,
    onEditName: () -> Unit,
) {
    val schoolPart = schoolNumber.takeIf { it.isNotBlank() }?.let { stringResource(R.string.home_school_format, it) }
    val subtitle = listOfNotNull(
        className.takeIf { it.isNotBlank() },
        schoolPart,
    ).joinToString(" · ").ifBlank { stringResource(R.string.home_current_period) }

    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.linearGradient(listOf(scheme.primaryContainer, scheme.surfaceContainerHigh))),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(appShape(ExpressiveShapes.Cookie9, 18.dp))
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onPickAvatar),
                contentAlignment = Alignment.Center,
            ) {
                if (avatarUri != null) {
                    AsyncImage(
                        model = avatarUri,
                        contentDescription = stringResource(R.string.home_avatar_cd),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text(
                        text = name.take(2).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_greeting, name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onEditName,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.home_edit_name_cd),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        dayStatus(lessons, now)?.let {
            Text(
                it,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onPrimaryContainer,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            )
        }
    }
}

/** Строка «что сейчас» под приветствием; null — уроков сегодня нет или у них нет времени. */
@Composable
private fun dayStatus(lessons: List<Lesson>, now: LocalDateTime): String? {
    val timed = lessons.filter { it.timeStart != null && it.timeEnd != null }
    if (timed.isEmpty()) return null
    val time = now.toLocalTime()
    timed.firstOrNull { !time.isBefore(it.timeStart) && time.isBefore(it.timeEnd) }
        ?.let { return stringResource(R.string.home_now_lesson, it.title) }
    val next = timed.firstOrNull { time.isBefore(it.timeStart) } ?: return stringResource(R.string.home_day_done)
    return stringResource(R.string.home_next_lesson, next.title, formatTime(next.timeStart))
}

@Composable
private fun ExpiredCard(onRelogin: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val content = MaterialTheme.colorScheme.onErrorContainer
        Text(stringResource(R.string.session_expired_title), style = MaterialTheme.typography.titleMedium, color = content)
        Text(stringResource(R.string.session_expired_text), style = MaterialTheme.typography.bodyMedium, color = content)
        Button(onClick = onRelogin) { Text(stringResource(R.string.session_relogin)) }
    }
}

private data class QuickAction(val route: String, val icon: ImageVector, val title: Int)

private val quickActions = listOf(
    QuickAction("office_grades", Icons.Rounded.WorkspacePremium, R.string.office_grades),
    QuickAction("timetable", Icons.Rounded.EditCalendar, R.string.timetable_title),
    QuickAction("okulyk", Icons.AutoMirrored.Rounded.MenuBook, R.string.okulyk_title),
    QuickAction("office_homework", Icons.Rounded.Checklist, R.string.office_homework),
    QuickAction("office_chats", Icons.Rounded.Forum, R.string.office_chats),
)

@Composable
private fun QuickActions(onOpen: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(quickActions, key = { it.route }) { action ->
            Column(
                modifier = Modifier
                    .width(116.dp)
                    .heightIn(min = 104.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { onOpen(action.route) }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(action.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(action.title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StatCardsRow(averageFive: Double?, homeworkCount: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 120.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_avg_score),
                    style = MaterialTheme.typography.bodySmall,
                    color = ClaspColors.TextMuted,
                )
                Text(
                    text = averageFive?.let { String.format(Locale.getDefault(), "%.2f", it).replace('.', ',') } ?: "—",
                    style = MaterialTheme.typography.displaySmall,
                    color = ClaspColors.Grade5Text,
                )
                Text(
                    text = stringResource(R.string.home_current_period),
                    style = MaterialTheme.typography.bodySmall,
                    color = ClaspColors.TextMuted,
                )
            }
        }
        Card(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 120.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_homework),
                    style = MaterialTheme.typography.bodySmall,
                    color = ClaspColors.TextMuted,
                )
                Text(
                    text = stringResource(R.string.home_tasks_count, homeworkCount),
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.home_today),
                    style = MaterialTheme.typography.bodySmall,
                    color = ClaspColors.TextMuted,
                )
            }
        }
    }
}

@Composable
private fun AdviceCard(
    subject: String?,
    added: Boolean,
    onToPlan: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ClaspColors.Grade5Container)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_advice_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = ClaspColors.Grade5Text,
                )
            }
            Text(
                text = if (subject != null) {
                    stringResource(R.string.home_advice_weak, subject)
                } else {
                    stringResource(R.string.home_advice_good)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (added) stringResource(R.string.home_added_to_plan) else stringResource(R.string.home_advice_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = ClaspColors.TextMuted,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = onToPlan,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    modifier = Modifier.height(52.dp),
                ) {
                    Text(
                        text = stringResource(R.string.home_to_plan),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeLessonRow(
    number: Int,
    lesson: Lesson,
    next: Lesson?,
    now: LocalDateTime,
    grade: Int?,
) {
    val timer = LessonTimer.calculate(lesson, next, now)
    val isNow = run {
        val date = lesson.date ?: return@run false
        val s = lesson.timeStart ?: return@run false
        val e = lesson.timeEnd ?: return@run false
        val start = date.atTime(s)
        val end = date.atTime(e)
        !now.isBefore(start) && now.isBefore(end)
    }
    val cabinet = lesson.cabinet?.takeIf { it.isNotBlank() }
    val cabinetLabel = if (cabinet == null) {
        stringResource(R.string.cabinet_unspecified)
    } else {
        cabinet
    }
    val timeText = "${formatTime(lesson.timeStart)} – ${formatTime(lesson.timeEnd)} · $cabinetLabel"

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isNow) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(
                            appShape(
                                if (isNow) ExpressiveShapes.Flower else ExpressiveShapes.Squircle,
                                12.dp,
                            ),
                        )
                        .background(if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isNow) {
                        Icon(
                            Icons.Rounded.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Text(
                            text = number.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isNow) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        ClaspColors.TextMuted
                    },
                    maxLines = 1,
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

            Text(
                text = lesson.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isNow) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (isNow && timer != null && !timer.isBreak) {
                val minsLeft = ((timer.remainingSeconds + 59) / 60).toInt().coerceAtLeast(1)
                val nowTimeStr = now.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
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
                        text = stringResource(R.string.home_now_end, nowTimeStr, formatTime(lesson.timeEnd)),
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
        }
    }
}

@Composable
private fun HomeworkPreviewSection(
    lessons: List<Lesson>,
    onSeeAll: () -> Unit,
) {
    if (lessons.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_homework_block),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.home_all_count, lessons.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        lessons.take(2).forEach { lesson ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = lesson.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    lesson.homework?.takeIf { it.isNotBlank() }?.let { hw ->
                        Text(
                            text = hw,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
