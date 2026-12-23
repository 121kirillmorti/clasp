/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Чтение локального PDF через android.graphics.pdf.PdfRenderer и передача страницы в OCR.
 * Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.books

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Ограничение размера bitmap, чтобы большая страница не съедала всю память. */
private const val MAX_RENDER_WIDTH = 2000

class PdfReaderViewModel(
    private val dao: BookDao,
    private val bookId: String,
) : ViewModel() {
    val book: StateFlow<BookEntity?> = dao.observeById(bookId).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    fun updateProgress(lastPage: Int, pageCount: Int) {
        if (pageCount <= 0) return
        val page = lastPage.coerceIn(1, pageCount)
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateProgress(bookId, page, page.toFloat() / pageCount)
        }
    }
}

@Composable
fun PdfReaderScreen(
    bookId: String,
    onBack: () -> Unit,
    onRecognize: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val vm: PdfReaderViewModel = viewModel(key = bookId) {
        PdfReaderViewModel(AppDatabase.get(context.applicationContext).bookDao(), bookId)
    }
    val book by vm.book.collectAsState(initial = null)

    var pageIndex by remember(bookId) { mutableStateOf(0) }
    var pageCount by remember(bookId) { mutableStateOf(0) }
    var bitmap by remember(bookId) { mutableStateOf<Bitmap?>(null) }
    var error by remember(bookId) { mutableStateOf<String?>(null) }
    var renderer by remember(bookId) { mutableStateOf<PdfRenderer?>(null) }
    var restored by remember(bookId) { mutableStateOf(false) }

    // Возвращаемся на страницу, на которой пользователь остановился.
    LaunchedEffect(book?.id) {
        val current = book ?: return@LaunchedEffect
        if (!restored) {
            val storedCount = current.pageCount.coerceAtLeast(1)
            pageIndex = (current.lastPage - 1).coerceIn(0, storedCount - 1)
            pageCount = storedCount
            restored = true
        }
    }

    val filePath = book?.filePath
    DisposableEffect(filePath) {
        var descriptor: ParcelFileDescriptor? = null
        var opened: PdfRenderer? = null
        if (filePath != null) {
            val file = File(context.filesDir, filePath)
            if (file.exists()) {
                try {
                    descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    opened = PdfRenderer(descriptor)
                    renderer = opened
                    pageCount = opened.pageCount.coerceAtLeast(1)
                    error = null
                } catch (e: Exception) {
                    renderer = null
                    error = context.getString(R.string.pdf_reader_error) + ": " + (e.message ?: "")
                }
            } else {
                renderer = null
                error = context.getString(R.string.pdf_reader_missing)
            }
        }
        onDispose {
            // PdfRenderer и дескриптор обязательно закрываются при уходе с экрана.
            runCatching { opened?.close() }
            runCatching { descriptor?.close() }
            renderer = null
        }
    }

    LaunchedEffect(renderer, pageIndex) {
        val active = renderer ?: return@LaunchedEffect
        val total = active.pageCount.coerceAtLeast(1)
        pageCount = total
        val safeIndex = pageIndex.coerceIn(0, total - 1)
        try {
            val rendered = withContext(Dispatchers.IO) {
                val page = active.openPage(safeIndex)
                try {
                    // PdfRenderer отдаёт страницу в точках (1/72"), масштабируем под ширину экрана.
                    val screenWidthPx = with(density) { screenWidthDp.dp.roundToPx() }
                    val targetWidth = screenWidthPx.coerceIn(1, MAX_RENDER_WIDTH)
                    val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    page.render(output, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    output
                } finally {
                    page.close()
                }
            }
            bitmap = rendered
            error = null
        } catch (e: Exception) {
            error = context.getString(R.string.pdf_reader_error) + ": " + (e.message ?: "")
        } catch (e: OutOfMemoryError) {
            error = context.getString(R.string.pdf_reader_error)
        }
    }

    val totalPages = if (pageCount > 0) pageCount else book?.pageCount ?: 0
    val currentPage = if (totalPages > 0) pageIndex.coerceIn(0, totalPages - 1) + 1 else 0

    LaunchedEffect(currentPage, totalPages) {
        if (totalPages > 0) vm.updateProgress(currentPage, totalPages)
    }

    Column(
        modifier = modifier.fillMaxSize().safeDrawingPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.title_pdf_reader),
            style = MaterialTheme.typography.headlineSmall,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.pdf_reader_back))
            }
            Text(
                text = stringResource(R.string.pdf_reader_page, currentPage, totalPages),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }

        error?.let { message ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            val currentBitmap = bitmap
            if (currentBitmap != null && currentBitmap.width > 0 && currentBitmap.height > 0) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                ) {
                    Image(
                        bitmap = currentBitmap.asImageBitmap(),
                        contentDescription = stringResource(
                            R.string.pdf_reader_page,
                            currentPage,
                            totalPages,
                        ),
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(currentBitmap.width.toFloat() / currentBitmap.height),
                    )
                }
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { pageIndex = (pageIndex - 1).coerceAtLeast(0) },
                enabled = totalPages > 0 && pageIndex > 0,
                modifier = Modifier.heightIn(min = 48.dp).weight(1f),
            ) {
                Text(stringResource(R.string.pdf_reader_previous))
            }
            OutlinedButton(
                onClick = { pageIndex = (pageIndex + 1).coerceAtMost(totalPages - 1) },
                enabled = totalPages > 0 && pageIndex < totalPages - 1,
                modifier = Modifier.heightIn(min = 48.dp).weight(1f),
            ) {
                Text(stringResource(R.string.pdf_reader_next))
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    val source = bitmap
                    if (source == null) {
                        error = context.getString(R.string.pdf_reader_ocr_error)
                    } else {
                        val file = File(context.cacheDir, "ocr_${bookId}_${currentPage}.png")
                        try {
                            FileOutputStream(file).use { output ->
                                source.compress(Bitmap.CompressFormat.PNG, 100, output)
                            }
                            onRecognize(file.absolutePath, currentPage)
                        } catch (e: Exception) {
                            error = context.getString(R.string.pdf_reader_ocr_error) +
                                ": " + (e.message ?: "")
                        }
                    }
                },
                enabled = bitmap != null,
                modifier = Modifier.heightIn(min = 48.dp).weight(1f),
            ) {
                Text(stringResource(R.string.pdf_reader_recognize), maxLines = 1)
            }
        }
    }
}
