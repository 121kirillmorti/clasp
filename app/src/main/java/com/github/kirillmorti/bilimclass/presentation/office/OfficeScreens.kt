/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Табель, домашка, чаты, класс, сеансы и новости BilimClass.
 */
package com.github.kirillmorti.bilimclass.presentation.office

import kotlinx.coroutines.flow.first
import java.time.LocalDate
import com.github.kirillmorti.bilimclass.data.remote.homeworkFromLessons
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.core.designsystem.gradePalette
import com.github.kirillmorti.bilimclass.data.remote.HomeworkItem
import com.github.kirillmorti.bilimclass.data.remote.OfficeApi
import com.github.kirillmorti.bilimclass.data.remote.PersonInfo
import com.github.kirillmorti.bilimclass.data.remote.RemoteFile
import com.github.kirillmorti.bilimclass.data.remote.SessionRow
import com.github.kirillmorti.bilimclass.presentation.common.EmptyText
import com.github.kirillmorti.bilimclass.presentation.common.InfoCard
import com.github.kirillmorti.bilimclass.presentation.common.RemoteContent
import com.github.kirillmorti.bilimclass.presentation.common.rememberContainer
import kotlinx.coroutines.launch

private val ScreenPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)

internal fun openExternal(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
}

@Composable
private fun ScreenList(content: LazyListScope.() -> Unit) = LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = ScreenPadding,
    verticalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
)

@Composable
private fun Muted(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Heading(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleLarge,
    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
)

@Composable
private fun ScoreChip(score: String?, label: String? = null) {
    // Итоговые оценки бывают и словами («зачёт»), поэтому цвет — только для цифр 2–5.
    val palette = gradePalette(score?.toIntOrNull())
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .height(40.dp)
                .widthIn(min = 40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.container)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(score ?: "—", style = MaterialTheme.typography.titleMedium, color = palette.content, maxLines = 1)
        }
        label?.let { Muted(it) }
    }
}

private const val YEAR_TAB = 0

@Composable
fun GradesReportScreen(onOpenSite: () -> Unit, modifier: Modifier = Modifier) {
    val office: OfficeApi = rememberContainer().office
    RemoteContent("periods", { office.periods() }, onOpenSite, modifier) { periods ->
        val numbers = periods.map { it.number }.ifEmpty { listOf(1, 2, 3, 4) }
        var tab by remember { mutableStateOf(periods.firstOrNull { it.current }?.number ?: YEAR_TAB) }
        Column {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                numbers.forEach { number ->
                    ExpressiveCapsule(stringResource(R.string.grades_quarter, number), tab == number, { tab = number })
                }
                ExpressiveCapsule(stringResource(R.string.grades_year), tab == YEAR_TAB, { tab = YEAR_TAB })
            }
            if (tab == YEAR_TAB) YearReport(office, onOpenSite) else QuarterReport(office, tab, onOpenSite)
        }
    }
}

@Composable
private fun QuarterReport(office: OfficeApi, number: Int, onOpenSite: () -> Unit) {
    RemoteContent(number, { office.quarter(number) }, onOpenSite) { subjects ->
        ScreenList {
            if (subjects.isEmpty()) item { EmptyText(stringResource(R.string.grades_empty)) }
            items(subjects) { subject ->
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(subject.subject, style = MaterialTheme.typography.titleMedium)
                            Muted(stringResource(R.string.grades_lessons, subject.lessons, subject.summative))
                        }
                        ScoreChip(subject.score)
                    }
                }
            }
        }
    }
}

@Composable
private fun YearReport(office: OfficeApi, onOpenSite: () -> Unit) {
    RemoteContent("year", { office.year() }, onOpenSite) { rows ->
        ScreenList {
            if (rows.isEmpty()) item { EmptyText(stringResource(R.string.grades_empty)) }
            items(rows) { row ->
                InfoCard {
                    Text(row.subject, style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.quarters.forEachIndexed { index, score -> ScoreChip(score, "${index + 1}") }
                        ScoreChip(row.year, stringResource(R.string.grades_year))
                        row.exam?.let { ScoreChip(it, stringResource(R.string.grades_exam)) }
                        row.final?.let { ScoreChip(it, stringResource(R.string.grades_final)) }
                    }
                    if (row.missed > 0) {
                        Muted(stringResource(R.string.grades_missed, row.missed, row.missedSick, row.missedNoReason))
                    }
                }
            }
        }
    }
}

@Composable
fun HomeworkListScreen(onOpenSite: () -> Unit, modifier: Modifier = Modifier) {
    val container = rememberContainer()
    val office = container.office
    // У части школ раздел домашки на сервере пуст, хотя задания записаны прямо в уроках.
    val load = suspend {
        office.homework().ifEmpty { homeworkFromLessons(container.repository.observeLessons().first(), LocalDate.now()) }
    }
    RemoteContent("homework", load, onOpenSite, modifier) { months ->
        ScreenList {
            if (months.isEmpty()) item { EmptyText(stringResource(R.string.homework_empty)) }
            months.forEach { month ->
                item { Heading(month.title) }
                items(month.items) { HomeworkCard(it, office) }
            }
        }
    }
}

