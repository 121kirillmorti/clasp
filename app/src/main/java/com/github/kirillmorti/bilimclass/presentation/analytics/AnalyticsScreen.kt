/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Analytics screen matching Clasp Figma specification. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.analytics

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ClaspColors
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.gradePalette
import com.github.kirillmorti.bilimclass.core.designsystem.gradePaletteForPercent
import com.github.kirillmorti.bilimclass.core.util.formatTime
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.domain.model.AnalyticsSnapshot
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveAnalyticsUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

data class AnalyticsUiState(val snapshot: AnalyticsSnapshot = AnalyticsSnapshot())

class AnalyticsViewModel(observeAnalytics: ObserveAnalyticsUseCase) : ViewModel() {
    val ui: StateFlow<AnalyticsUiState> = observeAnalytics()
        .map { AnalyticsUiState(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsUiState())
}

private enum class AnalyticsTab { SUBJECTS, LESSONS }

@Composable
fun AnalyticsScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    val vm: AnalyticsViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()
    val snapshot = state.snapshot

    var tab by remember { mutableStateOf(AnalyticsTab.SUBJECTS) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionTitle(
                stringResource(R.string.title_analytics),
                stringResource(R.string.analytics_subtitle),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnalyticsTogglePill(
                    text = stringResource(R.string.analytics_tab_subjects),
                    selected = tab == AnalyticsTab.SUBJECTS,
                    onClick = { tab = AnalyticsTab.SUBJECTS },
                )
                AnalyticsTogglePill(
                    text = stringResource(R.string.analytics_tab_lessons),
                    selected = tab == AnalyticsTab.LESSONS,
                    onClick = { tab = AnalyticsTab.LESSONS },
                )
            }
        }
        if (tab == AnalyticsTab.SUBJECTS) {
            item { SubjectBarsCard(snapshot) }
            item { SubjectRowsCard(snapshot) }
        } else {
            item { LessonRowsCard(snapshot) }
            item { HeatmapCard(snapshot) }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatTile(
                    value = snapshot.perSubject.sumOf { it.gradedCount }.toString(),
                    label = stringResource(R.string.analytics_stat_week_marks),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = snapshot.commentsCount.toString(),
                    label = stringResource(R.string.analytics_stat_comments),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = (snapshot.missedBySick + snapshot.otherAbsences).toString(),
                    label = stringResource(R.string.analytics_stat_absences),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AnalyticsTogglePill(text: String, selected: Boolean, onClick: () -> Unit) {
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
private fun SubjectBarsCard(snapshot: AnalyticsSnapshot) {
    val weeks = remember(snapshot) { weeklyAverages(snapshot) }
    val max = weeks.maxOrNull()?.coerceAtLeast(1f) ?: 1f
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.analytics_dynamics),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                weeks.forEachIndexed { index, value ->
                    val fraction = (value / max).coerceIn(0.08f, 1f)
                    val animated by animateFloatAsState(
                        targetValue = fraction,
                        animationSpec = tween(600),
                        label = "bar-$index",
                    )
                    val isLast = index == weeks.lastIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(104.dp)
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .background(ClaspColors.ProgressTrack),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((animated * 104f).dp.coerceAtLeast(8.dp))
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                    .background(
                                        if (isLast) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    ),
                            )
                        }
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ClaspColors.TextMuted,
                        )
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
            val week = date.get(WeekFields.of(Locale.getDefault()).weekOfYear())
            mark.filledValues().forEach { (_, v) ->
                v.value?.let { value ->
                    val max = v.max?.takeIf { it > 0.0 } ?: GradeCalculator.DEFAULT_MAX
                    marksByWeek.getOrPut(week) { mutableListOf() }.add(value / max * 100.0)
                }
            }
        }
    }
    val values = marksByWeek.toSortedMap().values.map { it.average().toFloat().coerceIn(0f, 100f) }
    val tail = values.takeLast(8)
    return if (tail.size >= 8) tail else List(8 - tail.size) { 0f } + tail
}

