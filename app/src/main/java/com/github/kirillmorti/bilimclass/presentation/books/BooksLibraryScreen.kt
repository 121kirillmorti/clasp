/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Библиотека импортированных пользователем PDF-книг (только локальные файлы).
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.presentation.books

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.data.local.db.AppDatabase
import com.github.kirillmorti.bilimclass.data.local.db.BookDao
import com.github.kirillmorti.bilimclass.data.local.db.BookEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import java.util.UUID

data class BooksLibraryUiState(
    val importing: Boolean = false,
    val message: String? = null,
)

/** Читает число страниц импортированного PDF; все дескрипторы закрываются. */
private fun readPageCount(file: File): Int {
    val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    var renderer: PdfRenderer? = null
    return try {
        renderer = PdfRenderer(descriptor)
        renderer.pageCount.coerceAtLeast(1)
    } finally {
        runCatching { renderer?.close() }
        runCatching { descriptor.close() }
    }
}

/** Проверяет сигнатуру PDF: без неё PdfRenderer упадёт с «Unable to load the document!». */
private fun isPdfFile(file: File): Boolean {
    if (file.length() < 5) return false
    val magic = ByteArray(5)
    file.inputStream().use { it.read(magic) }
    return magic.contentEquals("%PDF-".toByteArray())
}

private fun displayName(context: Context, uri: Uri): String {
    var name: String? = null
    try {
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0 && cursor.moveToFirst()) name = cursor.getString(column)
            }
    } catch (_: Exception) {
        // Имя — необязательные метаданные, импорт от этого не зависит.
    }
    return name?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
        ?: context.getString(R.string.title_books_library)
}

class BooksLibraryViewModel(
    private val dao: BookDao,
    private val appContext: Context,
) : ViewModel() {
    private val booksDir = File(appContext.filesDir, "books")

    val books: StateFlow<List<BookEntity>> = dao.observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    private val _ui = MutableStateFlow(BooksLibraryUiState())
    val ui: StateFlow<BooksLibraryUiState> = _ui.asStateFlow()

    fun import(uri: Uri) {
        if (_ui.value.importing) return
        _ui.update { it.copy(importing = true, message = null) }
        viewModelScope.launch {
            try {
                val book = withContext(Dispatchers.IO) { copyPdf(uri) }
                _ui.update {
                    it.copy(
                        importing = false,
                        message = appContext.getString(R.string.books_import_success, book.name),
                    )
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        importing = false,
                        message = appContext.getString(R.string.books_import_error) +
                            ": " + (e.message ?: ""),
                    )
                }
            }
        }
    }

    fun delete(book: BookEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteById(book.id)
            runCatching { File(appContext.filesDir, book.filePath).delete() }
        }
    }

    fun dismissMessage() = _ui.update { it.copy(message = null) }

    private suspend fun copyPdf(uri: Uri): BookEntity {
        if (!booksDir.exists() && !booksDir.mkdirs()) throw IOException("Cannot create books directory")
        val id = UUID.randomUUID().toString()
        val relativePath = "books/$id.pdf"
        val target = File(booksDir, "$id.pdf")
        var copied = false
        try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } ?: throw IOException("Cannot read the selected document")
            copied = true
            if (!isPdfFile(target)) {
                throw IOException(appContext.getString(R.string.books_not_pdf_error))
            }
            val book = BookEntity(
                id = id,
                name = displayName(appContext, uri),
                filePath = relativePath,
                pageCount = readPageCount(target),
                importedAt = System.currentTimeMillis(),
                lastPage = 1,
                progress = 0f,
            )
            dao.insert(book)
            return book
        } catch (e: Exception) {
            if (copied) target.delete()
            throw e
        }
    }
}

@Composable
private fun BookCard(
    book: BookEntity,
    dateFormat: DateFormat,
    onOpen: (String) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = book.name, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.books_pages, book.pageCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    R.string.books_imported_at,
                    dateFormat.format(Date(book.importedAt)),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val progress = book.progress.coerceIn(0f, 1f)
            Text(
                text = stringResource(R.string.books_progress, (progress * 100).toInt()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onOpen(book.id) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.books_read))
                }
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.books_delete))
                }
            }
        }
    }
}

@Composable
fun BooksLibraryScreen(
    onOpenBook: (String) -> Unit,
    onDownload: () -> Unit,
    onRecognizePhoto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val vm: BooksLibraryViewModel = viewModel {
        BooksLibraryViewModel(AppDatabase.get(context.applicationContext).bookDao(), context.applicationContext)
    }
    val books by vm.books.collectAsState(initial = emptyList())
    val ui by vm.ui.collectAsState()
    var bookToDelete by remember { mutableStateOf<BookEntity?>(null) }
    val dateFormat = remember(context) { android.text.format.DateFormat.getMediumDateFormat(context) }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.import(uri)
    }

    Column(
        modifier = modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.title_books_library),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = stringResource(R.string.books_library_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                        enabled = !ui.importing,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.books_import_pdf))
                    }
                    OutlinedButton(
                        onClick = onDownload,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.books_download))
                    }
                    OutlinedButton(
                        onClick = onRecognizePhoto,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.books_recognize_photo))
                    }
                }
                if (ui.importing) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.books_importing),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        ui.message?.let { message ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::dismissMessage, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.ocr_close))
                    }
                }
            }
        }

        if (books.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.books_library_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items = books, key = { it.id }) { book ->
                    BookCard(
                        book = book,
                        dateFormat = dateFormat,
                        onOpen = onOpenBook,
                        onDelete = { bookToDelete = book },
                    )
                }
            }
        }
    }

    bookToDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { bookToDelete = null },
            title = { Text(stringResource(R.string.books_delete_title)) },
            text = { Text(stringResource(R.string.books_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.delete(book)
                        bookToDelete = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.books_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { bookToDelete = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.books_delete_cancel))
                }
            },
        )
    }
}
