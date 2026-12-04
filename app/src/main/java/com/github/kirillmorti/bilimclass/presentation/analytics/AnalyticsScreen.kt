/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Analytics in the style of the Figma redesign. Official APK untouched.
 */
package com.github.kirillmorti.bilimclass.presentation.analytics

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.github.kirillmorti.bilimclass.domain.model.AnalyticsSnapshot
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveAnalyticsUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.github.kirillmorti.bilimclass.presentation.analytics.AnalyticsViewModel
import kotlin.math.roundToInt

data class AnalyticsUiState(val snapshot: AnalyticsSnapshot = AnalyticsSnapshot())

class AnalyticsViewModel(observeAnalytics: ObserveAnalyticsUseCase) : ViewModel() {
    val ui: StateFlow<AnalyticsUiState> = observeAnalytics()
        .map { AnalyticsUiState(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsUiState())
}

@Composable
fun AnalyticsScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    val vm: AnalyticsViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()
    val snapshot = state.snapshot

    var tab by remember { mutableStateOf("Предметы") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionTitle("Аналитика", "Личный прогресс по предметам и урокам")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpressiveCapsule("Предметы", tab == "Предметы", { tab = "Предметы" })
                ExpressiveCapsule("Уроки", tab == "Уроки", { tab = "Уроки" })
            }
        }
        if (tab == "Предметы") {
            item { SubjectBarsCard(snapshot) }
            item { SubjectRowsCard(snapshot) }
        } else {
            item { LessonRowsCard(snapshot) }
            item { HeatmapCard(snapshot) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("оценок за неделю", snapshot.perSubject.sumOf { it.gradedCount }.toString(), Modifier.weight(1f))
                StatCard("комментарии", snapshot.commentsCount.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("пропуски по болезни", snapshot.missedBySick.toString(), Modifier.weight(1f))
                StatCard("другие пропуски", snapshot.otherAbsences.toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SubjectBarsCard(snapshot: AnalyticsSnapshot) {
    val weeks = remember(snapshot) { weeklyAverages(snapshot) }
    val max = weeks.maxOrNull()?.coerceAtLeast(1f) ?: 1f
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Динамика среднего балла", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(120.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                weeks.forEachIndexed { index, value ->
                    val fraction = (value / max).coerceIn(0f, 1f)
                    val animated by animateFloatAsState(targetValue = fraction, animationSpec = tween(600), label = "bar")
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height((animated * 100).dp.coerceAtLeast(4.dp))
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .background(if (index == weeks.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("${index + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun weeklyAverages(snapshot: AnalyticsSnapshot): List<Float> {
    val lessonsByUuid = snapshot.perSubject.flatMap { it.lessons }.associateBy { it.scheduleUuid }
    val marksByWeek = linkedMapOf<Int, MutableList<Double>>()
    snapshot.perSubject.forEach { subject ->
        subject.marks.forEach { mark ->
            val date = lessonsByUuid[mark.scheduleUuid]?.date ?: return@forEach
            val week = date.get(java.time.temporal.WeekFields.of(java.util.Locale.getDefault()).weekOfYear())
            mark.filledValues().forEach { (_, v) ->
                v.value?.let { value ->
                    val max = v.max?.takeIf { it > 0.0 } ?: 5.0
                    marksByWeek.getOrPut(week) { mutableListOf() }.add(value / max * 100.0)
                }
            }
        }
    }
    if (marksByWeek.isEmpty()) return listOf(0f)
    return marksByWeek.toSortedMap().values.map { it.average().toFloat().coerceIn(0f, 100f) }
}

@Composable
private fun SubjectRowsCard(snapshot: AnalyticsSnapshot) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Средний балл по предметам", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            snapshot.perSubject.forEach { subject ->
                val percent = subject.averagePercent ?: 0.0
                val color = when (GradeCalculator.gradeFromPercent(percent)) {
                    5 -> MaterialTheme.colorScheme.tertiary
                    4 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.error
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(subject.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    LinearProgressIndicator(
                        progress = { (percent / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.width(120.dp).height(8.dp).clip(RoundedCornerShape(50)),
                        color = color,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${percent.pretty()}%", style = MaterialTheme.typography.labelLarge, color = color)
                }
            }
        }
    }
}

@Composable
private fun LessonRowsCard(snapshot: AnalyticsSnapshot) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Средний балл по урокам", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            snapshot.perSubject.forEach { subject ->
                val percent = subject.averagePercent ?: 0.0
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Text(subject.name.take(3).uppercase(), style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(subject.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.clip(RoundedCornerShape(50)).background(
                        when (GradeCalculator.gradeFromPercent(percent)) {
                            5 -> MaterialTheme.colorScheme.tertiaryContainer
                            4 -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.errorContainer
                        }
                    ).padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Text("${percent.pretty()}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeatmapCard(snapshot: AnalyticsSnapshot) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Тепловая карта оценок", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            val days = listOf("Пн", "Вт", "Ср", "Чт", "Пт")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("", modifier = Modifier.width(28.dp))
                days.forEach { d ->
                    Text(d, modifier = Modifier.width(40.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            repeat(4) { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${row + 1}", modifier = Modifier.width(28.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    repeat(5) { col ->
                        val grade = ((snapshot.distribution.getOrNull((row + col) % snapshot.distribution.size)?.label?.toIntOrNull() ?: 4))
                        val color = when (grade) {
                            5 -> MaterialTheme.colorScheme.tertiary
                            4 -> MaterialTheme.colorScheme.primary
                            3 -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.error
                        }
                        Box(
                            Modifier.size(40.dp, 28.dp).clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(grade.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}