@Composable
private fun HomeworkCard(item: HomeworkItem, office: OfficeApi) {
    InfoCard {
        Text(item.subject, style = MaterialTheme.typography.titleMedium)
        item.date?.let { Muted(it) }
        Text(
            item.body.ifBlank { stringResource(R.string.homework_no_text) },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (item.hasFiles && item.uuid != null) HomeworkFiles(item.uuid, office)
    }
}

/** Ссылки на файлы живут недолго, поэтому запрашиваем их только по нажатию. */
@Composable
private fun HomeworkFiles(uuid: String, office: OfficeApi) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember(uuid) { mutableStateOf<List<RemoteFile>?>(null) }
    var failed by remember(uuid) { mutableStateOf(false) }
    val loaded = files
    when {
        loaded == null -> TextButton(onClick = {
            scope.launch {
                failed = false
                runCatching { office.homeworkFiles(uuid) }.onSuccess { files = it }.onFailure { failed = true }
            }
        }) { Text(stringResource(if (failed) R.string.remote_retry else R.string.homework_files)) }
        loaded.isEmpty() -> Muted(stringResource(R.string.homework_files_empty))
        else -> loaded.forEach { file ->
            TextButton(onClick = { openExternal(context, file.url) }) { Text(file.name) }
        }
    }
}

@Composable
fun ChatsScreen(onOpenSite: () -> Unit, modifier: Modifier = Modifier) {
    val office = rememberContainer().office
    RemoteContent("chats", { office.chats() }, onOpenSite, modifier) { info ->
        ScreenList {
            if (info.chats.isEmpty()) item { EmptyText(stringResource(R.string.chats_empty)) }
            items(info.chats) { chat ->
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(chat.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (chat.unread > 0) Badge { Text("${chat.unread}") }
                    }
                    chat.lastText?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 3) }
                    chat.lastAt?.let { Muted(it) }
                }
            }
            item {
                Button(onClick = onOpenSite, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.chats_reply))
                }
            }
            if (info.contacts.isNotEmpty()) {
                item { Heading(stringResource(R.string.chats_contacts)) }
                item { InfoCard { info.contacts.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) } } }
            }
        }
    }
}

@Composable
fun SchoolScreen(onOpenSite: () -> Unit, modifier: Modifier = Modifier) {
    val office = rememberContainer().office
    RemoteContent("school", { office.school() }, onOpenSite, modifier) { info ->
        val sections = listOf(
            R.string.school_groups to info.groups.map { PersonInfo(it, null) },
            R.string.school_parents to info.parents,
            R.string.school_children to info.children,
        ).filter { it.second.isNotEmpty() }
        ScreenList {
            if (sections.isEmpty()) item { EmptyText(stringResource(R.string.school_empty)) }
            sections.forEach { (title, people) ->
                item { Heading(stringResource(title)) }
                item {
                    InfoCard {
                        people.forEach { person ->
                            Text(person.name, style = MaterialTheme.typography.bodyLarge)
                            person.detail?.let { Muted(it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SessionsScreen(onOpenSite: () -> Unit, modifier: Modifier = Modifier) {
    val office = rememberContainer().office
    RemoteContent("sessions", { office.sessions() }, onOpenSite, modifier) { info ->
        ScreenList {
            if (info.needPasswordChange) {
                item {
                    InfoCard {
                        Text(stringResource(R.string.sessions_password), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onOpenSite) { Text(stringResource(R.string.remote_open_site)) }
                    }
                }
            }
            item { Heading(stringResource(R.string.sessions_active)) }
            items(info.active) { SessionCard(it) }
            if (info.ended.isNotEmpty()) {
                item { Heading(stringResource(R.string.sessions_ended)) }
                items(info.ended) { SessionCard(it) }
            }
        }
    }
}

@Composable
private fun SessionCard(row: SessionRow) {
    InfoCard {
        if (row.device.any { it.isLetterOrDigit() }) Text(row.device, style = MaterialTheme.typography.titleMedium)
        if (row.current) {
            Text(
                stringResource(R.string.sessions_current),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Muted(listOfNotNull(row.browser, row.ip).joinToString(" · "))
        Muted(listOfNotNull(row.opened, row.closed).joinToString(" → "))
    }
}

@Composable
fun NewsScreen(onOpenSite: () -> Unit, modifier: Modifier = Modifier) {
    val office = rememberContainer().office
    val context = LocalContext.current
    RemoteContent("news", { office.news() }, onOpenSite, modifier) { news ->
        ScreenList {
            if (news.isEmpty()) item { EmptyText(stringResource(R.string.news_empty)) }
            items(news) { item ->
                InfoCard(
                    Modifier.clip(MaterialTheme.shapes.extraLarge)
                        .clickable(enabled = item.link != null) { item.link?.let { openExternal(context, it) } },
                ) {
                    item.preview?.let {
                        AsyncImage(
                            model = it,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp)),
                        )
                    }
                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                    Muted(listOfNotNull(item.date, item.source).joinToString(" · "))
                }
            }
        }
    }
}
