/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Thin API wrapper. Paths recovered from public SPA bundles; no account access.
 * Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.remote

import com.github.kirillmorti.bilimclass.data.local.secure.SessionManager
import com.github.kirillmorti.bilimclass.data.local.secure.eduYearOf
import com.github.kirillmorti.bilimclass.data.remote.dto.LoginRequestDto
import com.github.kirillmorti.bilimclass.data.remote.dto.LoginResponseDto
import com.github.kirillmorti.bilimclass.data.remote.dto.MarkEntryDto
import com.github.kirillmorti.bilimclass.data.remote.dto.MarksResponseDto
import com.github.kirillmorti.bilimclass.data.remote.dto.ScheduleDayDto
import com.github.kirillmorti.bilimclass.data.remote.dto.ScheduleResponseDto
import com.github.kirillmorti.bilimclass.data.remote.dto.UserDto
import com.github.kirillmorti.bilimclass.data.remote.dto.asFlexibleString
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

private val SERVER_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private const val MAX_PARALLEL = 4

/** Проставляет дням дневника даты по порядку, начиная с понедельника. */
internal fun List<ScheduleDayDto>.withDatesFrom(monday: LocalDate): List<ScheduleDayDto> =
    take(7).mapIndexed { index, day -> day.copy(dateFormat = monday.plusDays(index.toLong()).format(SERVER_DATE)) }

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
     * поэтому проходим по неделям (не больше [MAX_PARALLEL] запросов сразу) и склеиваем дни.
     *
     * Если неделя пришла пустой или с ошибкой, для ближайших недель пробуем дневник:
     * там те же уроки, и он часто отвечает, когда раздел расписания молчит.
     */
    override suspend fun schedule(from: String, to: String): ScheduleResponseDto {
        val today = LocalDate.now()
        val results = eachWeek(from, to) { monday ->
            runCatching {
                val primary = runCatching { scheduleWeek(monday) }
                val days = primary.getOrNull().orEmpty()
                val nearby = !monday.isBefore(today.minusWeeks(1)) && !monday.isAfter(today.plusWeeks(1))
                if (days.any { it.pickLessons().isNotEmpty() } || !nearby) {
                    primary.getOrThrow()
                } else {
                    val diary = runCatching { diaryWeek(monday) }.getOrNull().orEmpty()
                    if (diary.any { it.pickLessons().isNotEmpty() }) diary else primary.getOrThrow()
                }
            }
        }
        if (results.none { it.isSuccess }) {
            throw results.firstNotNullOfOrNull { it.exceptionOrNull() }
                ?: IllegalStateException("Расписание: сервер не вернул ни одной недели")
        }
        return ScheduleResponseDto(days = results.flatMap { it.getOrNull().orEmpty() })
    }

    private suspend fun scheduleWeek(monday: LocalDate): List<ScheduleDayDto> {
        val path = if (session.isParent()) ApiConfig.Endpoints.SCHEDULE_PARENT else ApiConfig.Endpoints.SCHEDULE
        return parseJson<ScheduleResponseDto>(
            authClient.get {
                url(fullUrl(path))
                session.schoolId()?.let { parameter("schoolId", it) }
                parameter("eduYear", session.eduYear() ?: eduYearOf(LocalDate.now()))
                session.studentSchoolUuid()?.let { parameter("studentSchoolUuid", it) }
                session.studentUserId()?.let { parameter("studentUserId", it) }
                parameter("date", monday.format(SERVER_DATE))
                session.groupId()?.let { parameter("groupId", it) }
            },
        ).pickDays()
    }

    /** В дневнике у дня нет машинной даты («20 октября»), зато дни идут подряд с понедельника. */
    private suspend fun diaryWeek(monday: LocalDate): List<ScheduleDayDto> {
        val path = if (session.isParent()) ApiConfig.Endpoints.DIARY_PARENT else ApiConfig.Endpoints.DIARY
        return parseJson<ScheduleResponseDto>(
            authClient.get {
                url(fullUrl(path))
                session.schoolId()?.let { parameter("schoolId", it) }
                parameter("eduYear", session.eduYear() ?: eduYearOf(LocalDate.now()))
                session.studentUserId()?.let { parameter("studentUserId", it) }
                parameter("date", monday.format(SERVER_DATE))
                session.groupId()?.let { parameter("groupId", it) }
            },
        ).pickDays().withDatesFrom(monday)
    }

    /**
     * Оценки приходят с journal-service с заголовком external: 1 и Bearer-токеном.
     * Сначала просим весь диапазон одним запросом на каждую учебную группу, а если
     * сервер так не ответил — идём по неделям, как раньше.
     */
    override suspend fun marks(from: String, to: String): MarksResponseDto {
        val groups: List<String?> = session.studentGroupUuids().ifEmpty { listOf(null) }
        val start = parseServerDate(from)
        val end = parseServerDate(to)
        val all = LinkedHashMap<String, MarkEntryDto>()
        val failedGroups = mutableListOf<String?>()
        groups.forEach { group ->
            val ranged = if (start == null || end == null) null else runCatching {
                marksRequest(ApiConfig.Endpoints.MARKS_QUARTER, group) {
                    parameter("dateFrom", "${start}T00:00:00.000Z")
                    parameter("dateTo", "${end}T23:59:59.000Z")
                }
            }.getOrNull()
            if (ranged.isNullOrEmpty()) failedGroups += group else all.putAll(ranged)
        }
        if (failedGroups.isEmpty()) return MarksResponseDto(marks = all)

        val results = failedGroups.flatMap { group ->
            eachWeek(from, to) { monday ->
                runCatching {
                    marksRequest(ApiConfig.Endpoints.MARKS, group) {
                        parameter("date", monday.format(SERVER_DATE))
                    }
                }
            }
        }
        results.forEach { result -> result.getOrNull()?.let(all::putAll) }
        if (all.isEmpty() && results.none { it.isSuccess }) {
            throw results.firstNotNullOfOrNull { it.exceptionOrNull() }
                ?: IllegalStateException("Оценки: сервер не вернул ни одной недели")
        }
        return MarksResponseDto(marks = all)
    }

    private suspend fun marksRequest(
        path: String,
        groupUuid: String?,
        extra: HttpRequestBuilder.() -> Unit,
    ): Map<String, MarkEntryDto> {
        val token = session.chatToken()?.takeIf { it.isNotBlank() } ?: session.accessToken().orEmpty()
        return parseJson<MarksResponseDto>(
            plainClient.get {
                url(marksUrl(path))
                header("external", "1")
                header("Authorization", "Bearer $token")
                (session.studentUserId() ?: session.userId())?.let { parameter("userId", it) }
                groupUuid?.let { parameter("studentGroupUuid", it) }
                extra()
            },
        ).pickMarks()
    }

    private suspend fun <T> eachWeek(from: String, to: String, block: suspend (LocalDate) -> T): List<T> =
        coroutineScope {
            val gate = Semaphore(MAX_PARALLEL)
            weekMondays(from, to).map { monday -> async { gate.withPermit { block(monday) } } }.awaitAll()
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
            studentGroupUuids = user?.allStudentGroupUuids().orEmpty(),
        )
        session.saveProfile(
            displayName = user?.displayName(),
            schoolName = user?.schoolNameValue(),
            className = user?.groupNameValue(),
        )
    }

    private fun parseServerDate(raw: String): LocalDate? =
        runCatching { LocalDate.parse(raw, SERVER_DATE) }.getOrNull()
            ?: runCatching { LocalDate.parse(raw) }.getOrNull()

    private fun weekMondays(from: String, to: String): List<LocalDate> {
        val start = (parseServerDate(from) ?: LocalDate.now()).with(DayOfWeek.MONDAY)
        val end = parseServerDate(to) ?: start
        return generateSequence(start) { it.plusWeeks(1) }.takeWhile { !it.isAfter(end) }.toList().ifEmpty { listOf(start) }
    }

    private fun parseExpiry(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        raw.toLongOrNull()?.let { return System.currentTimeMillis() + it * 1000 }
        return runCatching { Instant.parse(raw).toEpochMilli() }
            .getOrElse { runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull() }
    }
}
