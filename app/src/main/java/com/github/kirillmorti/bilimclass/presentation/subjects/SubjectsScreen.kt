/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Subjects list in the style of the Figma redesign. Official APK untouched.
 */
package com.github.kirillmorti.bilimclass.presentation.subjects

import androidx.compose.animation.animateColorAsState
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
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.domain.model.DiarySubject
import com.github.kirillmorti.bilimclass.presentation.diary.DiaryViewModel
import com.github.kirillmorti.bilimclass.domain.model.MarkValue
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator

@Composable
fun SubjectsScreen(
    factory: ViewModelProvider.Factory,
    onSubjectClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: DiaryViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()

    var filter by remember { mutableStateOf("Все") }

    val filtered = when (filter) {
        "Сильные" -> state.subjects.filter { GradeCalculator.gradeFromPercent(it.averagePercent) == 5 }
        "Зона роста" -> state.subjects.filter { subject ->
            GradeCalculator.gradeFromPercent(subject.averagePercent)?.let { it < 4 } == true
        }
        else -> state.subjects
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionTitle("Предметы", "Текущий период · ${state.subjects.size} предметов")
            if (state.refreshing) CircularProgressIndicator(Modifier.height(24.dp))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Все", "Сильные", "Зона роста").forEach { name ->
                    ExpressiveCapsule(name, filter == name, { filter = name })
                }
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
    val grade = GradeCalculator.gradeFromPercent(percent)
    val deltaColor = when (grade) {
        5 -> MaterialTheme.colorScheme.tertiary
        4 -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(subject.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val lastMark = subject.marks.lastOrNull()?.filledValues()?.lastOrNull()?.second?.value
                Text(
                    "${subject.gradedCount} оценок · последняя ${lastMark?.pretty() ?: "—"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { ((percent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    color = deltaColor,
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    percent?.pretty()?.let { "$it%" } ?: "—",
                    style = MaterialTheme.typography.headlineSmall,
                    color = deltaColor,
                    fontWeight = FontWeight.Bold,
                )
                grade?.let {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (it >= 5) MaterialTheme.colorScheme.tertiaryContainer
                                else if (it >= 4) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.errorContainer
                            )
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    ) {
                        Text(it.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    subjectDelta(subject),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun subjectDelta(subject: DiarySubject): String {
    val marks = subject.marks.flatMap { it.filledValues() }
    if (marks.size < 2) return "→0,00"
    val half = marks.size / 2
    fun avg(list: List<Pair<com.github.kirillmorti.bilimclass.domain.model.MarkKind, MarkValue>>): Double {
        val vals = list.mapNotNull { (_, v) ->
            v.value?.let { it / (v.max?.takeIf { mx -> mx > 0.0 } ?: 5.0) }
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
    return "$arrow${"%.2f".format(kotlin.math.abs(diff)).replace('.', ',')}"
}