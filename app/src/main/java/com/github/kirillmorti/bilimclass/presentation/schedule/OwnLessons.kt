/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Своё расписание: карточка урока, редактор и список еженедельных записей.
 */
package com.github.kirillmorti.bilimclass.presentation.schedule

import com.github.kirillmorti.bilimclass.presentation.common.TimeDialog
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.util.formatDate
import com.github.kirillmorti.bilimclass.core.util.formatTime
import com.github.kirillmorti.bilimclass.domain.model.CustomLesson
import com.github.kirillmorti.bilimclass.domain.model.CustomScheduleMode
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.usecase.customId
import com.github.kirillmorti.bilimclass.presentation.common.EmptyText
import com.github.kirillmorti.bilimclass.presentation.common.InfoCard
import com.github.kirillmorti.bilimclass.presentation.common.rememberContainer
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

private const val OFFICIAL_PACKAGE = "com.bilimland.bilimclass"

/** Что открыть в редакторе: новая запись на [date] или существующая [lesson]. */
data class LessonDraft(val date: LocalDate, val lesson: CustomLesson? = null)

private fun DayOfWeek.label(style: TextStyle): String =
    getDisplayName(style, Locale.getDefault()).replaceFirstChar { it.uppercase(Locale.getDefault()) }

@Composable
private fun Fact(title: String, value: String?) {
    if (value.isNullOrBlank()) return
    Column {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LessonSheet(lesson: Lesson, grade: Int?, onEdit: (LessonDraft) -> Unit, onDismiss: () -> Unit) {
    val custom by rememberContainer().repository.observeCustomLessons().collectAsState(emptyList())
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text(lesson.title, style = MaterialTheme.typography.headlineSmall)
                Text(
                    listOfNotNull(
                        lesson.date?.let { formatDate(it) },
                        "${formatTime(lesson.timeStart)} – ${formatTime(lesson.timeEnd)}",
                        stringResource(R.string.lesson_mine).takeIf { lesson.custom },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Fact(stringResource(R.string.lesson_your_grade), grade?.toString())
            Fact(stringResource(R.string.lesson_theme), lesson.theme)
            Fact(stringResource(R.string.lesson_homework), lesson.homework)
            Fact(stringResource(R.string.lesson_teacher), lesson.teacher)
            Fact(stringResource(R.string.lesson_cabinet), lesson.cabinet)
            val own = lesson.customId()?.let { id -> custom.firstOrNull { it.id == id } }
            val context = LocalContext.current
            // Сервер закрыл сравнение оценок для сторонних приложений, поэтому ведём туда, где оно есть.
            val official = remember { context.packageManager.getLaunchIntentForPackage(OFFICIAL_PACKAGE) }
            if (!lesson.custom && official != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { context.startActivity(official) }) {
                        Text(stringResource(R.string.rating_official))
                    }
                    Text(
                        stringResource(R.string.rating_official_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (own != null) {
                Button(onClick = { onEdit(LessonDraft(lesson.date ?: LocalDate.now(), own)) }) {
                    Text(stringResource(R.string.lesson_edit))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LessonEditor(draft: LessonDraft, onDismiss: () -> Unit) {
    val repository = rememberContainer().repository
    val scope = rememberCoroutineScope()
    val old = draft.lesson
    val onceDate = old?.date ?: draft.date
    var title by remember { mutableStateOf(old?.title.orEmpty()) }
    var weekly by remember { mutableStateOf(old == null || old.date == null) }
    var day by remember { mutableStateOf(old?.day ?: draft.date.dayOfWeek) }
    var start by remember { mutableStateOf(old?.timeStart ?: LocalTime.of(8, 0)) }
    var end by remember { mutableStateOf(old?.timeEnd ?: LocalTime.of(8, 40)) }
    var cabinet by remember { mutableStateOf(old?.cabinet.orEmpty()) }
    var teacher by remember { mutableStateOf(old?.teacher.orEmpty()) }
    var note by remember { mutableStateOf(old?.note.orEmpty()) }
    val timeOk = end.isAfter(start)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (old == null) R.string.lesson_add else R.string.lesson_edit),
                style = MaterialTheme.typography.headlineSmall,
            )
            Field(R.string.lesson_name, title) { title = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpressiveCapsule(stringResource(R.string.lesson_weekly), weekly, { weekly = true })
                ExpressiveCapsule(stringResource(R.string.lesson_once, formatDate(onceDate)), !weekly, { weekly = false })
            }
            if (weekly) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DayOfWeek.entries.forEach { ExpressiveCapsule(it.label(TextStyle.SHORT), day == it, { day = it }) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeButton(R.string.lesson_start, start) { picked ->
                    // Сдвигаем и конец, чтобы сохранить длину урока.
                    val length = java.time.Duration.between(start, end).takeIf { !it.isNegative } ?: java.time.Duration.ofMinutes(40)
                    start = picked
                    end = picked.plus(length)
                }
                TimeButton(R.string.lesson_end, end) { end = it }
            }
            if (!timeOk) {
                Text(
                    stringResource(R.string.lesson_bad_time),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Field(R.string.lesson_cabinet, cabinet) { cabinet = it }
            Field(R.string.lesson_teacher, teacher) { teacher = it }
            Field(R.string.lesson_note, note, singleLine = false) { note = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = title.isNotBlank() && timeOk,
                    onClick = {
                        val lesson = CustomLesson(
                            id = old?.id ?: UUID.randomUUID().toString(),
                            title = title.trim(),
                            day = if (weekly) day else onceDate.dayOfWeek,
                            timeStart = start,
                            timeEnd = end,
                            date = onceDate.takeUnless { weekly },
                            cabinet = cabinet.trim().ifEmpty { null },
                            teacher = teacher.trim().ifEmpty { null },
                            note = note.trim().ifEmpty { null },
                        )
                        scope.launch {
                            repository.saveCustomLesson(lesson)
                            onDismiss()
                        }
                    },
                ) { Text(stringResource(R.string.home_save)) }
                if (old != null) {
                    TextButton(onClick = {
                        scope.launch {
                            repository.deleteCustomLesson(old.id)
                            onDismiss()
                        }
                    }) { Text(stringResource(R.string.lesson_delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun Field(label: Int, value: String, singleLine: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = singleLine,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TimeButton(label: Int, value: LocalTime, onPicked: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }) { Text("${stringResource(label)}: ${formatTime(value)}") }
    if (open) {
        TimeDialog(
            title = stringResource(label),
            initial = value,
            onPicked = {
                open = false
                onPicked(it)
            },
            onDismiss = { open = false },
        )
    }
}

@Composable
fun TimetableScreen(modifier: Modifier = Modifier) {
    val repository = rememberContainer().repository
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lessons by remember { repository.observeCustomLessons() }.collectAsState(emptyList())
    val mode by repository.customScheduleMode().collectAsState()
    var editing by remember { mutableStateOf<LessonDraft?>(null) }
    var askCopy by remember { mutableStateOf(false) }

    fun copyWeek() {
        scope.launch {
            val count = repository.copyWeekToCustom(LocalDate.now().with(DayOfWeek.MONDAY))
            val text = if (count > 0) {
                context.getString(R.string.timetable_copied, count)
            } else {
                context.getString(R.string.timetable_copy_none)
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }

    editing?.let { LessonEditor(it, onDismiss = { editing = null }) }
    if (askCopy) {
        AlertDialog(
            onDismissRequest = { askCopy = false },
            title = { Text(stringResource(R.string.timetable_copy)) },
            text = { Text(stringResource(R.string.timetable_copy_ask)) },
            confirmButton = {
                TextButton(onClick = {
                    askCopy = false
                    copyWeek()
                }) { Text(stringResource(R.string.timetable_copy)) }
            },
            dismissButton = { TextButton(onClick = { askCopy = false }) { Text(stringResource(R.string.home_cancel)) } },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                stringResource(R.string.timetable_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            InfoCard {
                Text(stringResource(R.string.timetable_mode), style = MaterialTheme.typography.titleMedium)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        CustomScheduleMode.WHEN_EMPTY to R.string.timetable_mode_empty,
                        CustomScheduleMode.ALWAYS to R.string.timetable_mode_always,
                        CustomScheduleMode.OFF to R.string.timetable_mode_off,
                    ).forEach { (value, label) ->
                        ExpressiveCapsule(stringResource(label), mode == value, { repository.setCustomScheduleMode(value) })
                    }
                }
                Text(
                    stringResource(R.string.timetable_mode_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { editing = LessonDraft(LocalDate.now()) }) { Text(stringResource(R.string.lesson_add)) }
                TextButton(onClick = { if (lessons.any { it.date == null }) askCopy = true else copyWeek() }) {
                    Text(stringResource(R.string.timetable_copy))
                }
            }
        }
        if (lessons.isEmpty()) item { EmptyText(stringResource(R.string.timetable_empty)) }
        val (once, weekly) = lessons.partition { it.date != null }
        weekly.groupBy { it.day }.toSortedMap().forEach { (day, items) ->
            item(key = "d:$day") {
                Text(day.label(TextStyle.FULL_STANDALONE), style = MaterialTheme.typography.titleLarge)
            }
            items(items.sortedBy { it.timeStart }, key = { it.id }) { lesson ->
                OwnLessonRow(lesson) { editing = LessonDraft(LocalDate.now(), lesson) }
            }
        }
        if (once.isNotEmpty()) {
            item(key = "once") { Text(stringResource(R.string.timetable_once), style = MaterialTheme.typography.titleLarge) }
            items(once.sortedBy { it.date }, key = { it.id }) { lesson ->
                OwnLessonRow(lesson) { editing = LessonDraft(lesson.date ?: LocalDate.now(), lesson) }
            }
        }
    }
}

@Composable
private fun OwnLessonRow(lesson: CustomLesson, onClick: () -> Unit) {
    InfoCard(Modifier.clip(MaterialTheme.shapes.extraLarge).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text(formatTime(lesson.timeStart), style = MaterialTheme.typography.titleMedium)
                Text(
                    formatTime(lesson.timeEnd),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(lesson.title, style = MaterialTheme.typography.titleMedium)
                val details = listOfNotNull(lesson.date?.let { formatDate(it) }, lesson.cabinet, lesson.teacher)
                if (details.isNotEmpty()) {
                    Text(
                        details.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
