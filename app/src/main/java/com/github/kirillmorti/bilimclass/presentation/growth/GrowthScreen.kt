/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Growth zone in the style of the Figma redesign. Official APK untouched.
 */
package com.github.kirillmorti.bilimclass.presentation.growth

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.domain.model.DiarySubject
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveDiaryUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveScheduleUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SetHomeworkDoneUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SyncUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate

data class GrowthUiState(
    val currentPercent: Double? = null,
    val currentFive: Double? = null,
    val goalPercent: Double = 4.8,
    val growthPoints: List<DiarySubject> = emptyList(),
    val homeworkItems: List<Lesson> = emptyList(),
    val homeworkDone: Map<String, Boolean> = emptyMap(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
)

class GrowthViewModel(
    private val observeDiary: ObserveDiaryUseCase,
    private val observeSchedule: ObserveScheduleUseCase,
    private val repository: BilimClassRepository,
    private val setHomeworkDone: SetHomeworkDoneUseCase,
    private val syncUseCase: SyncUseCase,
) : ViewModel() {
    private val _ui = MutableStateFlow(GrowthUiState())
    val ui: StateFlow<GrowthUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            combine(observeDiary(), observeSchedule(), repository.observeHomeworkStates()) { subjects, days, done ->
                val current = subjects.mapNotNull { it.averagePercent }.takeIf { it.isNotEmpty() }?.average()
                val currentFive = subjects.mapNotNull { it.averageFive }.takeIf { it.isNotEmpty() }?.average()
                val weak = subjects.filter { it.averagePercent != null }.sortedBy { it.averagePercent }.take(3)
                val today = LocalDate.now()
                val todayDay = days.firstOrNull { it.date == today } ?: days.firstOrNull()
                val hw = todayDay?.lessons?.filter { !it.homework.isNullOrBlank() } ?: emptyList()
                GrowthUiState(
                    currentPercent = current,
                    currentFive = currentFive,
                    goalPercent = 4.8,
                    growthPoints = weak,
                    homeworkItems = hw,
                    homeworkDone = done,
                    loading = false,
                    refreshing = _ui.value.refreshing,
                    error = _ui.value.error,
                )
            }.collect { _ui.value = it }
        }
        refresh()
    }

    fun onEvent(event: GrowthEvent) {
        when (event) {
            GrowthEvent.Refresh -> refresh()
            is GrowthEvent.HomeworkToggled -> viewModelScope.launch {
                setHomeworkDone(event.uuid, event.done)
            }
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

sealed interface GrowthEvent {
    data object Refresh : GrowthEvent
    data class HomeworkToggled(val uuid: String, val done: Boolean) : GrowthEvent
}

@Composable
fun GrowthScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    val vm: GrowthViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("Зона роста", "Что подтянуть до конца четверти") }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Цель: ${state.goalPercent.pretty()} к концу четверти", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    val progress = ((state.currentFive ?: 0.0) / state.goalPercent).toFloat().coerceIn(0f, 1f)
                    val animated by animateFloatAsState(targetValue = progress, animationSpec = tween(800), label = "goal")
                    LinearProgressIndicator(
                        progress = { animated },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Сейчас ${state.currentFive?.pretty() ?: "—"}", style = MaterialTheme.typography.bodyMedium)
                        Text("Осталось ${(state.goalPercent - (state.currentFive ?: 0.0)).pretty()} балла", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Text("Точки роста", style = MaterialTheme.typography.headlineSmall) }
        items(state.growthPoints, key = { it.subjectId }) { subject ->
            val percent = subject.averagePercent ?: 0.0
            val badge = when {
                percent < 65.0 -> "Зона роста"
                percent < 85.0 -> "Нужна стабильность"
                else -> "Тренд вниз"
            }
            val badgeColor = when {
                percent < 65.0 -> MaterialTheme.colorScheme.errorContainer
                percent < 85.0 -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.secondaryContainer
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(subject.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        Box(Modifier.clip(RoundedCornerShape(50)).background(badgeColor).padding(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(badge, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Text("Средний балл ${percent.pretty()}%", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ /* plan */ }, shape = RoundedCornerShape(50)) { Text("Запланировать") }
                    }
                }
            }
        }
        item { Text("Достижения", style = MaterialTheme.typography.headlineSmall) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("10 подряд без двоек" to MaterialTheme.colorScheme.tertiary,
                    "Неделя без пропусков" to MaterialTheme.colorScheme.primary,
                    "Рост на 0,5 балла" to MaterialTheme.colorScheme.secondary).forEach { (title, color) ->
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(24.dp).clip(CircleShape).background(color))
                            Spacer(Modifier.height(8.dp))
                            Text(title, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item { Text("План на неделю", style = MaterialTheme.typography.headlineSmall) }
        if (state.homeworkItems.isEmpty()) {
            item { Text("На этот день домашних заданий нет.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(state.homeworkItems, key = { it.scheduleUuid }) { lesson ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = state.homeworkDone[lesson.scheduleUuid] == true,
                        onCheckedChange = { vm.onEvent(GrowthEvent.HomeworkToggled(lesson.scheduleUuid, it)) },
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(lesson.title, style = MaterialTheme.typography.titleMedium)
                        lesson.homework?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}