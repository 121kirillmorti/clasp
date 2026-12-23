/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Официальный сайт BilimClass внутри приложения: всё, чего нет в нативных экранах.
 */
package com.github.kirillmorti.bilimclass.presentation.site

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.github.kirillmorti.bilimclass.presentation.office.openExternal

private const val SITE_URL = "https://www.bilimclass.kz/"
private val OWN_HOSTS = listOf("bilimclass.kz", "bilimland.kz", "challenges.cloudflare.com")

private fun isOwnHost(uri: Uri): Boolean =
    uri.scheme == "https" && OWN_HOSTS.any { uri.host == it || uri.host?.endsWith(".$it") == true }

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SiteScreen(modifier: Modifier = Modifier) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        fileCallback?.onReceiveValue(uris.toTypedArray())
        fileCallback = null
    }
    BackHandler(enabled = canGoBack) { webView?.goBack() }

    Column(modifier.fillMaxSize().imePadding()) {
        if (progress in 1..99) {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        }
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (isOwnHost(request.url)) return false
                            if (request.url.scheme == "https") openExternal(context, request.url.toString())
                            return true
                        }

                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            canGoBack = view.canGoBack()
                        }

                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            canGoBack = view.canGoBack()
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            progress = newProgress
                        }

                        override fun onShowFileChooser(
                            view: WebView,
                            callback: ValueCallback<Array<Uri>>,
                            params: FileChooserParams,
                        ): Boolean {
                            fileCallback?.onReceiveValue(null)
                            fileCallback = callback
                            val types = params.acceptTypes.filter { '/' in it }.toTypedArray()
                            return runCatching { filePicker.launch(types.ifEmpty { arrayOf("*/*") }) }
                                .onFailure {
                                    fileCallback?.onReceiveValue(null)
                                    fileCallback = null
                                }.isSuccess
                        }
                    }
                    setDownloadListener { url, _, _, _, _ ->
                        if (url.startsWith("https://")) openExternal(context, url)
                    }
                    loadUrl(SITE_URL)
                    webView = this
                }
            },
            onRelease = {
                it.stopLoading()
                it.destroy()
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
