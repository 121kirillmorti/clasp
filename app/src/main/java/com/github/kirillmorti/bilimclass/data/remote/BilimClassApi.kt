/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Thin API wrapper. Paths recovered from public SPA bundles; no account access.
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.data.remote

import com.github.kirillmorti.bilimclass.data.local.secure.SessionManager
import com.github.kirillmorti.bilimclass.data.remote.dto.LoginRequestDto
import com.github.kirillmorti.bilimclass.data.remote.dto.LoginResponseDto
import com.github.kirillmorti.bilimclass.data.remote.dto.MarksResponseDto
import com.github.kirillmorti.bilimclass.data.remote.dto.ScheduleDayDto
import com.github.kirillmorti.bilimclass.data.remote.dto.ScheduleResponseDto
import com.github.kirillmorti.bilimclass.data.remote.dto.UserDto
import com.github.kirillmorti.bilimclass.data.remote.dto.asFlexibleString
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

private val SERVER_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")

interface BilimClassApi {
    /** Возвращает ответ и Set-Cookie (если сервер использует cookie-сессию). */
    suspend fun login(request: LoginRequestDto): Pair<LoginResponseDto, String?>
    suspend fun schedule(from: String, to: String): ScheduleResponseDto
    suspend fun marks(from: String, to: String): MarksResponseDto
    suspend fun profile(): UserDto?
}

