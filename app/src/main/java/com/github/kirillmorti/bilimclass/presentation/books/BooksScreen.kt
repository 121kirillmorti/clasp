/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Встроенный браузер для скачивания книг/учебников.
 * Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.books

import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.Toast
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.presentation.common.rememberContainer

private const val START_URL = "https://okulyk.kz"
private const val DEFAULT_DOWNLOAD_NAME = "download"

private val FILENAME_UTF8 = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
private val FILENAME_PLAIN = Regex("filename\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
private val ILLEGAL_FILENAME_CHARS = Regex("""[\\/:*?"<>|\r\n]""")

/** Content-Disposition → имя файла; приоритет у filename*=UTF-8''... */
private fun downloadFileName(contentDisposition: String?, downloadUri: Uri): String {
    val disposition = contentDisposition.orEmpty()
    val utf8 = FILENAME_UTF8.find(disposition)
        ?.groupValues?.getOrNull(1)
        ?.trim()
        ?.trim('"')
        ?.let { runCatching { Uri.decode(it) }.getOrDefault(it) }
    val plain = FILENAME_PLAIN.find(disposition)
        ?.groupValues?.getOrNull(1)
        ?.trim()
    val raw = listOf(utf8, plain, downloadUri.lastPathSegment)
        .firstOrNull { !it.isNullOrBlank() }
        ?: DEFAULT_DOWNLOAD_NAME
    return raw.replace(ILLEGAL_FILENAME_CHARS, "_").trim().ifEmpty { DEFAULT_DOWNLOAD_NAME }
}

private fun loadErrorMessage(context: Context, detail: CharSequence?): String {
    val base = context.getString(R.string.books_error)
    val text = detail?.toString()?.trim().orEmpty()
    return if (text.isEmpty()) base else "$base: $text"
}

@Composable
fun BooksScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val container = rememberContainer()
    val webViewBackground = MaterialTheme.colorScheme.background
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    var url by remember { mutableStateOf(START_URL) }
    var current by remember { mutableStateOf<String?>(null) }
    var loadVersion by remember { mutableStateOf(0) }
    var progress by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val canOpen by remember { derivedStateOf { url.isNotBlank() } }

    fun open(target: String) {
        current = target.trim()
        errorMessage = null
        progress = 0
        loading = true
        loadVersion++
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = surfaceColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.books_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = stringResource(R.string.books_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text(stringResource(R.string.books_url_label)) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        singleLine = true,
                    )
                    Button(
                        onClick = { if (canOpen) open(url) },
                        enabled = canOpen,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.books_open))
                    }
                }
                if (loading) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0, 100) / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                    )
                    Text(
                        text = stringResource(R.string.books_loading),
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurfaceVariant,
                    )
                }
            }
        }

        errorMessage?.let { message ->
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
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            progress = 0
                            loading = true
                            loadVersion++
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.books_retry))
                    }
                }
            }
        }

        if (current == null) {
            // Пока пользователь не нажал «Открыть», WebView не создаётся — нет пустого/чёрного холста
            // и нет предзагрузки стартового URL.
            Card(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = surfaceColor),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.books_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurfaceVariant,
                    )
                }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(webViewBackground.toArgb())
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                super.onProgressChanged(view, newProgress)
                                progress = newProgress.coerceIn(0, 100)
                                if (newProgress >= 100) loading = false
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: Bitmap?,
                            ) {
                                super.onPageStarted(view, url, favicon)
                                errorMessage = null
                                loading = true
                                progress = 0
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                progress = 100
                                loading = false
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame != false) {
                                    errorMessage = loadErrorMessage(context, error?.description)
                                    progress = 100
                                    loading = false
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?,
                            ) {
                                if (request?.isForMainFrame != false && errorResponse != null) {
                                    errorMessage = loadErrorMessage(
                                        context,
                                        "HTTP ${errorResponse.statusCode}",
                                    )
                                    progress = 100
                                    loading = false
                                }
                            }
                        }

                        setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, _ ->
                            val downloadUri = Uri.parse(downloadUrl)
                            val fileName = downloadFileName(contentDisposition, downloadUri)
                            val isPdf = mimetype == "application/pdf" || fileName.endsWith(".pdf", ignoreCase = true)
                            if (isPdf && downloadUri.scheme == "https") {
                                container.books.downloadPdf(downloadUrl, fileName.removeSuffix(".pdf"))
                                Toast.makeText(context, R.string.okulyk_browser_saved, Toast.LENGTH_SHORT).show()
                                return@setDownloadListener
                            }
                            val request = DownloadManager.Request(downloadUri).apply {
                                if (!mimetype.isNullOrBlank()) setMimeType(mimetype)
                                addRequestHeader("User-Agent", userAgent)
                                setTitle(fileName)
                                setDescription(context.getString(R.string.books_title))
                                setNotificationVisibility(
                                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                                )
                                setDestinationInExternalPublicDir(
                                    Environment.DIRECTORY_DOWNLOADS,
                                    fileName,
                                )
                            }
                            (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager)
                                ?.enqueue(request)
                        }
                    }
                },
                update = { webView ->
                    webView.setBackgroundColor(webViewBackground.toArgb())
                    val target = current
                    if (target != null && webView.tag != loadVersion) {
                        webView.tag = loadVersion
                        webView.loadUrl(target)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp)),
            )
        }
    }
}
