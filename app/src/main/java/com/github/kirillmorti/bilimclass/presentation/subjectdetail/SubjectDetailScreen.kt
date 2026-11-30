/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Subject detail: forecast, sandbox, outcomes matrix, marks. Official APK untouched.
 */
package com.github.kirillmorti.bilimclass.presentation.subjectdetail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes
import com.github.kirillmorti.bilimclass.core.designsystem.ScoreMedallion
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.appShape
import com.github.kirillmorti.bilimclass.core.designsystem.StatPill
import com.github.kirillmorti.bilimclass.core.designsystem.appShape
import com.github.kirillmorti.bilimclass.core.util.formatDate
import com.github.kirillmorti.bilimclass.core.util.orPlaceholder
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.core.util.safePercent
import com.github.kirillmorti.bilimclass.domain.model.Attendance
import com.github.kirillmorti.bilimclass.domain.model.DiarySubject
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.model.Mark
import com.github.kirillmorti.bilimclass.domain.model.MarkKind
import com.github.kirillmorti.bilimclass.domain.model.MarkValue
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator
import com.github.kirillmorti.bilimclass.presentation.diary.DiaryEvent
import com.github.kirillmorti.bilimclass.presentation.diary.DiaryViewModel
import kotlin.math.roundToInt

@Composable
fun SubjectDetailScreen(
    factory: ViewModelProvider.Factory,
    subjectId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: DiaryViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()
    val subject = state.subjects.firstOrNull { it.subjectId == subjectId }

    if (subject == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val baseState = GradeCalculator.stateOf(subject.marks.flatMap { it.filledValues() })
    val virtualState = GradeCalculator.withVirtualGrades(
        baseState,
        state.virtual.map { it.kind to MarkValue(value = it.value, max = it.max) },
    )
    val plan = GradeCalculator.plan(baseState, state.targetPercent / 20.0, state.futureKind, state.futureMax)
    val nextInfo = GradeCalculator.nextGradeInfo(subject.marks.flatMap { it.filledValues() })

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Назад") }
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text(subject.name, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("Школьные пороги", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScoreMedallion(
                            value = subject.averagePercent?.roundToInt()?.toDouble(),
                            max = 100.0,
                            label = "%",
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Прогноз среднего балла", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${subject.averagePercent?.pretty() ?: "—"}% · оценка ${GradeCalculator.schoolGrade(subject.averagePercent?.div(100.0)) ?: "—"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text("итог ${GradeCalculator.schoolGrade(subject.averagePercent?.div(100.0)) ?: "—"}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { ((subject.averagePercent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("2.0", "3: 40%", "4: 65%", "5: 85%", "5.0").forEach { t ->
                            Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExpressiveCapsule("Взвешенный", true, {})
                        ExpressiveCapsule("Без весов", false, {})
                    }
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Добавить оценки в песочницу", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 4, 5).forEach { w ->
                            Box(
                                Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 6.dp),
                            ) { Text("x$w", style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ vm.onEvent(DiaryEvent.VirtualAdded(GradeCalculator.FIVE_RATIO)) }, shape = RoundedCornerShape(50)) { Text("5") }
                        Button({ vm.onEvent(DiaryEvent.VirtualAdded(GradeCalculator.FOUR_RATIO)) }, shape = RoundedCornerShape(50)) { Text("4") }
                        Button({ vm.onEvent(DiaryEvent.VirtualAdded(0.6)) }, shape = RoundedCornerShape(50)) { Text("3") }
                        Button({ vm.onEvent(DiaryEvent.VirtualAdded(0.4)) }, shape = RoundedCornerShape(50)) { Text("2") }
                    }
                    state.virtual.forEach { v ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${v.kind.name}: ${(v.value / v.max * 100.0).pretty()}% (${v.value.pretty()}/${v.max.pretty()})")
                            IconButton({ vm.onEvent(DiaryEvent.VirtualRemoved(v.id)) }) { Icon(Icons.Rounded.Delete, "Удалить") }
                        }
                    }
                    Text(plan.summary, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    plan.bestCombinations.take(3).forEach { combo ->
                        Text("• ${combo.fives}×5 + ${combo.fours}×4 → ${combo.resultingPercent.pretty()}%", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Матрица исходов", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    if (nextInfo.pointsLeft != null) {
                        Text("Запас прочности для «${nextInfo.nextGrade}» (от ${nextInfo.nextThreshold?.pretty()}%)", style = MaterialTheme.typography.titleMedium)
                        Text("Можно получить с весом x1: нужно ${nextInfo.tensNeeded ?: "—"} пятёрок или ${nextInfo.ninesNeeded ?: "—"} четвёрок.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text("Пятёрка уже достигнута — выше оценки быть не может.", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Текущие оценки (${subject.gradedCount})", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        subject.marks.flatMap { it.filledValues() }.forEach { (_, v) ->
                            Box(
                                Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text("${v.value.pretty()}${v.max?.let { "^${it.toInt()}" } ?: ""}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        item {
            Text("Таблица оценок", style = MaterialTheme.typography.titleLarge)
            MarksTable(subject.marks, subject.lessons)
        }
        item {
            NextGradeSection(subject.marks.flatMap { it.filledValues() })
        }
    }
}

@Composable
private fun MarksTable(marks: List<Mark>, lessons: List<Lesson>) {
    if (marks.isEmpty()) {
        Text("Оценок пока нет.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val lessonsByUuid = lessons.associateBy { it.scheduleUuid }
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
            HeaderCell("Дата", 0.16f); HeaderCell("Тип", 0.16f); HeaderCell("Балл", 0.18f); HeaderCell("%", 0.10f); HeaderCell("Комментарий", 0.40f)
        }
        marks.forEachIndexed { index, mark ->
            val values = mark.filledValues()
            val date = lessonsByUuid[mark.scheduleUuid]?.date
            val missed = mark.attendance == Attendance.MISSING_BY_SICK || mark.attendance == Attendance.ABSENT
            val comment = mark.effectiveComment() ?: if (missed) "Пропуск" else null
            Row(
                Modifier.fillMaxWidth().background(if (index % 2 == 0) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BodyCell(formatDate(date), 0.16f)
                BodyCell(values.joinToString(" · ") { it.first.name }.ifBlank { "—" }, 0.16f)
                BodyCell(values.joinToString(" · ") { "${it.second.value.pretty()}/${it.second.max.pretty()}" }.ifBlank { "—" }, 0.18f)
                BodyCell(values.mapNotNull { it.second.value.safePercent(it.second.max) }.joinToString(" · ") { "${it.toInt()}%" }.ifBlank { "—" }, 0.10f)
                BodyCell(comment ?: "—", 0.40f, color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun RowScope.HeaderCell(text: String, weight: Float) {
    Text(text, modifier = Modifier.weight(weight), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun RowScope.BodyCell(text: String, weight: Float, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Text(text, modifier = Modifier.weight(weight), style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun NextGradeSection(values: List<Pair<MarkKind, MarkValue>>) {
    val info = GradeCalculator.nextGradeInfo(values)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = appShape(ExpressiveShapes.Squircle),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("До следующей оценки", style = MaterialTheme.typography.titleLarge)
            Text("Официальная шкала BilimClass: 40% → 3, 65% → 4, 85% → 5.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            val percent = info.currentPercent
            if (percent == null) {
                Text("Оценок пока нет — поставьте хотя бы одну, и здесь появится счётчик.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text("${percent.pretty()}% · оценка ${info.currentGrade ?: "—"}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                if (info.maxReached) {
                    Text("Пятёрка уже достигнута — выше оценки быть не может.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("До оценки ${info.nextGrade} осталось ${info.pointsLeft.pretty()} п.п. (нужно ${info.nextThreshold.pretty()}%).", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    if (info.tensNeeded == null && info.ninesNeeded == null) {
                        Text("Одними оценками за урок до ${info.nextThreshold.pretty()}% не дотянуться — нужна новая СОР или СОЧ.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatPill("10-ки", info.tensNeeded?.toString() ?: "—")
                            StatPill("9-ки", info.ninesNeeded?.toString() ?: "—")
                        }
                    }
                }
            }
        }
    }
}