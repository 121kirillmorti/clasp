/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Каталог okulyk.kz и загрузка PDF прямо на книжную полку.
 */
package com.github.kirillmorti.bilimclass.data.books

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.github.kirillmorti.bilimclass.data.local.db.BookDao
import com.github.kirillmorti.bilimclass.data.local.db.BookEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

enum class BookError { NO_PDF, NOT_PDF, NETWORK, STORAGE }

class BookException(val reason: BookError, cause: Throwable? = null) : IOException(reason.name, cause)

sealed interface DownloadState {
    /** progress = null, пока сервер не сообщил размер. */
    data class Running(val progress: Float?) : DownloadState
    data class Failed(val reason: BookError) : DownloadState
}

private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"
private const val CATALOG_TTL_MS = 24 * 60 * 60 * 1000L
private const val PDF_SIGNATURE = "%PDF-"

/** Сигнатура обязательна: иначе PdfRenderer падает на HTML-странице, сохранённой под именем .pdf. */
internal fun isPdfFile(file: File): Boolean {
    if (file.length() < PDF_SIGNATURE.length) return false
    val magic = ByteArray(PDF_SIGNATURE.length)
    file.inputStream().use { it.read(magic) }
    return magic.contentEquals(PDF_SIGNATURE.toByteArray())
}

/** Число страниц; все дескрипторы закрываются. */
internal fun readPageCount(file: File): Int =
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { it.pageCount.coerceAtLeast(1) }
    }

/**
 * Загрузки живут в собственном scope: уход с экрана их не обрывает.
 * Недокачанный файл остаётся в `.part` и продолжается с того же места.
 */
class BookStore(
    context: Context,
    private val dao: BookDao,
    private val client: HttpClient = defaultClient(),
    private val pageCounter: (File) -> Int = ::readPageCount,
) {
    private val booksDir = File(context.filesDir, "books")
    private val catalogDir = File(context.cacheDir, "okulyk")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = HashMap<String, Job>()

    private val _downloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())

    /** Ключ — адрес, с которого запущена загрузка. */
    val downloads: StateFlow<Map<String, DownloadState>> = _downloads.asStateFlow()

    /** Каталог класса: свежий — из кэша, иначе из сети; без сети отдаём последнюю сохранённую копию. */
    suspend fun catalog(grade: Int, force: Boolean = false): List<OkulykBook> = withContext(Dispatchers.IO) {
        val cache = File(catalogDir, "$grade.html")
        val fresh = cache.exists() && System.currentTimeMillis() - cache.lastModified() < CATALOG_TTL_MS
        if (fresh && !force) {
            OkulykParser.parseClassPage(cache.readText()).takeIf { it.isNotEmpty() }?.let { return@withContext it }
        }
        try {
            val html = page("https://okulyk.kz/$grade-class")
            val books = OkulykParser.parseClassPage(html)
            if (books.isEmpty()) throw BookException(BookError.NETWORK)
            catalogDir.mkdirs()
            cache.writeText(html)
            books
        } catch (e: IOException) {
            if (!cache.exists()) throw e
            OkulykParser.parseClassPage(cache.readText()).ifEmpty { throw e }
        }
    }

    fun download(book: OkulykBook) = enqueue(book.pageUrl, book.title, book.coverUrl) {
        OkulykParser.parsePdfUrl(page(book.pageUrl)) ?: throw BookException(BookError.NO_PDF)
    }

    /** Прямая ссылка на PDF из встроенного браузера. */
    fun downloadPdf(url: String, title: String) = enqueue(url, title, null) { url }

    fun cancel(key: String) {
        synchronized(jobs) { jobs.remove(key) }?.cancel()
        _downloads.update { it - key }
        partFile(key).delete()
    }

    fun dismissError(key: String) = _downloads.update { if (it[key] is DownloadState.Failed) it - key else it }

    private fun enqueue(key: String, title: String, cover: String?, resolve: suspend () -> String) {
        synchronized(jobs) {
            if (jobs[key]?.isActive == true) return
            _downloads.update { it + (key to DownloadState.Running(null)) }
            jobs[key] = scope.launch {
                try {
                    fetch(key, title, cover, resolve())
                    _downloads.update { it - key }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val reason = (e as? BookException)?.reason ?: BookError.NETWORK
                    _downloads.update { it + (key to DownloadState.Failed(reason)) }
                }
            }
        }
    }

    private suspend fun fetch(key: String, title: String, cover: String?, url: String) {
        if (!booksDir.exists() && !booksDir.mkdirs()) throw BookException(BookError.STORAGE)
        val part = partFile(key)
        val done = if (part.exists()) part.length() else 0L
        client.prepareGet(url) {
            header("User-Agent", USER_AGENT)
            if (done > 0) header("Range", "bytes=$done-")
        }.execute { response ->
            // 416: файл уже скачан целиком, осталось его проверить.
            if (response.status == HttpStatusCode.RequestedRangeNotSatisfiable && done > 0) return@execute
            if (!response.status.isSuccess()) throw BookException(BookError.NETWORK)
            val resumed = response.status == HttpStatusCode.PartialContent
            var written = if (resumed) done else 0L
            val total = response.contentLength()?.let { it + written }?.takeIf { it > 0 }
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(64 * 1024)
            var shown = -1
            FileOutputStream(part, resumed).use { output ->
                while (true) {
                    val read = channel.readAvailable(buffer)
                    if (read < 0) break
                    try {
                        output.write(buffer, 0, read)
                    } catch (e: IOException) {
                        throw BookException(BookError.STORAGE, e)
                    }
                    written += read
                    val percent = total?.let { (written * 100 / it).toInt() } ?: continue
                    if (percent != shown) {
                        shown = percent
                        _downloads.update { it + (key to DownloadState.Running(percent / 100f)) }
                    }
                }
            }
            if (total != null && written < total) throw BookException(BookError.NETWORK)
        }
        val id = UUID.randomUUID().toString()
        val pages = if (isPdfFile(part)) runCatching { pageCounter(part) }.getOrNull() else null
        if (pages == null) {
            part.delete()
            throw BookException(BookError.NOT_PDF)
        }
        val target = File(booksDir, "$id.pdf")
        if (!part.renameTo(target)) throw BookException(BookError.STORAGE)
        dao.insert(
            BookEntity(
                id = id,
                name = title,
                filePath = "books/$id.pdf",
                pageCount = pages,
                importedAt = System.currentTimeMillis(),
                coverUrl = cover,
                sourceUrl = key,
            ),
        )
    }

    private suspend fun page(url: String): String {
        val response = client.get(url) { header("User-Agent", USER_AGENT) }
        if (!response.status.isSuccess()) throw BookException(BookError.NETWORK)
        return response.bodyAsText()
    }

    private fun partFile(key: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
            .take(12).joinToString("") { "%02x".format(it) }
        return File(booksDir, "$hash.part")
    }

    private companion object {
        /** Учебник весит десятки мегабайт, поэтому общего лимита на запрос нет — только на паузу в сети. */
        fun defaultClient() = HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 30_000
            }
        }
    }
}
