/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Diary + interactive grade calculator + virtual grades. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.diary

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes
import com.github.kirillmorti.bilimclass.core.designsystem.ScoreMedallion
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.StatPill
import com.github.kirillmorti.bilimclass.core.designsystem.appShape
import com.github.kirillmorti.bilimclass.core.util.formatDate
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.core.util.safePercent
import com.github.kirillmorti.bilimclass.domain.model.Attendance
import com.github.kirillmorti.bilimclass.domain.model.DiarySubject
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.model.Mark
import com.github.kirillmorti.bilimclass.domain.model.MarkKind
import com.github.kirillmorti.bilimclass.domain.model.MarkValue
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveDiaryUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SyncUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class VirtualMark(val id: Long, val kind: MarkKind, val value: Double, val max: Double)

data class DiaryUiState(
    val subjects: List<DiarySubject> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val expandedId: String? = null,
    val targetPercent: Double = 85.0,
    val futureKind: MarkKind = MarkKind.REGULAR,
    val futureMax: Double = 5.0,
    val virtual: List<VirtualMark> = emptyList(),
)

sealed interface DiaryEvent {
    data object Refresh : DiaryEvent
    data class Expand(val subjectId: String) : DiaryEvent
    data class TargetChanged(val value: Double) : DiaryEvent
    data class KindChanged(val kind: MarkKind) : DiaryEvent
    data class MaxChanged(val value: Double) : DiaryEvent
    data class VirtualAdded(val ratio: Double) : DiaryEvent
    data class VirtualRemoved(val id: Long) : DiaryEvent
    data object ErrorDismissed : DiaryEvent
}

class DiaryViewModel(
    private val observeDiary: ObserveDiaryUseCase,
    private val syncUseCase: SyncUseCase,
) : ViewModel() {
    private val _ui = MutableStateFlow(DiaryUiState())
    val ui: StateFlow<DiaryUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            observeDiary().collect { subjects ->
                _ui.update { it.copy(subjects = subjects, loading = false) }
            }
        }
        refresh()
    }

    fun onEvent(event: DiaryEvent) {
        when (event) {
            DiaryEvent.Refresh -> refresh()
            is DiaryEvent.Expand -> _ui.update {
                it.copy(expandedId = if (it.expandedId == event.subjectId) null else event.subjectId)
            }
            is DiaryEvent.TargetChanged -> _ui.update { it.copy(targetPercent = event.value) }
            is DiaryEvent.KindChanged -> _ui.update { it.copy(futureKind = event.kind) }
            is DiaryEvent.MaxChanged -> _ui.update { it.copy(futureMax = event.value) }
            is DiaryEvent.VirtualAdded -> _ui.update { state ->
                val max = state.futureMax
                state.copy(
                    virtual = state.virtual + VirtualMark(
                        id = System.currentTimeMillis() + state.virtual.size,
                        kind = state.futureKind,
                        value = GradeCalculator.rawForRatio(event.ratio, max),
                        max = max,
                    ),
                )
            }
            is DiaryEvent.VirtualRemoved -> _ui.update { it.copy(virtual = it.virtual.filter { m -> m.id != event.id }) }
            DiaryEvent.ErrorDismissed -> _ui.update { it.copy(error = null) }
        }
    }

    private fun refresh() {
        viewModelScope.launch {
            _ui.update { it.copy(refreshing = true) }
            syncUseCase()
                .onFailure { _ui.update { state -> state.copy(error = state.error ?: it.message) } }
            _ui.update { it.copy(refreshing = false) }
        }
    }
}

