/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * DTOs mirror the observed bilimclass.kz JSON shapes. All fields are nullable/defaulted:
 * missing or malformed fields never crash the app. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.remote.dto

import com.github.kirillmorti.bilimclass.data.remote.AppJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Число может прийти как 5, "5" или "4,5" — парсим максимально либерально. */
fun JsonElement?.asFlexibleDouble(): Double? = when (this) {
    null, JsonNull -> null
    is JsonPrimitive -> content.replace(',', '.').toDoubleOrNull()
    is JsonObject -> this["value"]?.asFlexibleDouble() ?: this["mark"]?.asFlexibleDouble()
    else -> null
}

fun JsonElement?.asFlexibleString(): String? = when (this) {
    null, JsonNull -> null
    is JsonPrimitive -> content.takeIf { it.isNotBlank() && it != "null" }
    else -> null
}

/** Чтение поля вложенного объекта без привязки к его типу. */
fun JsonElement?.field(name: String): JsonElement? = (this as? JsonObject)?.get(name)

/** Первый строковый элемент массива (например, studentGroupUuids). */
fun JsonElement?.firstArrayString(): String? = (this as? JsonArray)?.firstOrNull()?.asFlexibleString()

/** Сервер часто кладёт текст внутрь объекта: {"label": "...", ...}. */
fun JsonElement?.asTextValue(): String? = asFlexibleString()
    ?: field("label").asFlexibleString()
    ?: field("name").asFlexibleString()
    ?: field("title").asFlexibleString()
    ?: field("text").asFlexibleString()
    ?: field("value").asFlexibleString()
    ?: field("body").asFlexibleString()
    ?: field("content").asFlexibleString()
    ?: field("comment").asFlexibleString()

/** Тело логина из VLandingPage: fetchLogin({login, password, captchaToken}). */
@Serializable
data class LoginRequestDto(
    val login: String? = null,
    val password: String? = null,
    /**
     * Cloudflare Turnstile: SPA кладёт токен в поле `cf-turnstile-response`.
     * Без него API отвечает 412 captcha_failed.
     */
    @kotlinx.serialization.SerialName("cf-turnstile-response")
    val turnstileResponse: String? = null,
)

/**
 * Ответ логина. Все скалярные поля — JsonElement: сервер может прислать число
 * строкой, объект вместо строки или null. Ни один такой вариант не должен ронять вход.
 */
@Serializable
data class LoginResponseDto(
    val success: Boolean? = null,
    val token: JsonElement? = null,
    val accessToken: JsonElement? = null,
    val access_token: JsonElement? = null,
    val refreshToken: JsonElement? = null,
    val refresh_token: JsonElement? = null,
    val expiresIn: JsonElement? = null,
    val expires_in: JsonElement? = null,
    val exp_time: JsonElement? = null,
    val hash: JsonElement? = null,
    val twoFactorHash: JsonElement? = null,
    val detail: JsonElement? = null,
    val error: JsonElement? = null,
    val message: JsonElement? = null,
    val user: UserDto? = null,
    val user_info: UserDto? = null,
) {
    fun effectiveUser(): UserDto? = user_info ?: user
    fun effectiveAccess(): String? =
        access_token.asFlexibleString() ?: accessToken.asFlexibleString() ?: token.asFlexibleString()

    fun effectiveRefresh(): String? = refresh_token.asFlexibleString() ?: refreshToken.asFlexibleString()
    fun errorText(): String? =
        error.asFlexibleString() ?: message.asFlexibleString() ?: detail.asFlexibleString()

    fun expiresSeconds(): Long? =
        expiresIn.asFlexibleDouble()?.toLong() ?: expires_in.asFlexibleDouble()?.toLong()
}

/**
 * user_info от сервера содержит вложенные объекты school, group, studentInfo и т.д.
 * Поэтому ВСЕ поля объявлены как JsonElement, а нужные значения достаются вручную.
 */
