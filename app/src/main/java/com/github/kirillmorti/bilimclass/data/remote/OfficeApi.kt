/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Кабинет ученика: ведомости, домашка, чаты, класс, сеансы, новости.
 */
package com.github.kirillmorti.bilimclass.data.remote

import com.github.kirillmorti.bilimclass.domain.model.Lesson
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.github.kirillmorti.bilimclass.data.local.secure.SessionManager
import com.github.kirillmorti.bilimclass.data.local.secure.eduYearOf
import com.github.kirillmorti.bilimclass.data.remote.dto.asFlexibleDouble
import com.github.kirillmorti.bilimclass.data.remote.dto.asFlexibleString
import com.github.kirillmorti.bilimclass.data.remote.dto.asTextValue
import com.github.kirillmorti.bilimclass.data.remote.dto.field
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

data class QuarterInfo(val number: Int, val start: String?, val end: String?, val current: Boolean)
data class QuarterGrade(val subject: String, val score: String?, val lessons: Int, val summative: Int)
data class YearGrade(
    val subject: String,
    val quarters: List<String?>,
    val year: String?,
    val exam: String?,
    val final: String?,
    val missed: Int,
    val missedSick: Int,
    val missedNoReason: Int,
)
data class HomeworkItem(
    val uuid: String?,
    val subject: String,
    val date: String?,
    val body: String,
    val hasFiles: Boolean,
)
data class HomeworkMonth(val title: String, val items: List<HomeworkItem>)
data class RemoteFile(val name: String, val url: String)
data class ChatInfo(val name: String, val lastText: String?, val lastAt: String?, val unread: Int)
data class ChatsInfo(val chats: List<ChatInfo>, val contacts: List<String>)
data class PersonInfo(val name: String, val detail: String?)
data class SchoolInfo(val groups: List<String>, val parents: List<PersonInfo>, val children: List<PersonInfo>)
data class SessionRow(
    val device: String,
    val browser: String?,
    val ip: String?,
    val opened: String?,
    val closed: String?,
    val current: Boolean,
)
data class SessionsInfo(val active: List<SessionRow>, val ended: List<SessionRow>, val needPasswordChange: Boolean)
data class NewsItem(val title: String, val preview: String?, val date: String?, val source: String?, val link: String?)

private fun JsonElement?.items(): List<JsonElement> = (this as? JsonArray)?.toList().orEmpty()
private fun JsonElement?.str(name: String): String? = field(name).asTextValue()
private fun JsonElement?.int(name: String): Int = field(name).asFlexibleDouble()?.toInt() ?: 0
private fun JsonElement?.flag(name: String): Boolean = field(name).asFlexibleString() in setOf("true", "1")

/** Разбор отделён от сети и ничего не требует от полей: лишнее пропускаем, недостающее — null. */
internal object OfficeParser {
    fun periods(data: JsonElement?): List<QuarterInfo> = data.field("periods").items()
        .filter { it.str("periodType").let { type -> type == null || type == "quarter" } }
        .mapNotNull { item ->
            val number = item.int("period").takeIf { it > 0 } ?: return@mapNotNull null
            QuarterInfo(number, item.str("periodStart"), item.str("periodEnd"), item.flag("isCurrent"))
        }
        .distinctBy { it.number }

    fun quarter(data: JsonElement?): List<QuarterGrade> = data.items().mapNotNull { item ->
        val schedules = item.field("schedules").items()
        QuarterGrade(
            subject = item.str("subjectName") ?: return@mapNotNull null,
            score = item.str("finalScore"),
            lessons = schedules.size,
            summative = schedules.count { it.str("type")?.lowercase() in setOf("sor", "soch") },
        )
    }

    fun year(data: JsonElement?): List<YearGrade> = data.field("rows").items().mapNotNull { row ->
        val quarters = row.field("attestations")
        val scores = row.field("yearScores")
        val missed = row.field("attendances")
        YearGrade(
            subject = row.str("subjectName") ?: return@mapNotNull null,
            quarters = (1..4).map { quarters.str("quarter$it") },
            year = scores.str("yearScore"),
            exam = scores.str("examScore"),
            final = scores.str("finalScore"),
            missed = missed.int("totalMissCount"),
            missedSick = missed.int("missingBySick"),
            missedNoReason = missed.int("missingWithoutReason"),
        )
    }

