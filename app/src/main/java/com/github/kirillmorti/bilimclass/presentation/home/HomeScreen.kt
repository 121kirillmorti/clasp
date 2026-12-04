/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Home dashboard in the style of the Figma redesign. Official APK untouched.
 */
package com.github.kirillmorti.bilimclass.presentation.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.ScoreMedallion
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.StatPill
import com.github.kirillmorti.bilimclass.core.designsystem.appShape
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.util.formatTime
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.domain.model.DiarySubject
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.model.ScheduleDay
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveDiaryUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveScheduleUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SyncUseCase
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class HomeUiState(
    val userName: String = "Ученик",
    val avatarUri: String? = null,
    val subjects: List<DiarySubject> = emptyList(),
    val todayLessons: List<Lesson> = emptyList(),
    val tomorrowLessons: List<Lesson> = emptyList(),
    val selectedDayOffset: Int = 0,
    val homeworkCount: Int = 0,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
)

class HomeViewModel(
    private val profileStore: com.github.kirillmorti.bilimclass.data.local.profile.LocalProfileStore,
    private val observeDiary: ObserveDiaryUseCase,
    private val observeSchedule: ObserveScheduleUseCase,
    private val repository: BilimClassRepository,
    private val syncUseCase: SyncUseCase,
) : ViewModel() {
    private val _ui = MutableStateFlow(
        HomeUiState(userName = profileStore.profile.value.name, avatarUri = profileStore.profile.value.avatarUri)
    )
    val ui: StateFlow<HomeUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            profileStore.profile.collect { p ->
                _ui.update { it.copy(userName = p.name, avatarUri = p.avatarUri) }
            }
        }
        viewModelScope.launch {
            combine(
                observeDiary(),
                observeSchedule(),
                repository.observeHomeworkStates(),
            ) { subjects, days, done ->
                val today = LocalDate.now()
                val tomorrow = today.plusDays(1)
                val todayDay = days.firstOrNull { it.date == today }
                val tomorrowDay = days.firstOrNull { it.date == tomorrow }
                val todayLessons = todayDay?.lessons?.sortedBy { it.timeStart ?: java.time.LocalTime.MAX } ?: emptyList()
                val tomorrowLessons = tomorrowDay?.lessons?.sortedBy { it.timeStart ?: java.time.LocalTime.MAX } ?: emptyList()
                val hwCount = todayLessons.count { !it.homework.isNullOrBlank() && done[it.scheduleUuid] != true }
                HomeUiState(
                    userName = _ui.value.userName,
                    avatarUri = _ui.value.avatarUri,
                    subjects = subjects,
                    todayLessons = todayLessons,
                    tomorrowLessons = tomorrowLessons,
                    selectedDayOffset = _ui.value.selectedDayOffset,
                    homeworkCount = hwCount,
                    loading = false,
                    refreshing = _ui.value.refreshing,
                    error = _ui.value.error,
                )
            }.collect { _ui.value = it }
        }
        refresh()
    }

    fun updateName(name: String) = profileStore.setName(name)
    fun updateAvatar(uri: android.net.Uri?) = profileStore.setAvatar(uri)

    fun onEvent(event: HomeEvent) {
        when (event) {
            HomeEvent.Refresh -> refresh()
            is HomeEvent.DaySelected -> _ui.update { it.copy(selectedDayOffset = event.offset) }
        }
    }

    private fun refresh() {
        viewModelScope.launch {
            _ui.update { it.copy(refreshing = true) }
            syncUseCase().onFailure { _ui.update { s -> s.copy(error = s.error ?: it.message) } }
            _ui.update { it.copy(refreshing = false) }
        }
    }
}

sealed interface HomeEvent {
    data object Refresh : HomeEvent
    data class DaySelected(val offset: Int) : HomeEvent
}

