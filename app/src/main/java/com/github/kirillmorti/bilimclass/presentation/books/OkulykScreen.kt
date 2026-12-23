/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Каталог okulyk.kz: класс → предмет → загрузка на полку.
 */
package com.github.kirillmorti.bilimclass.presentation.books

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveCapsule
import com.github.kirillmorti.bilimclass.data.books.BookError
import com.github.kirillmorti.bilimclass.data.books.DownloadState
import com.github.kirillmorti.bilimclass.data.books.OkulykBook
import com.github.kirillmorti.bilimclass.data.local.db.AppDatabase
import com.github.kirillmorti.bilimclass.presentation.common.EmptyText
import com.github.kirillmorti.bilimclass.presentation.common.InfoCard
import com.github.kirillmorti.bilimclass.presentation.common.rememberContainer
import kotlinx.coroutines.CancellationException

private fun BookError.message(): Int = when (this) {
    BookError.NO_PDF -> R.string.okulyk_err_no_pdf
    BookError.NOT_PDF -> R.string.okulyk_err_not_pdf
    BookError.NETWORK -> R.string.okulyk_err_network
    BookError.STORAGE -> R.string.okulyk_err_storage
}

/** Номер класса из «6 В» — чтобы каталог сразу открылся на нужном. */
internal fun gradeFromClassName(className: String?): Int? =
    Regex("""\d{1,2}""").find(className.orEmpty())?.value?.toIntOrNull()?.takeIf { it in 1..11 }

@Composable
fun OkulykScreen(
    onOpenBook: (String) -> Unit,
    onOpenBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = rememberContainer()
    val context = LocalContext.current
    val shelf by remember { AppDatabase.get(context).bookDao().observeAll() }.collectAsState(emptyList())
    val downloads by container.books.downloads.collectAsState()
    val onShelf = remember(shelf) { shelf.filter { it.sourceUrl != null }.associate { it.sourceUrl to it.id } }

    var grade by rememberSaveable { mutableIntStateOf(gradeFromClassName(container.session.className()) ?: 5) }
    var query by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var books by remember { mutableStateOf<List<OkulykBook>?>(null) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(grade, attempt) {
        books = null
        failed = false
        try {
            books = container.books.catalog(grade)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }

    val languages = remember(books) {
        books.orEmpty().groupingBy { it.language }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    val groups = remember(books, query, language) {
        books.orEmpty()
            .filter { language == null || language !in languages || it.language == language }
            .filter { query.isBlank() || it.title.contains(query.trim(), true) || it.subject.contains(query.trim(), true) }
            .groupBy { it.subject }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                stringResource(R.string.okulyk_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (1..11).forEach { number ->
                    ExpressiveCapsule(
                        text = stringResource(R.string.okulyk_grade, number),
                        selected = grade == number,
                        onClick = { grade = number },
                        usePrimaryActive = true,
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.okulyk_search)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (languages.size > 1) {
            item {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExpressiveCapsule(stringResource(R.string.okulyk_all_languages), language == null, { language = null })
                    languages.forEach { name -> ExpressiveCapsule(name, language == name, { language = name }) }
                }
            }
        }
        when {
            failed -> item {
                InfoCard {
                    Text(stringResource(R.string.remote_error), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.remote_retry)) }
                }
            }
            books == null -> item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            groups.isEmpty() -> item { EmptyText(stringResource(R.string.okulyk_nothing)) }
        }
        groups.forEach { (subject, items) ->
            item(key = "s:$subject") {
                Text(subject, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
            }
            items(items, key = { it.id }) { book ->
                CatalogRow(
                    book = book,
                    state = downloads[book.pageUrl],
                    shelfId = onShelf[book.pageUrl],
                    onDownload = { container.books.download(book) },
                    onCancel = { container.books.cancel(book.pageUrl) },
                    onOpen = onOpenBook,
                )
            }
        }
        item {
            TextButton(onClick = onOpenBrowser, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.okulyk_browser))
            }
        }
    }
}

@Composable
private fun CatalogRow(
    book: OkulykBook,
    state: DownloadState?,
    shelfId: String?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onOpen: (String) -> Unit,
) {
    InfoCard {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AsyncImage(
                model = book.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(72.dp).height(100.dp).clip(RoundedCornerShape(12.dp)),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(book.language.ifBlank { null }, book.year?.toString()).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when {
                    shelfId != null -> FilledTonalButton(onClick = { onOpen(shelfId) }) {
                        Text(stringResource(R.string.okulyk_open))
                    }
                    state is DownloadState.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
                        val value = state.progress
                        if (value == null) {
                            LinearProgressIndicator(Modifier.weight(1f))
                        } else {
                            LinearProgressIndicator(progress = { value }, modifier = Modifier.weight(1f))
                            Text(
                                "${(value * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.okulyk_cancel))
                        }
                    }
                    else -> {
                        (state as? DownloadState.Failed)?.let {
                            Text(
                                stringResource(it.reason.message()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if ((state as? DownloadState.Failed)?.reason != BookError.NO_PDF) {
                            Button(onClick = onDownload) { Text(stringResource(R.string.okulyk_download)) }
                        }
                    }
                }
            }
        }
    }
}
