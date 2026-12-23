/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Subjects list matching Clasp Figma specification. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.subjects

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ClaspColors
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.gradePaletteForPercent
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.domain.model.DiarySubject
import com.github.kirillmorti.bilimclass.domain.model.MarkKind
import com.github.kirillmorti.bilimclass.domain.model.MarkValue
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator
import com.github.kirillmorti.bilimclass.presentation.diary.DiaryViewModel
import java.util.Locale

private enum class SubjectFilter { ALL, STRONG, GROWTH }

@Composable
fun SubjectsScreen(
    factory: ViewModelProvider.Factory,
    onSubjectClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: DiaryViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()

    var filter by remember { mutableStateOf(SubjectFilter.ALL) }

    val filtered = when (filter) {
        SubjectFilter.STRONG -> state.subjects.filter { GradeCalculator.gradeFromPercent(it.averagePercent) == 5 }
        SubjectFilter.GROWTH -> state.subjects.filter { subject ->
            GradeCalculator.gradeFromPercent(subject.averagePercent)?.let { it < 4 } == true
        }
        SubjectFilter.ALL -> state.subjects
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionTitle(
                stringResource(R.string.title_subjects),
                stringResource(R.string.subjects_subtitle, state.subjects.size),
            )
            if (state.refreshing) {
                Spacer(Modifier.height(8.dp))
                CircularProgressIndicator(Modifier.height(24.dp))
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpressiveCapsule(
                    text = stringResource(R.string.subjects_filter_all),
                    selected = filter == SubjectFilter.ALL,
                    onClick = { filter = SubjectFilter.ALL },
                )
                ExpressiveCapsule(
                    text = stringResource(R.string.subjects_filter_strong),
                    selected = filter == SubjectFilter.STRONG,
                    onClick = { filter = SubjectFilter.STRONG },
                )
                ExpressiveCapsule(
                    text = stringResource(R.string.subjects_filter_growth),
                    selected = filter == SubjectFilter.GROWTH,
                    onClick = { filter = SubjectFilter.GROWTH },
                )
            }
        }
        if (state.loading && state.subjects.isEmpty()) {
            item { CircularProgressIndicator() }
        }
        items(filtered, key = { it.subjectId }) { subject ->
            SubjectListCard(subject = subject, onClick = { onSubjectClick(subject.subjectId) })
        }
    }
}

@Composable
private fun SubjectListCard(subject: DiarySubject, onClick: () -> Unit) {
    val percent = subject.averagePercent
    val palette = gradePaletteForPercent(percent)
    val teacher = subject.lessons.firstOrNull { !it.teacher.isNullOrBlank() }?.teacher
    val lastMark = subject.marks.lastOrNull()?.filledValues()?.lastOrNull()?.second?.value

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = subject.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!teacher.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = teacher,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClaspColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = percent?.pretty()?.let { "$it%" } ?: "—",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = palette.content,
                )
            }

            LinearProgressIndicator(
                progress = { ((percent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = palette.content,
                trackColor = ClaspColors.ProgressTrack,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.subjects_marks_last,
                        subject.gradedCount,
                        lastMark?.pretty() ?: "—",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ClaspColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = subjectDelta(subject),
                    style = MaterialTheme.typography.bodySmall,
                    color = ClaspColors.TextMuted,
                )
            }
        }
    }
}

private fun subjectDelta(subject: DiarySubject): String {
    val marks = subject.marks.flatMap { it.filledValues() }
    if (marks.size < 2) return "→ 0,00"
    val half = marks.size / 2
    fun avg(list: List<Pair<MarkKind, MarkValue>>): Double {
        val vals = list.mapNotNull { (_, v) ->
            v.value?.let { it / (v.max?.takeIf { mx -> mx > 0.0 } ?: GradeCalculator.DEFAULT_MAX) }
        }
        return if (vals.isEmpty()) 0.0 else vals.average() * 100.0
    }
    val first = avg(marks.take(half))
    val second = avg(marks.drop(half))
    val diff = second - first
    val arrow = when {
        diff > 0.5 -> "↑"
        diff < -0.5 -> "↓"
        else -> "→"
    }
    return "$arrow ${String.format(Locale.getDefault(), "%.2f", kotlin.math.abs(diff)).replace('.', ',')}"
}