@Composable
fun HomeScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    val vm: HomeViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { vm.updateAvatar(it) } }
    var showNameDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var nameInput by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(state.userName) }

    val overallPercent = state.subjects
        .mapNotNull { it.averagePercent }
        .takeIf { it.isNotEmpty() }
        ?.average()

    val weakest = state.subjects.filter { it.averagePercent != null }.minByOrNull { it.averagePercent!! }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            GreetingCard(
                name = state.userName,
                avatarUri = state.avatarUri,
                overallPercent = overallPercent,
                homeworkCount = state.homeworkCount,
                onNameChange = vm::updateName,
                onPickAvatar = { launcher.launch("image/*") },
                onEditName = { showNameDialog = true },
            )
        }
        item {
            val averageFive = state.subjects.mapNotNull { it.averageFive }.takeIf { it.isNotEmpty() }?.average()
            StatCardsRow(averageFive = averageFive, homeworkCount = state.homeworkCount)
        }
        item {
            AdviceCard(subject = weakest?.name)
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Расписание", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip("Сегодня", state.selectedDayOffset == 0) { vm.onEvent(HomeEvent.DaySelected(0)) }
                    FilterChip("Завтра", state.selectedDayOffset == 1) { vm.onEvent(HomeEvent.DaySelected(1)) }
                }
            }
        }
        val visibleLessons = if (state.selectedDayOffset == 0) state.todayLessons else state.tomorrowLessons
        if (visibleLessons.isEmpty()) {
            item { Text("Уроков нет", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            itemsIndexed(visibleLessons.take(4), key = { _, lesson -> lesson.scheduleUuid }) { index, lesson ->
                HomeLessonRow(number = index + 1, lesson = lesson)
            }
        }
        item {
            HomeworkPreviewCard(lessons = state.todayLessons.filter { !it.homework.isNullOrBlank() })
        }
    }
    if (showNameDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("Имя профиля") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    if (nameInput.isNotBlank()) vm.updateName(nameInput)
                    showNameDialog = false
                }) { Text("Сохранить") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showNameDialog = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GreetingCard(
    name: String,
    avatarUri: String?,
    overallPercent: Double?,
    homeworkCount: Int,
    onNameChange: (String) -> Unit,
    onPickAvatar: () -> Unit,
    onEditName: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable { onPickAvatar() },
                contentAlignment = Alignment.Center,
            ) {
                if (avatarUri != null) {
                    coil.compose.AsyncImage(
                        model = avatarUri,
                        contentDescription = "Аватар",
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                } else {
                    Text(
                        text = name.take(2).uppercase(Locale("ru")),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Привет, $name!",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    androidx.compose.material3.IconButton(onClick = onEditName) {
                        androidx.compose.material3.Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Изменить имя",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Text(
                    "Текущий период",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun StatCardsRow(averageFive: Double?, homeworkCount: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Ср. балл", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    averageFive?.pretty() ?: "—",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Text("Текущий период", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Card(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Домашка", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "$homeworkCount задания",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text("к понедельнику", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AdviceCard(subject: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        "Совет дня",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (subject != null)
                    "Обрати внимание на предмет «$subject» — он ниже остальных. 10 минут повторения в день помогут выйти на новую оценку."
                else "Все предметы в отличной форме — так держать!",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(
                    onClick = {},
                    shape = RoundedCornerShape(50),
                ) { Text("В план") }
            }
        }
    }
}

@Composable
private fun HomeLessonRow(number: Int, lesson: Lesson) {
    val isNow = run {
        val date = lesson.date ?: return@run false
        val s = lesson.timeStart ?: return@run false
        val e = lesson.timeEnd ?: return@run false
        val start = date.atTime(s); val end = date.atTime(e)
        val now = java.time.LocalDateTime.now()
        !now.isBefore(start) && now.isBefore(end)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isNow) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(com.github.kirillmorti.bilimclass.core.designsystem.polygonShape(com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes.SoftBurst))
                    .background(if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(number.toString(), style = MaterialTheme.typography.labelSmall, color = if (isNow) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.width(56.dp)) {
                Text(formatTime(lesson.timeStart), style = MaterialTheme.typography.titleMedium)
                Text(formatTime(lesson.timeEnd), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(lesson.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val cabinet = lesson.cabinet?.takeIf { it.isNotBlank() }
                Text(
                    if (cabinet == null) stringResource(R.string.cabinet_unspecified)
                    else stringResource(R.string.cabinet_format, cabinet),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isNow) {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text("Идёт", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

@Composable
private fun HomeworkPreviewCard(lessons: List<Lesson>) {
    if (lessons.isEmpty()) return
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Домашка на сегодня", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text("Все (${lessons.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp))
            lessons.take(2).forEach { lesson ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                    Spacer(Modifier.width(8.dp))
                    Text(lesson.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    val cabinet = lesson.cabinet?.takeIf { it.isNotBlank() }
                    Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 8.dp, vertical = 2.dp)) {
                        Text(
                            if (cabinet == null) stringResource(R.string.cabinet_unspecified)
                            else stringResource(R.string.cabinet_format, cabinet),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                lesson.homework?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}