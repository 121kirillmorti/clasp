/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Authorization screen (Clasp Figma design) + AuthViewModel. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.presentation.auth

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirillmorti.bilimclass.AppMetadata
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ClaspColors
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.atomic.AtomicBoolean

data class AuthUiState(
    val login: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val loggedIn: Boolean = false,
)

sealed interface AuthEvent {
    data class LoginChanged(val value: String) : AuthEvent
    data class PasswordChanged(val value: String) : AuthEvent
    data object Submit : AuthEvent
    data class WebLoginSucceeded(
        val accessToken: String,
        val refreshToken: String?,
        val cookies: String?,
    ) : AuthEvent
    data object ErrorDismissed : AuthEvent
}

class AuthViewModel(
    private val repo: BilimClassRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(AuthUiState(loggedIn = repo.session().run { loggedIn && !expired }))
    val ui: StateFlow<AuthUiState> = _ui.asStateFlow()

    fun onEvent(event: AuthEvent) {
        when (event) {
            is AuthEvent.LoginChanged -> _ui.update { it.copy(login = event.value, error = null) }
            is AuthEvent.PasswordChanged -> _ui.update { it.copy(password = event.value, error = null) }
            AuthEvent.ErrorDismissed -> _ui.update { it.copy(error = null) }
            AuthEvent.Submit -> validate()
            is AuthEvent.WebLoginSucceeded -> completeWebLogin(event)
        }
    }

    private fun validate() {
        val current = _ui.value
        _ui.update {
            it.copy(error = if (current.login.isBlank() || current.password.isBlank()) "EMPTY_FIELDS" else null)
        }
    }

    private fun completeWebLogin(event: AuthEvent.WebLoginSucceeded) {
        if (_ui.value.loading) return
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, error = null) }
            repo.completeWebLogin(event.accessToken, event.refreshToken, event.cookies)
                .onSuccess { _ui.update { it.copy(loading = false, loggedIn = true) } }
                .onFailure { error ->
                    _ui.update {
                        it.copy(loading = false, error = error.message ?: "NETWORK_ERROR")
                    }
                }
        }
    }
}