@Serializable
data class UserDto(
    val id: JsonElement? = null,
    val userId: JsonElement? = null,
    val fio: JsonElement? = null,
    val name: JsonElement? = null,
    val firstname: JsonElement? = null,
    val surname: JsonElement? = null,
    val lastname: JsonElement? = null,
    val login: JsonElement? = null,
    val role: JsonElement? = null,
    val school: JsonElement? = null,
    val className: JsonElement? = null,
    val apiVersion: JsonElement? = null,
    val schoolId: JsonElement? = null,
    val school_id: JsonElement? = null,
    val groupId: JsonElement? = null,
    val group_id: JsonElement? = null,
    val group: JsonElement? = null,
    val eduYear: JsonElement? = null,
    val studentUserId: JsonElement? = null,
    val studentSchoolUuid: JsonElement? = null,
    val studentGroupUuid: JsonElement? = null,
    val studentGroupUuids: JsonElement? = null,
    val chatToken: JsonElement? = null,
    // Вложенные формы user_info
    val user: UserDto? = null,
    val studentInfo: UserDto? = null,
) {
    private fun str(vararg values: JsonElement?): String? =
        values.firstNotNullOfOrNull { it.asFlexibleString() }

    private fun firstText(vararg values: String?): String? =
        values.firstOrNull { !it.isNullOrBlank() }

    fun roleName(): String? = firstText(str(role), user?.roleName(), studentInfo?.roleName())

    fun displayLogin(): String? =
        firstText(str(login, name, fio), user?.displayLogin(), studentInfo?.displayLogin())

    fun eduYearValue(): String? =
        firstText(
            // В user_info год лежит в school.eduYears[] с флагом isCurrent, а не в отдельном поле.
            currentEduYear(school.field("eduYears")),
            str(eduYear, school.field("eduYear")),
            user?.eduYearValue(),
            studentInfo?.eduYearValue(),
        )

    private fun currentEduYear(years: JsonElement?): String? = (years as? JsonArray)
        ?.firstOrNull { it.field("isCurrent").asFlexibleString() in setOf("true", "1") }
        .field("eduYear")
        .asFlexibleString()

    /** Все учебные группы ученика: подгруппы (языки, информатика) ведутся в отдельных журналах. */
    fun allStudentGroupUuids(): List<String> = buildList {
        studentGroupUuid()?.let(::add)
        (studentGroupUuids as? JsonArray)?.forEach { item -> item.asFlexibleString()?.let(::add) }
        user?.allStudentGroupUuids()?.let(::addAll)
        studentInfo?.allStudentGroupUuids()?.let(::addAll)
    }.distinct()

    fun schoolId(): String? = firstText(
        str(
            schoolId,
            school_id,
            school.field("schoolId"),
            school.field("schoolld"),
            school.field("id"),
            school.field("school_id"),
            school.field("schoolUuid"),
        ),
        user?.schoolId(),
        studentInfo?.schoolId(),
    )

    fun groupId(): String? = firstText(
        str(groupId, group_id, group.field("groupId"), group.field("id"), group.field("group_id")),
        user?.groupId(),
        studentInfo?.groupId(),
    )

    fun userId(): String? =
        firstText(str(userId, id), user?.userId(), studentInfo?.userId())

    fun studentUserId(): String? =
        firstText(str(studentUserId), studentInfo?.userId(), user?.studentUserId())

    fun studentSchoolUuid(): String? = firstText(
        str(studentSchoolUuid, school.field("studentSchoolUuid")),
        studentInfo?.studentSchoolUuid(),
        user?.studentSchoolUuid(),
    )

    fun studentGroupUuid(): String? = firstText(
        str(studentGroupUuid, group.field("studentGroupUuid"), group.field("uuid")),
        studentGroupUuids.firstArrayString(),
        studentInfo?.studentGroupUuid(),
        user?.studentGroupUuid(),
    )

    fun chatTokenValue(): String? = firstText(
        str(chatToken, group.field("chatToken")),
        user?.chatTokenValue(),
        studentInfo?.chatTokenValue(),
    )

    fun firstNameValue(): String? = firstText(
        str(firstname, name),
        user?.firstNameValue(),
        studentInfo?.firstNameValue(),
    )

    fun surnameValue(): String? = firstText(
        str(surname),
        user?.surnameValue(),
        studentInfo?.surnameValue(),
    )

    fun lastNameValue(): String? = firstText(
        str(lastname),
        user?.lastNameValue(),
        studentInfo?.lastNameValue(),
    )

    fun displayName(): String? = firstText(
        str(fio),
        user?.displayName(),
        studentInfo?.displayName(),
    ) ?: listOfNotNull(firstNameValue(), surnameValue()).joinToString(" ").takeIf { it.isNotBlank() }

    fun schoolNameValue(): String? = firstText(
        school.field("name").asFlexibleString(),
        str(schoolId).let { null },
        user?.schoolNameValue(),
        studentInfo?.schoolNameValue(),
    )

    fun groupNameValue(): String? = firstText(
        group.field("name").asFlexibleString(),
        str(className),
        user?.groupNameValue(),
        studentInfo?.groupNameValue(),
    )
}

