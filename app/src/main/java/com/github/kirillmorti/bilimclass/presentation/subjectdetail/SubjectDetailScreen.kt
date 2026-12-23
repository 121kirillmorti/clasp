/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Subject detail matching Clasp Figma specification. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.subjectdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes
import com.github.kirillmorti.bilimclass.core.designsystem.appShape
import com.github.kirillmorti.bilimclass.core.designsystem.gradePalette
import com.github.kirillmorti.bilimclass.core.designsystem.gradePaletteForPercent
import com.github.kirillmorti.bilimclass.core.util.formatDate
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.core.util.safePercent
import com.github.kirillmorti.bilimclass.domain.model.Attendance
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.model.Mark
import com.github.kirillmorti.bilimclass.domain.model.MarkKind
import com.github.kirillmorti.bilimclass.domain.model.MarkValue
import com.github.kirillmorti.bilimclass.domain.usecase.GradeCalculator
import com.github.kirillmorti.bilimclass.presentation.diary.DiaryEvent
import com.github.kirillmorti.bilimclass.presentation.diary.DiaryViewModel
import java.util.Locale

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

    var weighted by remember { mutableStateOf(true) }
    var sandboxWeight by remember { mutableStateOf(1) }

    if (subject == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val rawMarks = subject.marks.flatMap { it.filledValues() }
    val normalizedMarks = if (weighted) {
        rawMarks
    } else {
        rawMarks.map { (_, v) -> MarkKind.REGULAR to v }
    }
    val baseState = GradeCalculator.stateOf(normalizedMarks)
    val virtualPairs = state.virtual.map {
        (if (weighted) it.kind else MarkKind.REGULAR) to MarkValue(value = it.value, max = it.max)
    }
    val virtualState = GradeCalculator.withVirtualGrades(baseState, virtualPairs)
    val forecastPercent = if (state.virtual.isEmpty() && weighted) {
        subject.averagePercent ?: virtualState.percent
    } else {
        virtualState.percent
    }
    val forecastFive = forecastPercent?.div(20.0)
    val baseFive = if (weighted) subject.averageFive ?: baseState.five else baseState.five
    val baseGrade = GradeCalculator.gradeFromPercent(if (weighted) subject.averagePercent else baseState.percent)
    val forecastGrade = GradeCalculator.gradeFromPercent(forecastPercent)
    val forecastPalette = gradePaletteForPercent(forecastPercent)
    val nextInfo = GradeCalculator.nextGradeInfo(normalizedMarks + virtualPairs)
    val plan = GradeCalculator.plan(virtualState, state.targetPercent / 20.0, state.futureKind, state.futureMax)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.subject_detail_back),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = subject.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.subject_detail_thresholds),
                        style = MaterialTheme.typography.bodySmall,
                        color = ClaspColors.TextMuted,
                    )
                }
                if (state.virtual.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            state.virtual.forEach { vm.onEvent(DiaryEvent.VirtualRemoved(it.id)) }
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.subject_detail_clear_virtual),
                            tint = ClaspColors.TextMuted,
                        )
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.subject_detail_forecast),
                                style = MaterialTheme.typography.bodyMedium,
                                color = ClaspColors.TextMuted,
                            )
                            Text(
                                text = forecastFive?.let {
                                    String.format(Locale.getDefault(), "%.2f", it).replace('.', ',')
                                } ?: "—",
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(
                                    R.string.subject_detail_base,
                                    baseFive?.let { String.format(Locale.getDefault(), "%.2f", it).replace('.', ',') } ?: "—",
                                    baseGrade?.toString() ?: "—",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = ClaspColors.TextMuted,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(appShape(ExpressiveShapes.SoftBurst, 24.dp))
                                .background(forecastPalette.container)
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = forecastGrade?.toString() ?: "—",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = forecastPalette.content,
                                )
                                Text(
                                    text = stringResource(R.string.subject_detail_total_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = forecastPalette.content,
                                )
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { ((forecastPercent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = forecastPalette.content,
                        trackColor = ClaspColors.ProgressTrack,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        listOf("2.0", "3: 40%", "4: 65%", "5: 85%", "5.0").forEach { threshold ->
                            Text(
                                text = threshold,
                                style = MaterialTheme.typography.labelSmall,
                                color = ClaspColors.TextMuted,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailTogglePill(
                            text = stringResource(R.string.subject_detail_weighted),
                            selected = weighted,
                            onClick = { weighted = true },
                        )
                        DetailTogglePill(
                            text = stringResource(R.string.subject_detail_unweighted),
                            selected = !weighted,
                            onClick = { weighted = false },
                        )
                    }
                }
            }
        }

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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.subject_detail_sandbox),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 4, 5).forEach { w ->
                            val selected = sandboxWeight == w
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .defaultMinSize(minWidth = 48.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                    .clickable {
                                        sandboxWeight = w
                                        val kind = when {
                                            w >= 3 -> MarkKind.SOCH
                                            w == 2 -> MarkKind.SOR
                                            else -> MarkKind.REGULAR
                                        }
                                        vm.onEvent(DiaryEvent.KindChanged(kind))
                                    }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "x$w",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val buttons = listOf(
                            5 to GradeCalculator.FIVE_RATIO,
                            4 to GradeCalculator.FOUR_RATIO,
                            3 to 0.6,
                            2 to 0.3,
                        )
                        buttons.forEach { (gradeNum, ratio) ->
                            val palette = gradePalette(gradeNum)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(palette.container)
                                    .clickable {
                                        repeat(if (sandboxWeight > 1 && gradeNum >= 4) 1 else 1) {
                                            vm.onEvent(DiaryEvent.VirtualAdded(ratio))
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = gradeNum.toString(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = palette.content,
                                )
                            }
                        }
                    }

                    if (state.virtual.isNotEmpty()) {
                        state.virtual.forEach { v ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${v.kind.name}: ${(v.value / v.max * 100.0).pretty()}% (${v.value.pretty()}/${v.max.pretty()})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { vm.onEvent(DiaryEvent.VirtualRemoved(v.id)) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = stringResource(R.string.books_delete),
                                        tint = ClaspColors.TextMuted,
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = plan.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.subject_detail_matrix),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(appShape(ExpressiveShapes.Squircle, 12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            val nextGrade = nextInfo.nextGrade
                            val nextThreshold = nextInfo.nextThreshold
                            if (nextGrade != null && nextThreshold != null) {
                                Text(
                                    text = stringResource(
                                        R.string.subject_detail_margin,
                                        nextGrade,
                                        nextThreshold.pretty(),
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.subject_detail_margin_hint,
                                        nextInfo.tensNeeded?.toString() ?: "—",
                                        nextInfo.ninesNeeded?.toString() ?: "—",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ClaspColors.TextMuted,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.subject_detail_five_reached),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ClaspColors.Grade5Text,
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            val allFilled = subject.marks.flatMap { it.filledValues() }
            Card(
                modifier = Modifier.fillMaxWidth(),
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
                    Text(
                        text = stringResource(R.string.subject_detail_current_marks, allFilled.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.subject_detail_marks_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = ClaspColors.TextMuted,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        allFilled.forEach { (kind, v) ->
                            val pct = v.value.safePercent(v.max)
                            val palette = gradePaletteForPercent(pct)
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.container)
                                    .padding(6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${v.value.pretty()}${if (kind != MarkKind.REGULAR) "^${kind.weight.toInt()}" else ""}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.content,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.subject_detail_marks_table),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            MarksTable(subject.marks, subject.lessons)
        }
    }
}

@Composable
private fun DetailTogglePill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .defaultMinSize(minWidth = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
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
private fun MarksTable(marks: List<Mark>, lessons: List<Lesson>) {
    if (marks.isEmpty()) {
        Text(
            text = stringResource(R.string.subject_detail_no_marks),
            style = MaterialTheme.typography.bodyMedium,
            color = ClaspColors.TextMuted,
        )
        return
    }
    val lessonsByUuid = lessons.associateBy { it.scheduleUuid }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            HeaderCell(stringResource(R.string.subject_detail_col_date), 0.16f)
            HeaderCell(stringResource(R.string.subject_detail_col_type), 0.16f)
            HeaderCell(stringResource(R.string.subject_detail_col_score), 0.18f)
            HeaderCell("%", 0.12f)
            HeaderCell(stringResource(R.string.subject_detail_col_comment), 0.38f)
        }
        marks.forEachIndexed { index, mark ->
            val values = mark.filledValues()
            val date = lessonsByUuid[mark.scheduleUuid]?.date
            val missed = mark.attendance == Attendance.MISSING_BY_SICK || mark.attendance == Attendance.ABSENT
            val comment = mark.effectiveComment() ?: if (missed) stringResource(R.string.subject_detail_missed) else null
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(
                        if (index % 2 == 0) MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.surface,
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BodyCell(formatDate(date), 0.16f)
                BodyCell(values.joinToString(" · ") { it.first.name }.ifBlank { "—" }, 0.16f)
                BodyCell(values.joinToString(" · ") { "${it.second.value.pretty()}/${it.second.max.pretty()}" }.ifBlank { "—" }, 0.18f)
                BodyCell(values.mapNotNull { it.second.value.safePercent(it.second.max) }.joinToString(" · ") { "${it.toInt()}%" }.ifBlank { "—" }, 0.12f)
                BodyCell(comment ?: "—", 0.38f, color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun RowScope.HeaderCell(text: String, weight: Float) {
    Text(
        text = text,
        modifier = Modifier.weight(weight),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = ClaspColors.TextMuted,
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
        text = text,
        modifier = Modifier.weight(weight),
        style = MaterialTheme.typography.bodySmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