@Composable
fun ClaspLogoTile(modifier: Modifier = Modifier, tileSize: Dp = 72.dp) {
    Box(
        modifier = modifier
            .size(tileSize)
            .clip(RoundedCornerShape(tileSize * 0.28f))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF3A2937), Color(0xFF1C1B1F)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize(0.62f)) {
            val side = size.width
            val strokeWidth = side * 0.115f
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            val inset = strokeWidth * 0.8f
            val ringSize = Size(side - inset * 2, side - inset * 2)
            // Внешнее незамкнутое кольцо «C»
            drawArc(
                color = Color(0xFFF2B8D6),
                startAngle = 40f,
                sweepAngle = 280f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = ringSize,
                style = stroke,
            )
            // Внутреннее сцепленное кольцо
            val innerInset = side * 0.25f
            val innerSize = Size(side - innerInset * 2, side - innerInset * 2)
            drawArc(
                color = Color(0xFFF7D9EA),
                startAngle = 220f,
                sweepAngle = 280f,
                useCenter = false,
                topLeft = Offset(innerInset, innerInset),
                size = innerSize,
                style = Stroke(width = side * 0.09f, cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * Результат входа в официальной странице: access-токен из JS-моста,
 * refresh-токен из cookie `r_t` и все cookie для дальнейших запросов.
 */
private data class WebLoginTokens(
    val accessToken: String,
    val refreshToken: String?,
    val cookies: String?,
)

private const val WEB_LOGIN_URL = "https://www.bilimclass.kz/login"

/**
 * SPA хранит access-токен в localStorage(`token`), refresh — в cookie `r_t`.
 * Если WebView уже авторизован, забираем сессию без повторного ввода пароля.
 */
private const val RECOVER_SESSION_SCRIPT = """
(function () {
  try {
    var token = window.localStorage.getItem('token') || '';
    var key = token ? 'token' : '';
    if (!token) {
      for (var i = 0; i < window.localStorage.length; i++) {
        var k = window.localStorage.key(i);
        var v = window.localStorage.getItem(k) || '';
        if (v.split('.').length === 3 && v.length > 60) { token = v; key = k; break; }
      }
    }
    var m = document.cookie.match(/(?:^|; )r_t=([^;]+)/);
    return JSON.stringify({ t: token, k: key, g: m ? m[1] : null, u: location.href });
  } catch (e) {
    return JSON.stringify({ t: '', g: null, e: String(e) });
  }
})()
"""

/**
 * Перехватываем запись access-токена в localStorage сразу в момент логина,
 * чтобы не зависеть от момента, когда SPA отрисует следующую страницу.
 */
private const val HOOK_SCRIPT = """
(function () {
  try {
    if (!window.__claspHooked) {
      window.__claspHooked = true;
      var orig = Storage.prototype.setItem;
      Storage.prototype.setItem = function (k, v) {
        orig.call(this, k, v);
        try {
          if (k === 'token' && v) { Android.onWebToken(String(v)); }
        } catch (e) {}
      };
    }
    var existing = window.localStorage.getItem('token');
    if (existing) { Android.onWebToken(existing); }
  } catch (e) {}
})()
"""

/** CookieManager отдаёт cookie только для конкретного пути — берём корень сайта. */
private fun originOf(url: String?): String = runCatching {
    val parsed = java.net.URI(url)
    "${parsed.scheme}://${parsed.host}"
}.getOrDefault("https://www.bilimclass.kz")

/**
 * Официальная страница входа BilimClass в WebView. SPA сам проходит Cloudflare
 * Turnstile и после успешного логина вызывает `Android.refreshToken(access)`.
 * Поля логина и пароля заполняются из нативной формы, чтобы не вводить их дважды.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebLoginDialog(
    login: String,
    password: String,
    onTokens: (WebLoginTokens) -> Unit,
    onDismiss: () -> Unit,
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var showPage by remember { mutableStateOf(false) }
    val delivered = remember { AtomicBoolean(false) }
    val currentOnTokens by rememberUpdatedState(onTokens)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    fun deliverToken(token: String, pageUrl: String?) {
        if (token.isBlank()) return
        if (!delivered.compareAndSet(false, true)) return
        val cookies = CookieManager.getInstance().getCookie(originOf(pageUrl)).orEmpty()
        val refresh = cookies
            .split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("r_t=") }
            ?.substringAfter('=')
            ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
        currentOnTokens(WebLoginTokens(token, refresh, cookies))
    }

    fun deliverFromRaw(raw: String?, pageUrl: String?) {
        val value = runCatching { JSONTokener(raw).nextValue() }.getOrNull()
        val parsed = when (value) {
            is String -> runCatching { JSONObject(value) }.getOrNull()
            is JSONObject -> value
            else -> null
        } ?: return
        val token = parsed.optString("t")
        if (token.isBlank()) return
        deliverToken(token, parsed.optString("u").takeIf { it.isNotBlank() } ?: pageUrl)
    }

    val fillScript = remember(login, password) {
        """
        (function () {
          try {
            if (window.__claspSubmitted) return 'done';
            var pwd = document.querySelector('input[type="password"]');
            if (!pwd) return 'no-form';
            var inputs = [].slice.call(document.querySelectorAll('input'));
            var txt = inputs.filter(function (i) {
              return i !== pwd && i.type !== 'hidden' && i.type !== 'checkbox' &&
                     i.type !== 'radio' && i.type !== 'submit' && i.type !== 'button';
            })[0];
            if (!txt) return 'no-login';
            function setValue(el, value) {
              var setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
              setter.call(el, value);
              el.dispatchEvent(new Event('input', { bubbles: true }));
              el.dispatchEvent(new Event('change', { bubbles: true }));
            }
            setValue(txt, ${JSONObject.quote(login)});
            setValue(pwd, ${JSONObject.quote(password)});
            var form = pwd.closest('form');
            if (form) {
              form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
              window.__claspSubmitted = true;
              return 'submitted';
            }
            var buttons = [].slice.call(document.querySelectorAll('button'));
            var submit = buttons.filter(function (b) {
              if (b.type === 'submit') return true;
              return /войти|кіру|login|sign in/i.test((b.textContent || '').trim());
            })[0];
            if (!submit) return 'no-button';
            submit.click();
            window.__claspSubmitted = true;
            return 'submitted';
          } catch (e) {
            return 'error';
          }
        })()
        """.trimIndent()
    }

    LaunchedEffect(webView) {
        val view = webView ?: return@LaunchedEffect
        repeat(180) {
            if (delivered.get()) return@LaunchedEffect
            delay(1_000)
            view.evaluateJavascript(HOOK_SCRIPT, null)
            view.evaluateJavascript(fillScript, null)
            view.evaluateJavascript(RECOVER_SESSION_SCRIPT) { raw ->
                if (!delivered.get()) deliverFromRaw(raw, WEB_LOGIN_URL)
            }
        }
    }
    LaunchedEffect(Unit) {
        // Если Cloudflare покажет челлендж, даём пользователю увидеть и пройти его.
        delay(12_000)
        showPage = true
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxSize(0.86f),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.auth_captcha_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.auth_captcha_cancel))
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    AndroidView(
                        factory = { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.loadsImagesAutomatically = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView, url: String?) {
                                        super.onPageFinished(view, url)
                                        view.evaluateJavascript(HOOK_SCRIPT, null)
                                        view.evaluateJavascript(RECOVER_SESSION_SCRIPT) { raw ->
                                            if (!delivered.get()) deliverFromRaw(raw, url)
                                        }
                                    }
                                }
                                addJavascriptInterface(
                                    object {
                                        @JavascriptInterface
                                        fun onWebToken(token: String?) {
                                            if (token.isNullOrBlank()) return
                                            mainHandler.postDelayed({ deliverToken(token, WEB_LOGIN_URL) }, 1_500)
                                        }

                                        @JavascriptInterface
                                        fun refreshToken(token: String?) {
                                            if (token.isNullOrBlank()) return
                                            mainHandler.postDelayed({ deliverToken(token, WEB_LOGIN_URL) }, 1_500)
                                        }

                                        @JavascriptInterface
                                        fun logout() = Unit

                                        @JavascriptInterface
                                        fun changePassword() = Unit

                                        @JavascriptInterface
                                        fun changeLanguage(language: String?) = Unit
                                    },
                                    "Android",
                                )
                                // Не чистим cookie/WebStorage: если пользователь уже входил
                                // в WebView, сессию можно переиспользовать (см. RECOVER_SESSION_SCRIPT).
                                loadUrl(WEB_LOGIN_URL)
                                webView = this
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        onRelease = {
                            it.stopLoading()
                            it.destroy()
                        },
                    )
                    if (!showPage) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 3.dp,
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.auth_captcha_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ClaspColors.TextMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 24.dp),
                                )
                            }
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.auth_captcha_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = ClaspColors.TextMuted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
fun AuthScreen(factory: ViewModelProvider.Factory, onSuccess: () -> Unit) {
    val vm: AuthViewModel = viewModel(factory = factory)
    val state by vm.ui.collectAsState()
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    var showRegisterHint by remember { mutableStateOf(false) }
    var showWebLogin by remember { mutableStateOf(false) }

    LaunchedEffect(state.loggedIn) {
        if (state.loggedIn) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onSuccess()
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = ClaspColors.Outline,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedPlaceholderColor = ClaspColors.TextMuted,
        unfocusedPlaceholderColor = ClaspColors.TextMuted,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ClaspLogoTile()
        Spacer(Modifier.height(12.dp))
        Text(
            text = AppMetadata.APP_NAME,
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.auth_welcome),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.auth_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = ClaspColors.TextMuted,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(24.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.auth_login_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = state.login,
                onValueChange = { vm.onEvent(AuthEvent.LoginChanged(it)) },
                placeholder = { Text(stringResource(R.string.auth_login_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.auth_password_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = state.password,
                onValueChange = { vm.onEvent(AuthEvent.PasswordChanged(it)) },
                placeholder = { Text(stringResource(R.string.auth_password_hint)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            )
        }

        state.error?.let { rawError ->
            val msg = when (rawError) {
                "EMPTY_FIELDS" -> stringResource(R.string.auth_empty_error)
                "NETWORK_ERROR" -> stringResource(R.string.auth_network_error)
                "CAPTCHA_FAILED" -> stringResource(R.string.auth_captcha_error)
                else -> rawError
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = msg,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                if (state.login.isBlank() || state.password.isBlank()) {
                    vm.onEvent(AuthEvent.Submit)
                } else {
                    showWebLogin = true
                }
            },
            enabled = !state.loading,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            if (state.loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.5.dp,
                )
            } else {
                Text(
                    text = stringResource(R.string.auth_submit),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .clickable { showRegisterHint = true }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.auth_no_account),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
        }
    }

    if (showWebLogin) {
        WebLoginDialog(
            login = state.login,
            password = state.password,
            onTokens = { tokens ->
                showWebLogin = false
                vm.onEvent(
                    AuthEvent.WebLoginSucceeded(
                        accessToken = tokens.accessToken,
                        refreshToken = tokens.refreshToken,
                        cookies = tokens.cookies,
                    ),
                )
            },
            onDismiss = { showWebLogin = false },
        )
    }

    if (showRegisterHint) {
        AlertDialog(
            onDismissRequest = { showRegisterHint = false },
            title = { Text(stringResource(R.string.auth_register_title)) },
            text = { Text(stringResource(R.string.auth_register_message)) },
            confirmButton = {
                TextButton(onClick = { showRegisterHint = false }) {
                    Text(stringResource(R.string.ocr_close))
                }
            },
        )
    }
}