@Composable
private fun SubjectRowsCard(snapshot: AnalyticsSnapshot) {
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
            Text(
                text = stringResource(R.string.analytics_by_subjects),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            snapshot.perSubject.forEach { subject ->
                val percent = subject.averagePercent ?: 0.0
                val palette = gradePaletteForPercent(subject.averagePercent)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = subject.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    LinearProgressIndicator(
                        progress = { (percent / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .width(120.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = palette.content,
                        trackColor = ClaspColors.ProgressTrack,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = subject.averagePercent?.let { "${it.pretty()}%" } ?: "—",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.content,
                    )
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.analytics_by_lessons),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            snapshot.perSubject.forEach { subject ->
                val percent = subject.averagePercent
                val palette = gradePaletteForPercent(percent)
                val firstTime = subject.lessons.firstOrNull { it.timeStart != null }?.timeStart
                val label = if (firstTime != null) "${subject.name} · ${formatTime(firstTime)}" else subject.name
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = percent?.let { "${it.pretty()}%" } ?: "—",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.content,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatmapCard(snapshot: AnalyticsSnapshot) {
    val grid = remember(snapshot) { buildHeatmapGrid(snapshot) }
    val locale = Locale.getDefault()
    val weekdays = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
    )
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
            Text(
                text = stringResource(R.string.analytics_heatmap),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.analytics_heatmap_hint),
                style = MaterialTheme.typography.bodySmall,
                color = ClaspColors.TextMuted,
            )
            weekdays.forEachIndexed { rowIdx, day ->
                val shortDay = day.getDisplayName(TextStyle.SHORT, locale).replaceFirstChar { it.uppercase(locale) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = shortDay,
                        modifier = Modifier.width(28.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = ClaspColors.TextMuted,
                    )
                    repeat(6) { col ->
                        val grade = grid.getOrNull(rowIdx)?.getOrNull(col)
                        val palette = gradePalette(grade)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(max = 44.dp)
                                .height(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (grade != null) palette.container else ClaspColors.ProgressTrack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = grade?.toString() ?: "–",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (grade != null) palette.content else ClaspColors.TextMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildHeatmapGrid(snapshot: AnalyticsSnapshot): List<List<Int?>> {
    val lessonsByUuid = snapshot.perSubject.flatMap { it.lessons }.associateBy { it.scheduleUuid }
    val lessonsByDate = snapshot.perSubject.flatMap { it.lessons }
        .filter { it.date != null }
        .groupBy { it.date }
        .mapValues { (_, list) -> list.sortedBy { it.timeStart } }

    val cells = Array(5) { arrayOfNulls<MutableList<Int>>(6) }
    snapshot.perSubject.forEach { subject ->
        subject.marks.forEach { mark ->
            val lesson = lessonsByUuid[mark.scheduleUuid] ?: return@forEach
            val date = lesson.date ?: return@forEach
            val dayIdx = date.dayOfWeek.value - 1
            if (dayIdx !in 0..4) return@forEach
            val slotIdx = lessonsByDate[date]?.indexOfFirst { it.scheduleUuid == lesson.scheduleUuid }
                ?.takeIf { it in 0..5 } ?: return@forEach
            val grade = GradeCalculator.schoolGrade(
                mark.filledValues().mapNotNull { (_, v) ->
                    v.value?.let { it / (v.max?.takeIf { mx -> mx > 0.0 } ?: GradeCalculator.DEFAULT_MAX) }
                }.average().takeIf { it.isFinite() },
            ) ?: return@forEach
            val list = cells[dayIdx][slotIdx] ?: mutableListOf<Int>().also { cells[dayIdx][slotIdx] = it }
            list.add(grade)
        }
    }
    return cells.map { row ->
        row.map { list -> list?.average()?.let { kotlin.math.round(it).toInt().coerceIn(2, 5) } }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = ClaspColors.TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