    fun homework(data: JsonElement?): List<HomeworkMonth> = data.items().map { month ->
        HomeworkMonth(
            title = month.str("month").orEmpty(),
            items = month.field("homeworks").items().map { item ->
                HomeworkItem(
                    uuid = item.str("uuid"),
                    subject = item.str("subjectName").orEmpty(),
                    date = item.str("date"),
                    body = item.str("body").orEmpty(),
                    hasFiles = item.flag("hasFiles"),
                )
            },
        )
    }.filter { it.items.isNotEmpty() }

    /** Открываем только https: ссылка приходит с сервера и уходит в браузер. */
    fun files(data: JsonElement?): List<RemoteFile> = data.field("files").items().mapNotNull { file ->
        val url = (file.str("link") ?: file.str("downloadUrl") ?: file.str("url"))
            ?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
        val name = file.str("name") ?: url.substringBefore('?').substringAfterLast('/')
        val extension = file.str("extension").orEmpty().trimStart('.')
        val full = if (extension.isEmpty() || name.endsWith(".$extension", ignoreCase = true)) name else "$name.$extension"
        RemoteFile(full, url)
    }

    fun chats(data: JsonElement?): List<ChatInfo> = data.items().mapNotNull { chat ->
        val last = chat.field("lastMessage")
        ChatInfo(
            name = chat.str("name") ?: return@mapNotNull null,
            lastText = last.str("text"),
            lastAt = last.str("createdAt")?.take(16)?.replace('T', ' '),
            unread = chat.int("unreadCount"),
        )
    }

    fun parents(data: JsonElement?): List<PersonInfo> = data.items().mapNotNull { item ->
        PersonInfo(item.str("name") ?: return@mapNotNull null, item.str("phone"))
    }

    fun children(data: JsonElement?): List<PersonInfo> =
        (data.field("children") ?: data).items().mapNotNull { child ->
            val name = child.str("fullname") ?: child.str("fio")
                ?: listOfNotNull(child.str("surname"), child.str("firstname") ?: child.str("name"))
                    .joinToString(" ").takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            PersonInfo(name, child.str("group") ?: child.str("groupName"))
        }

    fun sessions(data: JsonElement?): List<SessionRow> {
        val currentId = data.str("currentSessionId")
        fun moment(element: JsonElement?): String? =
            listOfNotNull(element.str("additional"), element.field("label").asFlexibleString())
                .joinToString(" ").takeIf { it.isNotBlank() }
        return data.field("rows").items().map { row ->
            SessionRow(
                device = listOfNotNull(row.field("device").str("type"), row.field("device").str("os"))
                    .joinToString(" · ").ifBlank { "—" },
                browser = row.str("info"),
                ip = row.str("ip"),
                opened = moment(row.field("time")),
                closed = moment(row.field("exitTime")),
                current = currentId != null && row.str("id") == currentId,
            )
        }
    }

    fun news(data: JsonElement?): List<NewsItem> = (data.field("data") ?: data).items().mapNotNull { item ->
        NewsItem(
            title = item.str("title") ?: return@mapNotNull null,
            preview = item.str("preview")?.takeIf { it.startsWith("https://") },
            date = item.str("published_at")?.take(10),
            source = item.field("origin").str("label"),
            link = (item.str("origin_link") ?: item.field("origin").str("link"))?.takeIf { it.startsWith("https://") },
        )
    }
}

