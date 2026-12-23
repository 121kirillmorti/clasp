/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Growth zone screen matching Clasp Figma specification. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.growth

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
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
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.data.local.profile.GrowthPlanStore
import com.github.kirillmorti.bilimclass.data.local.profile.WeeklyPlanTask
import com.github.kirillmorti.bilimclass.domain.model.DiarySubject
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveDiaryUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveScheduleUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SetHomeworkDoneUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SyncUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

data class GrowthUiState(
    val currentPercent: Double? = null,
    val currentFive: Double? = null,
    val goalFive: Double = 4.8,
    val growthPoints: List<DiarySubject> = emptyList(),
    val planTasks: List<WeeklyPlanTask> = emptyList(),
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
    private val planStore: GrowthPlanStore,
    private val setHomeworkDone: SetHomeworkDoneUseCase,
    private val syncUseCase: SyncUseCase,
) : ViewModel() {
    private val _ui = MutableStateFlow(GrowthUiState())
    val ui: StateFlow<GrowthUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                observeDiary(),
                observeSchedule(),
                repository.observeHomeworkStates(),
                planStore.tasks,
            ) { subjects, days, done, tasks ->
                val current = subjects.mapNotNull { it.averagePercent }.takeIf { it.isNotEmpty() }?.average()
                val currentFive = subjects.mapNotNull { it.averageFive }.takeIf { it.isNotEmpty() }?.average()
                val weak = subjects.filter { it.averagePercent != null }.sortedBy { it.averagePercent }.take(3)
                val today = LocalDate.now()
                val todayDay = days.firstOrNull { it.date == today } ?: days.firstOrNull()
                val hw = todayDay?.lessons?.filter { !it.homework.isNullOrBlank() } ?: emptyList()
                GrowthUiState(
                    currentPercent = current,
                    currentFive = currentFive,
                    goalFive = 4.8,
                    growthPoints = weak,
                    planTasks = tasks,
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
            is GrowthEvent.PlanAdded -> planStore.addTask(event.title)
            is GrowthEvent.PlanToggled -> planStore.toggleTask(event.id, event.done)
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
    data class PlanAdded(val title: String) : GrowthEvent
    data class PlanToggled(val id: String, val done: Boolean) : GrowthEvent
}

@Composable
fun GrowthScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    val vm: GrowthViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionTitle(
                stringResource(R.string.title_growth),
                stringResource(R.string.growth_subtitle),
            )
        }

        item {
            GoalCard(currentFive = state.currentFive, goalFive = state.goalFive)
        }

        item {
            Text(
                text = stringResource(R.string.growth_points_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        items(state.growthPoints, key = { it.subjectId }) { subject ->
            GrowthPointCard(
                subject = subject,
                onPlan = {
                    vm.onEvent(
                        GrowthEvent.PlanAdded(
                            context.getString(R.string.growth_plan_repeat, subject.name),
                        ),
                    )
                },
            )
        }

        item {
            Text(
                text = stringResource(R.string.growth_achievements),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AchievementTile(
                    title = stringResource(R.string.growth_ach_1),
                    icon = Icons.Rounded.EmojiEvents,
                    tint = ClaspColors.Grade5Text,
                    bg = ClaspColors.Grade5Container,
                    polygon = ExpressiveShapes.Sunny,
                    modifier = Modifier.weight(1f),
                )
                AchievementTile(
                    title = stringResource(R.string.growth_ach_2),
                    icon = Icons.Rounded.Shield,
                    tint = ClaspColors.Grade4Text,
                    bg = ClaspColors.Grade4Container,
                    polygon = ExpressiveShapes.Flower,
                    modifier = Modifier.weight(1f),
                )
                AchievementTile(
                    title = stringResource(R.string.growth_ach_3),
                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                    tint = MaterialTheme.colorScheme.primary,
                    bg = MaterialTheme.colorScheme.primaryContainer,
                    polygon = ExpressiveShapes.Puffy,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Text(
                text = stringResource(R.string.growth_week_plan),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        if (state.planTasks.isEmpty() && state.homeworkItems.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Text(
                        text = stringResource(R.string.growth_plan_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ClaspColors.TextMuted,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        state.planTasks.forEach { task ->
                            ChecklistRow(
                                title = task.title,
                                subtitle = null,
                                checked = task.done,
                                onToggle = { vm.onEvent(GrowthEvent.PlanToggled(task.id, !task.done)) },
                            )
                        }
                        state.homeworkItems.forEach { lesson ->
                            val checked = state.homeworkDone[lesson.scheduleUuid] == true
                            ChecklistRow(
                                title = lesson.title,
                                subtitle = lesson.homework,
                                checked = checked,
                                onToggle = { vm.onEvent(GrowthEvent.HomeworkToggled(lesson.scheduleUuid, !checked)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GoalCard(currentFive: Double?, goalFive: Double) {
    val diff = (goalFive - (currentFive ?: 0.0)).coerceAtLeast(0.0)
    val progress = ((currentFive ?: 0.0) / goalFive).toFloat().coerceIn(0f, 1f)
    val animated by animateFloatAsState(targetValue = progress, animationSpec = tween(800), label = "goal")

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(
                    R.string.growth_goal_title,
                    String.format(Locale.getDefault(), "%.2f", goalFive).replace('.', ','),
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            LinearProgressIndicator(
                progress = { animated },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = ClaspColors.ProgressTrack,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(
                        R.string.growth_now,
                        currentFive?.let { String.format(Locale.getDefault(), "%.2f", it).replace('.', ',') } ?: "—",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
                Text(
                    text = if (currentFive != null && diff <= 0.0) {
                        stringResource(R.string.growth_goal_done)
                    } else {
                        stringResource(
                            R.string.growth_left,
                            String.format(Locale.getDefault(), "%.2f", diff).replace('.', ','),
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@Composable
private fun GrowthPointCard(subject: DiarySubject, onPlan: () -> Unit) {
    val percent = subject.averagePercent ?: 0.0
    val grade = GradeCalculator.gradeFromPercent(percent) ?: 2
    val (badgeRes, badgeBg, badgeFg) = when {
        grade < 4 -> Triple(R.string.growth_badge_zone, ClaspColors.Grade2Container, ClaspColors.Grade2Text)
        grade == 4 -> Triple(R.string.growth_badge_stability, ClaspColors.Grade4Container, ClaspColors.Grade4Text)
        else -> Triple(R.string.growth_badge_down, ClaspColors.Grade3Container, ClaspColors.Grade3Text)
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(badgeBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(badgeRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                    )
                }
            }
            Text(
                text = stringResource(R.string.growth_avg_line, percent.pretty()),
                style = MaterialTheme.typography.bodySmall,
                color = ClaspColors.TextMuted,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = onPlan,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.growth_plan_btn),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun AchievementTile(
    title: String,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    polygon: androidx.graphics.shapes.RoundedPolygon,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(appShape(polygon, 10.dp))
                    .background(bg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ChecklistRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (checked) MaterialTheme.colorScheme.primary else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (checked) MaterialTheme.colorScheme.primary else ClaspColors.Outline,
                    shape = RoundedCornerShape(6.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                ),
                color = if (checked) ClaspColors.TextMuted else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    color = ClaspColors.TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
