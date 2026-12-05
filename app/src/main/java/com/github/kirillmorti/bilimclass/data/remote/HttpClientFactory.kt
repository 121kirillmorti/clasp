/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Ktor client: bearer + cookie + CSRF headers. Official APK is not modified or decompiled.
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
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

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

/** Обновление access-токена: POST /api/v2/os/guest/refresh_token {"refreshToken": ...}. */
class TokenRefresher(private val session: SessionManager) {
    private val client = createUnauthenticatedClient()

    suspend fun refresh(refreshToken: String): TokenPairDto? {
        if (refreshToken.isBlank()) return null
        val tokens = runCatching {
            client.post {
                url(fullUrl(ApiConfig.Endpoints.REFRESH))
                contentType(ContentType.Application.Json)
                setBody(mapOf("refreshToken" to refreshToken))
            }.body<TokenPairDto>()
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
            bearer {
                loadTokens {
                    session.accessToken()?.takeIf { it.isNotBlank() }?.let { access ->
                        BearerTokens(access, session.refreshToken().orEmpty())
                    }
                }
                refreshTokens {
                    val tokens = refresher.refresh(oldTokens?.refreshToken ?: session.refreshToken().orEmpty())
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
                    )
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