@Serializable
data class TokenPairDto(
    val access: JsonElement? = null,
    val access_token: JsonElement? = null,
    val token: JsonElement? = null,
    val refresh: JsonElement? = null,
    val refresh_token: JsonElement? = null,
    val rToken: JsonElement? = null,
    val expiresAt: JsonElement? = null,
    val exp_time: JsonElement? = null,
) {
    fun effectiveAccess(): String? =
        access.asFlexibleString() ?: access_token.asFlexibleString() ?: token.asFlexibleString()

    fun effectiveRefresh(): String? =
        refresh.asFlexibleString() ?: refresh_token.asFlexibleString() ?: rToken.asFlexibleString()

    fun expiresSeconds(): Long? =
        expiresAt.asFlexibleDouble()?.toLong() ?: exp_time.asFlexibleDouble()?.toLong()
}

@Serializable
data class ScheduleResponseDto(
    val days: List<ScheduleDayDto>? = null,
    val schedule: List<ScheduleDayDto>? = null,
    val data: ScheduleDataDto? = null,
    val success: Boolean? = null,
    val message: String? = null,
) {
    /** Сервер иногда кладёт дни на верхний уровень, иногда — внутрь data. */
    fun pickDays(): List<ScheduleDayDto> = days ?: schedule ?: data?.days ?: data?.schedule ?: emptyList()
}

@Serializable
data class ScheduleDataDto(
    val days: List<ScheduleDayDto>? = null,
    val schedule: List<ScheduleDayDto>? = null,
    val lessons: List<ScheduleDayDto>? = null,
)

@Serializable
data class ScheduleDayDto(
    val date: JsonElement? = null,
    val dateFormat: String? = null,
    val day: String? = null,
    val dayDate: String? = null,
    val schedule: List<LessonDto>? = null,
    val subjects: List<LessonDto>? = null,
    val lessons: List<LessonDto>? = null,
) {
    fun pickLessons(): List<LessonDto> = schedule ?: subjects ?: lessons ?: emptyList()
    fun pickDate(): String? = dateFormat ?: day ?: dayDate ?: date.asFlexibleString()
}

@Serializable
data class LessonDto(
    val scheduleUuid: String? = null,
    val uuid: String? = null,
    val id: JsonElement? = null,
    val subjectId: JsonElement? = null,
    val label: String? = null,
    val name: String? = null,
    val subject: JsonElement? = null,
    val type: String? = null,
    val lessonType: String? = null,
    val sMaxScore: JsonElement? = null,
    val maxScore: JsonElement? = null,
    val theme: JsonElement? = null,
    val topic: JsonElement? = null,
    val teacherFio: JsonElement? = null,
    val teacher: JsonElement? = null,
    val timeslot: JsonElement? = null,
    /** Раздел расписания кладёт время сюда: {"label","timeStart","timeEnd"}. */
    val time: JsonElement? = null,
    val timeStart: JsonElement? = null,
    val timeEnd: JsonElement? = null,
    val homeworkUuid: String? = null,
    val cabinet: JsonElement? = null,
    val room: JsonElement? = null,
    val homeworkBody: JsonElement? = null,
    val homework: JsonElement? = null,
    val hasFiles: Boolean? = null,
    val hasBooks: Boolean? = null,
) {
    fun stableUuid(): String = scheduleUuid ?: uuid ?: id.asFlexibleString().orEmpty()
    fun subjectIdString(): String? = subjectId.asFlexibleString()
        ?: subject.field("subjectId").asFlexibleString()
        ?: subject.field("id").asFlexibleString()

    fun maxScoreDouble(): Double? = sMaxScore.asFlexibleDouble() ?: maxScore.asFlexibleDouble()
    fun title(): String = label
        ?: name
        ?: subject.asTextValue()
        ?: subject.field("label").asFlexibleString()
        ?: subject.field("name").asFlexibleString()
        ?: subject.field("subjectName").asFlexibleString()
        ?: subject.field("title").asFlexibleString()
        ?: ""

    fun themeText(): String? = theme.asTextValue() ?: topic.asTextValue()
    fun teacherText(): String? = teacherFio.asTextValue() ?: teacher.asTextValue()
    fun cabinetText(): String? = cabinet.asTextValue() ?: room.asTextValue()
    fun homeworkText(): String? = homeworkBody.asTextValue() ?: homework.asTextValue()
    fun filesPresent(): Boolean = hasFiles == true || homework.field("hasFiles").asFlexibleString() == "true"
    fun booksPresent(): Boolean = hasBooks == true || homework.field("hasBooks").asFlexibleString() == "true"
    fun timeStartText(): String? = timeStart.asTextValue() ?: time.field("timeStart").asFlexibleString()
    fun timeEndText(): String? = timeEnd.asTextValue() ?: time.field("timeEnd").asFlexibleString()
    fun timeslotOrNull(): String? = (timeslot.asTextValue() ?: time.field("label").asFlexibleString())?.takeIf { it.isNotBlank() }
}