class BilimClassApiImpl(
    private val authClient: HttpClient,
    private val plainClient: HttpClient,
    private val session: SessionManager,
) : BilimClassApi {

    /** POST /api/v2/os/login; X-Mathrix = UUID из cookie `gmtx`, как в SPA. */
    override suspend fun login(request: LoginRequestDto): Pair<LoginResponseDto, String?> {
        val response = plainClient.post {
            url(loginUrl(ApiConfig.Endpoints.LOGIN))
            header("Accept", "application/json")
            header("X-Mathrix", session.ensureMathrixId())
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        val cookie = response.headers["Set-Cookie"]
        val body = parseJson<LoginResponseDto>(response)
        applyLoginResult(body, cookie)
        return body to cookie
    }

    /**
     * Расписание ученика/родителя. Сервер отдаёт не диапазон, а неделю по дате,
     * поэтому проходим по неделям и склеиваем дни.
     */
    override suspend fun schedule(from: String, to: String): ScheduleResponseDto {
        val days = mutableListOf<ScheduleDayDto>()
        var lastError: Throwable? = null
        var ok = 0
        weekDates(from, to).forEach { date ->
            runCatching {
                val path = if (session.isParent()) {
                    ApiConfig.Endpoints.SCHEDULE_PARENT
                } else {
                    ApiConfig.Endpoints.SCHEDULE
                }
                parseJson<ScheduleResponseDto>(
                    authClient.get {
                        url(fullUrl(path))
                        session.schoolId()?.let { parameter("schoolId", it) }
                        parameter("eduYear", session.eduYear() ?: currentEduYear())
                        session.studentSchoolUuid()?.let { parameter("studentSchoolUuid", it) }
                        session.studentUserId()?.let { parameter("studentUserId", it) }
                        parameter("date", date)
                        session.groupId()?.let { parameter("groupId", it) }
                    },
                )
            }
                .onSuccess { ok++; it.pickDays().let(days::addAll) }
                .onFailure { e -> lastError = e }
        }
        if (ok == 0) {
            throw (lastError ?: IllegalStateException("Расписание: сервер не вернул ни одной недели"))
        }
        return ScheduleResponseDto(days = days)
    }

    /**
     * Оценки приходят с journal-service с заголовком external: 1 и Bearer-токеном.
     * При ошибке конкретной недели просто пропускаем её — офлайн-кэш остаётся.
     */
    override suspend fun marks(from: String, to: String): MarksResponseDto {
        val all = LinkedHashMap<String, com.github.kirillmorti.bilimclass.data.remote.dto.MarkEntryDto>()
        var lastError: Throwable? = null
        var ok = 0
        weekDates(from, to).forEach { date ->
            runCatching {
                val token = session.chatToken()?.takeIf { it.isNotBlank() } ?: session.accessToken().orEmpty()
                parseJson<MarksResponseDto>(
                    plainClient.get {
                        url(marksUrl(ApiConfig.Endpoints.MARKS))
                        header("external", "1")
                        header("Authorization", "Bearer $token")
                        session.studentUserId()?.let { parameter("userId", it) }
                            ?: session.userId()?.let { parameter("userId", it) }
                        session.studentGroupUuid()?.let { parameter("studentGroupUuid", it) }
                        parameter("date", date)
                    },
                )
            }
                .onSuccess { ok++; it.pickMarks().let(all::putAll) }
                .onFailure { e -> lastError = e }
        }
        if (ok == 0) {
            throw (lastError ?: IllegalStateException("Оценки: сервер не вернул ни одной недели"))
        }
        return MarksResponseDto(marks = all)
    }

    override suspend fun profile(): UserDto? = runCatching {
        val response = authClient.get {
            url(fullUrl(ApiConfig.Endpoints.PROFILE))
            session.schoolId()?.let { parameter("schoolId", it) }
            session.userId()?.let { parameter("userId", it) }
            session.groupId()?.let { parameter("groupId", it) }
        }
        val raw = response.bodyAsText()
        val root = AppJson.decodeFromString<kotlinx.serialization.json.JsonObject>(raw)
        val data = root["data"] ?: root
        AppJson.decodeFromJsonElement(UserDto.serializer(), data)
    }.getOrNull()

    /**
     * Ktor не должен пытаться декодировать HTML как DTO: сначала проверяем статус
     * и Content-Type, затем уже сериализуем. Это даёт понятную ошибку в UI.
     */
    private suspend inline fun <reified T> parseJson(response: HttpResponse): T {
        val raw = response.bodyAsText()
        val preview = raw.replace(Regex("\\s+"), " ").take(160)
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value} (${response.status.description}): $preview")
        }
        val type = response.contentType()
        if (type?.match(ContentType.Application.Json) != true) {
            throw IllegalStateException(
                "Ожидался JSON, но сервер вернул ${type?.toString() ?: "без Content-Type"}: $preview",
            )
        }
        return AppJson.decodeFromString<T>(raw)
    }

    private fun applyLoginResult(body: LoginResponseDto, setCookie: String?) {
        val access = body.effectiveAccess()
        val refresh = body.effectiveRefresh()
        val expiresAt = body.expiresSeconds() ?: parseExpiry(body.exp_time.asFlexibleString())
        session.saveTokens(access, refresh, expiresAt)
        session.saveCookieFromHeader(setCookie)

        val user = body.effectiveUser()
        session.saveLogin(user?.displayLogin())
        session.saveContext(
            role = user?.roleName(),
            schoolId = user?.schoolId(),
            groupId = user?.groupId(),
            eduYear = user?.eduYearValue(),
            userId = user?.userId(),
            studentUserId = user?.studentUserId(),
            studentSchoolUuid = user?.studentSchoolUuid(),
            studentGroupUuid = user?.studentGroupUuid(),
            chatToken = user?.chatTokenValue(),
        )
        session.saveProfile(
            displayName = user?.displayName(),
            schoolName = user?.schoolNameValue(),
            className = user?.groupNameValue(),
        )
    }

    /** Даты недель в формате, который ждёт сервер (dd.MM.yyyy). */
    private fun parseServerDate(raw: String): LocalDate? =
        runCatching { LocalDate.parse(raw, SERVER_DATE) }.getOrNull()
            ?: runCatching { LocalDate.parse(raw) }.getOrNull()

    private fun weekDates(from: String, to: String): List<String> {
        val start = parseServerDate(from) ?: return listOf(from)
        val end = parseServerDate(to) ?: start
        if (end.isBefore(start)) return listOf(start.format(SERVER_DATE))
        val result = mutableListOf<String>()
        var cursor = start
        while (!cursor.isAfter(end)) {
            result += cursor.format(SERVER_DATE)
            cursor = cursor.plusWeeks(1)
        }
        return result
    }

    private fun currentEduYear(): String {
        val now = LocalDate.now()
        return if (now.monthValue >= 8) "${now.year}/${now.year + 1}" else "${now.year - 1}/${now.year}"
    }

    private fun parseExpiry(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        raw.toLongOrNull()?.let { return System.currentTimeMillis() + it * 1000 }
        return runCatching { Instant.parse(raw).toEpochMilli() }
            .getOrElse { runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull() }
    }
}
