/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Ktor client: bearer + cookie + CSRF headers. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.remote

import com.github.kirillmorti.bilimclass.data.local.secure.SessionManager
import com.github.kirillmorti.bilimclass.data.remote.dto.TokenPairDto
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.call.body
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

private const val TOKEN_EXPIRED = 426

/** Сервер отверг сам refresh-токен (412 «сессия завершена»), а не сеть моргнула. */
private val REFRESH_REJECTED = setOf(400, 401, 412, 422)

internal val AppJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = false
}

/** Лёгкий клиент без авторизации — только для логина и refresh. */
fun createUnauthenticatedClient(): HttpClient = HttpClient(OkHttp) {
    install(ContentNegotiation) { json(AppJson) }
    install(HttpTimeout) {
        connectTimeoutMillis = ApiConfig.CONNECT_TIMEOUT_MS
        requestTimeoutMillis = ApiConfig.REQUEST_TIMEOUT_MS
    }
    install(Logging) {
        // Логин содержит пароль в теле запроса — вообще ничего не пишем в logcat.
        level = LogLevel.NONE
        logger = object : Logger {
            override fun log(message: String) = Unit
        }
    }
}

/** Обновление access-токена: POST /api/v2/os/refresh_token {"refreshToken": ...}. */
class TokenRefresher(private val session: SessionManager) {
    private val client = createUnauthenticatedClient()

    suspend fun refresh(refreshToken: String): TokenPairDto? {
        // Отклонённый refresh-токен повторно не отправляем: до нового входа ответ не изменится.
        if (session.expired.value) return null
        if (refreshToken.isBlank()) {
            session.markExpired()
            return null
        }
        val tokens = runCatching {
            val response = client.post {
                url(fullUrl(ApiConfig.Endpoints.REFRESH))
                header("Accept", "application/json")
                session.accessToken()?.let { header("Authorization", "Bearer $it") }
                session.schoolId()?.let { header("x-school-id", it) }
                contentType(ContentType.Application.Json)
                setBody(mapOf("refreshToken" to refreshToken))
            }
            // Только код ответа: токены в журнал не попадают.
            android.util.Log.i("BilimClassHttp", "REFRESH: ${response.status.value}")
            if (response.status.value in REFRESH_REJECTED) session.markExpired()
            response.body<TokenPairDto>()
        }.getOrNull() ?: return null
        val access = tokens.effectiveAccess() ?: return null
        session.saveTokens(access, tokens.effectiveRefresh(), tokens.expiresSeconds())
        return tokens
    }
}

fun fullUrl(path: String): String =
    ApiConfig.BASE_URL.trimEnd('/') + "/" + path.trimStart('/')

/** Логин может жить на другом хосте (например, login.bilimland.kz). */
fun loginUrl(path: String): String =
    ApiConfig.LOGIN_BASE_URL.trimEnd('/') + "/" + path.trimStart('/')

/** Оценки приходят с отдельного хоста journal-service. */
fun marksUrl(path: String): String =
    ApiConfig.MARKS_BASE_URL.trimEnd('/') + "/" + path.trimStart('/')

/** Основной клиент: автоматически подкладывает Bearer, Cookie и Extra Headers. */
fun createAuthenticatedClient(session: SessionManager, refresher: TokenRefresher): HttpClient =
    HttpClient(OkHttp) {
        install(ContentNegotiation) { json(AppJson) }
        install(HttpTimeout) {
            connectTimeoutMillis = ApiConfig.CONNECT_TIMEOUT_MS
            requestTimeoutMillis = ApiConfig.REQUEST_TIMEOUT_MS
        }
        install(Auth) {
            // Просроченный токен BilimClass отдаёт кодом 426, а не 401 (см. axiosReject426 на сайте).
            reAuthorizeOnResponse { it.status.value == TOKEN_EXPIRED || it.status == HttpStatusCode.Unauthorized }
            bearer {
                loadTokens {
                    session.accessToken()?.takeIf { it.isNotBlank() }?.let { access ->
                        BearerTokens(access, session.refreshToken().orEmpty())
                    }
                }
                refreshTokens {
                    val tokens = refresher.refresh(session.refreshToken() ?: oldTokens?.refreshToken.orEmpty())
                    val access = tokens?.effectiveAccess()
                    if (access.isNullOrBlank()) return@refreshTokens null
                    BearerTokens(access, tokens?.effectiveRefresh() ?: oldTokens?.refreshToken.orEmpty())
                }
            }
        }
        install(Logging) {
            level = LogLevel.INFO
            logger = object : Logger {
                override fun log(message: String) {
                    val safe = message.replace(
                        Regex("(?i)(authorization|cookie|set-cookie|x-csrf-token|x-xsrf-token):\\s*[^\\n]+"),
                        "$1: <redacted>",
                    ).replace(Regex("\\?\\S+"), "?…") // в параметрах — идентификаторы ученика и школы
                    android.util.Log.d("BilimClassHttp", safe)
                }
            }
        }
        defaultRequest {
            url(ApiConfig.BASE_URL)
            ApiConfig.EXTRA_HEADERS.forEach { (key, value) -> header(key, value) }
            session.mathrixId()?.let { header("X-Mathrix", it) }
            session.cookieHeader()?.let { header("Cookie", it) }
        }
    }