/** Внутри блока оценки: mark (число | null), markMax, markType, subjectId, comment. */
@Serializable
data class MarkBlockDto(
    val mark: JsonElement? = null,
    val value: JsonElement? = null,
    val markMax: JsonElement? = null,
    val max: JsonElement? = null,
    val markType: String? = null,
    val type: String? = null,
    val subjectId: JsonElement? = null,
    val comment: String? = null,
    val formattedScore: String? = null,
) {
    fun number(): Double? = mark.asFlexibleDouble() ?: value.asFlexibleDouble()
    fun maxNumber(): Double? = markMax.asFlexibleDouble() ?: max.asFlexibleDouble()
}

/**
 * Оценки приходят словарём: ключ — scheduleUuid урока. Значение может содержать
 * как плоские поля, так вложенные блоки sor/soch/po — поддерживаем оба варианта.
 */
@Serializable
data class MarkEntryDto(
    val scheduleUuid: String? = null,
    val uuid: String? = null,
    val attendance: String? = null,
    val formattedScore: JsonElement? = null,
    val score: JsonElement? = null,
    val sor: MarkBlockDto? = null,
    val soch: MarkBlockDto? = null,
    val po: MarkBlockDto? = null,
    val regular: MarkBlockDto? = null,
    // плоский вариант
    val mark: JsonElement? = null,
    val markMax: JsonElement? = null,
    val markType: String? = null,
    val subjectId: JsonElement? = null,
    val comment: String? = null,
    val commentText: String? = null,
) {
    fun stableUuid(): String? = scheduleUuid ?: uuid
    fun effectiveComment(): String? = comment ?: commentText ?: formattedScore.field("comment").asFlexibleString()

    /** formattedScore у сервера — объект с mark/markMax/subjectId/comment. */
    fun formattedBlock(): MarkBlockDto? = (formattedScore as? JsonObject)?.let { obj ->
        MarkBlockDto(
            mark = obj["mark"],
            markMax = obj["markMax"],
            markType = obj["markType"]?.asFlexibleString(),
            subjectId = obj["subjectId"],
            comment = obj["comment"]?.asFlexibleString(),
        )
    }
}

@Serializable
data class MarksResponseDto(
    val marks: Map<String, MarkEntryDto>? = null,
    val attendance: Map<String, MarkEntryDto>? = null,
    val grades: Map<String, MarkEntryDto>? = null,
    val data: JsonElement? = null,
    val success: Boolean? = null,
) {
    /** Объединяем все словари: сервер может дублировать данные в нескольких полях. */
    fun pickMarks(): Map<String, MarkEntryDto> = buildMap {
        val nested = (data as? JsonObject)?.let { obj ->
            buildMap {
                // основной случай: {"data": {"<scheduleUuid>": {...}, ...}}
                runCatching {
                    AppJson.decodeFromString<Map<String, MarkEntryDto>>(obj.toString())
                }.getOrNull()?.let { putAll(it) }

                // запасные вложенные формы
                listOf("marks", "grades", "diary", "data").forEach { key ->
                    obj[key]?.let { element ->
                        runCatching {
                            AppJson.decodeFromString<Map<String, MarkEntryDto>>(element.toString())
                        }.getOrNull()?.let { putAll(it) }
                    }
                }
            }
        }
        listOfNotNull(marks, attendance, grades, nested).forEach { map ->
            map.forEach { (key, value) ->
                val normalizedKey = value.stableUuid()?.takeIf { it.isNotBlank() } ?: key
                put(normalizedKey, value)
            }
        }
    }
}

@Serializable
data class MarksDataDto(
    val marks: Map<String, MarkEntryDto>? = null,
    val grades: Map<String, MarkEntryDto>? = null,
)

@Serializable
data class EmptyResponseDto(
    val success: Boolean? = null,
    val message: String? = null,
)