@Composable
fun DiaryScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    val vm: DiaryViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionTitle(
                "Мои предметы",
                "По формуле BilimClass: ФО 25%, СОР 25%, СОЧ 50%. Раскройте предмет, чтобы увидеть, сколько баллов осталось до следующей оценки.",
            )
            if (state.refreshing) CircularProgressIndicator(Modifier.height(24.dp))
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }

        if (state.loading && state.subjects.isEmpty()) {
            item { CircularProgressIndicator() }
        }

        items(state.subjects, key = { it.subjectId }) { subject ->
            SubjectCard(
                subject = subject,
                state = state,
                expanded = state.expandedId == subject.subjectId,
                onExpand = { vm.onEvent(DiaryEvent.Expand(subject.subjectId)) },
                onEvent = vm::onEvent,
            )
        }
    }
}

@Composable
private fun SubjectCard(
    subject: DiarySubject,
    state: DiaryUiState,
    expanded: Boolean,
    onExpand: () -> Unit,
    onEvent: (DiaryEvent) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val baseState = GradeCalculator.stateOf(subject.marks.flatMap { it.filledValues() })
    val virtualState = GradeCalculator.withVirtualGrades(
        baseState,
        state.virtual.map { it.kind to MarkValue(value = it.value, max = it.max) },
    )
    // Ползунок пользователя работает в процентах; в калькуляторе это та же цель / 20.
    val plan = GradeCalculator.plan(baseState, state.targetPercent / 20.0, state.futureKind, state.futureMax)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onExpand()
            },
        shape = appShape(ExpressiveShapes.Squircle),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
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
                    Text(
                        subject.name,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${subject.gradedCount} оценок · ${subject.averagePercent?.pretty() ?: "—"}% выполнения",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (expanded) {
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatPill("оценок", subject.gradedCount.toString())
                    GradeCalculator.schoolGrade(virtualState.ratio)?.let { StatPill("шкала", it.toString()) }
                    virtualState.percent?.let { StatPill("с виртуальными", "${it.toInt()}%") }
                }

                Spacer(Modifier.height(12.dp))
                Text("Таблица оценок", style = MaterialTheme.typography.titleLarge)
                MarksTable(subject.marks, subject.lessons)

                Spacer(Modifier.height(12.dp))
                Text("Калькулятор поднятия среднего", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Цель: ${state.targetPercent.pretty()}% · ${state.futureKind.name} · максимум ${state.futureMax.pretty()}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = state.targetPercent.toFloat(),
                    onValueChange = { onEvent(DiaryEvent.TargetChanged(it.toDouble())) },
                    valueRange = 40.0f..100.0f,
                    steps = 60,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(MarkKind.REGULAR, MarkKind.SOR, MarkKind.SOCH, MarkKind.PO).forEach { kind ->
                        ExpressiveCapsule(kind.name, state.futureKind == kind, { onEvent(DiaryEvent.KindChanged(kind)) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Максимальный балл будущей оценки: ${state.futureMax.pretty()}")
                Slider(
                    value = state.futureMax.toFloat(),
                    onValueChange = { onEvent(DiaryEvent.MaxChanged(it.toDouble())) },
                    valueRange = 5.0f..15.0f,
                    steps = 20,
                )
                Text(
                    plan.summary,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                plan.bestCombinations.take(3).forEach { combo ->
                    Text(
                        "• ${combo.fives}×5 + ${combo.fours}×4 → ${combo.resultingPercent.pretty()}%",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text("Виртуальные оценки", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Button(
                        { onEvent(DiaryEvent.VirtualAdded(GradeCalculator.FIVE_RATIO)) },
                        shape = RoundedCornerShape(50),
                    ) { Text("+5") }
                    androidx.compose.material3.Button(
                        { onEvent(DiaryEvent.VirtualAdded(GradeCalculator.FOUR_RATIO)) },
                        shape = RoundedCornerShape(50),
                    ) { Text("+4") }
                }
                state.virtual.forEach { virtual ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${virtual.kind.name}: " +
                                "${(virtual.value / virtual.max * 100.0).pretty()}% " +
                                "(${virtual.value.pretty()}/${virtual.max.pretty()})",
                        )
                        IconButton({ onEvent(DiaryEvent.VirtualRemoved(virtual.id)) }) {
                            Icon(Icons.Rounded.Delete, "Удалить виртуальную оценку")
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                NextGradeSection(subject.marks.flatMap { it.filledValues() })
            }
        }
    }
}

/**
 * Компактная таблица оценок по урокам: дата, тип, балл, процент, комментарий.
 * Раньше каждая оценка была отдельной строкой-карточкой и занимала много места.
 */
@Composable
private fun MarksTable(marks: List<Mark>, lessons: List<Lesson>) {
    if (marks.isEmpty()) {
        Text(
            "Оценок пока нет.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val lessonsByUuid = lessons.associateBy { it.scheduleUuid }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            HeaderCell("Дата", 0.16f)
            HeaderCell("Тип", 0.16f)
            HeaderCell("Балл", 0.18f)
            HeaderCell("%", 0.10f)
            HeaderCell("Комментарий", 0.40f)
        }
        marks.forEachIndexed { index, mark ->
            val values = mark.filledValues()
            val date = lessonsByUuid[mark.scheduleUuid]?.date
            val missed = mark.attendance == Attendance.MISSING_BY_SICK || mark.attendance == Attendance.ABSENT
            val comment = mark.effectiveComment()
                ?: if (missed) "Пропуск" else null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (index % 2 == 0) MaterialTheme.colorScheme.surfaceContainerHigh
                        else MaterialTheme.colorScheme.surfaceContainer,
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BodyCell(formatDate(date), 0.16f)
                BodyCell(values.joinToString(" · ") { it.first.name }.ifBlank { "—" }, 0.16f)
                BodyCell(
                    values.joinToString(" · ") { (_, value) ->
                        "${value.value.pretty()}/${value.max.pretty()}"
                    }.ifBlank { "—" },
                    0.18f,
                )
                BodyCell(
                    values.mapNotNull { (_, value) -> value.value.safePercent(value.max) }
                        .joinToString(" · ") { "${it.toInt()}%" }
                        .ifBlank { "—" },
                    0.10f,
                )
                BodyCell(
                    comment ?: "—",
                    0.40f,
                    color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun RowScope.HeaderCell(text: String, weight: Float) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun RowScope.BodyCell(
    text: String,
    weight: Float,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        style = MaterialTheme.typography.bodySmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Нижний блок предмета: официальная шкала и счётчик до следующей оценки. */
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
            Text(
                "Официальная шкала BilimClass: 40% → 3, 65% → 4, 85% → 5.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))

            val percent = info.currentPercent
            if (percent == null) {
                Text(
                    "Оценок пока нет — поставьте хотя бы одну, и здесь появится счётчик.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    "${percent.pretty()}% · оценка ${info.currentGrade ?: "—"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))

                if (info.maxReached) {
                    Text(
                        "Пятёрка уже достигнута — выше оценки быть не может.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Text(
                        "До оценки ${info.nextGrade} осталось ${info.pointsLeft.pretty()} п.п. " +
                            "(нужно ${info.nextThreshold.pretty()}%).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    if (info.tensNeeded == null && info.ninesNeeded == null) {
                        Text(
                            "Одними оценками за урок до ${info.nextThreshold.pretty()}% не дотянуться — " +
                                "нужна новая СОР или СОЧ.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatPill("10-ки", info.tensNeeded?.toString() ?: "—")
                            StatPill("9-ки", info.ninesNeeded?.toString() ?: "—")
                        }
                        val tens = info.tensNeeded
                        val nines = info.ninesNeeded
                        if (tens != null && info.afterTenPercent != null) {
                            Text(
                                "$tens × 10 → ${info.afterTenPercent.pretty()}%",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (nines != null && info.afterNinePercent != null) {
                            Text(
                                "$nines × 9 → ${info.afterNinePercent.pretty()}%",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { (percent / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(50)),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    listOf("2", "3 · 40%", "4 · 65%", "5 · 85%").forEach { label ->
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