class OfficeApi(
    private val authClient: HttpClient,
    private val plainClient: HttpClient,
    private val session: SessionManager,
) {
    suspend fun periods() = OfficeParser.periods(office("/diary/periods"))

    suspend fun quarter(number: Int) = OfficeParser.quarter(
        office("/diary/subjects") {
            parameter("period", number)
            parameter("periodType", "quarter")
            session.groupId()?.let { parameter("groupId", it) }
        },
    )

    suspend fun year() = OfficeParser.year(office("/diary/year"))

    suspend fun homework() = OfficeParser.homework(
        office("/homeworks/monthly/list", parentAware = true) {
            session.studentGroupUuid()?.let { parameter("studentGroupUuid", it) }
        },
    )

    suspend fun homeworkFiles(uuid: String) = OfficeParser.files(
        office("/homeworks/simple-homework/info", parentAware = true) { parameter("homeworkUuid", uuid) },
    )

    suspend fun chats(): ChatsInfo {
        val chats = OfficeParser.chats(office("/chat/personal-chats"))
        val contacts = optional { office("/chat/personal-chats-data") }.items().mapNotNull { it.str("name") }
        return ChatsInfo(chats, contacts)
    }

    suspend fun school(): SchoolInfo {
        val groups = office("/group-list", parentAware = true).items().mapNotNull { it.str("label") }
        val parents = if (session.isParent()) null else optional { office("/parent-list") }
        val children = optional { get(ApiConfig.Endpoints.CHILDREN) }
        return SchoolInfo(groups, OfficeParser.parents(parents), OfficeParser.children(children))
    }

    suspend fun sessions(): SessionsInfo {
        val active = OfficeParser.sessions(get(ApiConfig.Endpoints.ACTIVE_SESSIONS))
        val ended = OfficeParser.sessions(optional { get(ApiConfig.Endpoints.ENDED_SESSIONS) })
        val warning = optional { get(ApiConfig.Endpoints.NEED_PASS_CHANGE) }
        val need = warning.asFlexibleString() == "true" ||
            (warning as? JsonObject)?.values?.any { it.asFlexibleString() == "true" } == true
        return SessionsInfo(active, ended, need)
    }

    suspend fun news() = OfficeParser.news(get(ApiConfig.Endpoints.NEWS, client = plainClient, withStudent = false))

    /** Второстепенная часть экрана: её сбой не должен прятать основную. */
    private suspend fun optional(block: suspend () -> JsonElement?): JsonElement? =
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private suspend fun office(
        path: String,
        parentAware: Boolean = false,
        extra: HttpRequestBuilder.() -> Unit = {},
    ): JsonElement? {
        val root = if (parentAware && session.isParent()) ApiConfig.Endpoints.OFFICE_PARENT else ApiConfig.Endpoints.OFFICE
        return get(root + path, extra = extra)
    }

    private suspend fun get(
        path: String,
        client: HttpClient = authClient,
        withStudent: Boolean = true,
        extra: HttpRequestBuilder.() -> Unit = {},
    ): JsonElement? {
        val response = client.get {
            url(fullUrl(path))
            parameter("eduYear", session.eduYear() ?: eduYearOf(LocalDate.now()))
            if (withStudent) {
                session.schoolId()?.let { parameter("schoolId", it) }
                if (session.isParent()) session.studentUserId()?.let { parameter("studentUserId", it) }
            }
            extra()
        }
        if (!response.status.isSuccess()) throw IllegalStateException("HTTP ${response.status.value}")
        val root = AppJson.parseToJsonElement(response.bodyAsText())
        return if (root is JsonObject) root["data"] else root
    }
}

/** Домашка из уже загруженного расписания: сначала ближайшие месяцы и дни. */
internal fun homeworkFromLessons(lessons: List<Lesson>, today: LocalDate): List<HomeworkMonth> = lessons
    .filter { !it.custom && !it.homework.isNullOrBlank() && it.date != null && it.date <= today.plusWeeks(2) }
    .sortedWith(compareByDescending<Lesson> { it.date }.thenBy { it.timeStart })
    .groupBy { YearMonth.from(it.date) }
    .map { (month, items) ->
        val title = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()))
        HomeworkMonth(
            title = title.replaceFirstChar { it.titlecase() },
            items = items.map { HomeworkItem(null, it.title, it.date?.format(DAY_FORMAT), it.homework.orEmpty(), false) },
        )
    }

private val DAY_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy")
