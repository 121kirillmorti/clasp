/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Encrypted session storage. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.local.secure

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.github.kirillmorti.bilimclass.domain.model.SessionInfo
import java.util.UUID

/**
 * Токены и cookie хранятся ТОЛЬко в EncryptedSharedPreferences.
 * Если шифрование недоступно, сессия живёт только в памяти процесса —
 * никаких plaintext-файлов и чужих аккаунтов на устройстве не остаётся.
 */
class SessionManager(context: Context) {
    private val securePrefs = runCatching {
        val key = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrNull()

    /** Эфемерный fallback: сбрасывается при закрытии приложения. */
    private val memory = LinkedHashMap<String, String?>()

    private fun read(key: String): String? = securePrefs?.getString(key, null) ?: memory[key]

    private fun write(key: String, value: String?) {
        val prefs = securePrefs
        if (prefs == null) {
            if (value.isNullOrBlank()) memory.remove(key) else memory[key] = value
        } else {
            prefs.edit().putString(key, value).apply()
        }
    }

    private val _expired = kotlinx.coroutines.flow.MutableStateFlow(false)
    val expired: kotlinx.coroutines.flow.StateFlow<Boolean> get() = _expired

    fun markExpired() {
        _expired.value = true
    }

    fun saveTokens(access: String?, refresh: String?, expiresAt: Long? = null) {
        _expired.value = false
        access?.takeIf { it.isNotBlank() }?.let { write(KEY_ACCESS, it) }
        refresh?.takeIf { it.isNotBlank() }?.let { write(KEY_REFRESH, it) }
        expiresAt?.let { write(KEY_EXPIRES, it.toString()) }
    }

    /** Сохраняем Set-Cookie из ответа логина, убирая атрибуты Path/Expires/HttpOnly. */
    fun saveCookieFromHeader(setCookie: String?) {
        val header = setCookie ?: return
        val cleaned = header
            .split(Regex(",(?=[^;,]+=)"))
            .map { it.substringBefore(';').trim() }
            .filter { it.contains('=') && !it.equals("null", ignoreCase = true) }
            .joinToString("; ")
        write(KEY_COOKIE, cleaned.ifBlank { null })
    }

    /** Сохраняем Cookie-заголовок как есть (значения уже без атрибутов). */
    fun saveCookieHeader(cookieHeader: String?) {
        val cleaned = cookieHeader
            ?.split(';')
            ?.mapNotNull { sanitizeCookiePair(it.trim()) }
            ?.joinToString("; ")
        write(KEY_COOKIE, cleaned?.takeIf { it.isNotBlank() })
    }

    /**
     * OkHttp в заголовке `Cookie` принимает только latin-1: кириллица и прочие
     * символы выше 0xFF выбивают каждый запрос (`Unexpected char ... in Cookie value`).
     * Пары с недопустимым значением отбрасываем, не ломая всю сессию.
     */
    private fun sanitizeCookiePair(pair: String): String? {
        val idx = pair.indexOf('=')
        if (idx <= 0) return null
        val name = pair.substring(0, idx).trim()
        if (name.isEmpty()) return null
        val value = pair.substring(idx + 1).trim()
        if (value.isEmpty()) return null
        for (c in value) {
            if (c.code < 0x21 || c.code > 0xFF) return null
        }
        return "$name=$value"
    }

    fun saveLogin(login: String?) {
        write(KEY_LOGIN, login?.takeIf { it.isNotBlank() })
    }

    /**
     * X-Mathrix — это UUID, который SPA хранит в cookie `gmtx` месяц.
     * Держим его между попытками входа, чтобы не выглядеть новой сессией каждый раз.
     */
    fun saveMathrix(value: String?) {
        write(KEY_MATHRIX, value?.takeIf { it.isNotBlank() })
    }

    fun mathrixId(): String? = read(KEY_MATHRIX)

    /** Возвращает сохранённый UUID или создаёт новый. */
    fun ensureMathrixId(): String =
        mathrixId() ?: UUID.randomUUID().toString().also { saveMathrix(it) }

    fun saveProfile(displayName: String?, schoolName: String?, className: String?) {
        write(KEY_DISPLAY_NAME, displayName?.takeIf { it.isNotBlank() })
        write(KEY_SCHOOL_NAME, schoolName?.takeIf { it.isNotBlank() })
        write(KEY_CLASS_NAME, className?.takeIf { it.isNotBlank() })
    }

    /** Контекст из user_info: без schoolId/groupId сервер не отдаст расписание и дневник. */
    fun saveContext(
        role: String?,
        schoolId: String?,
        groupId: String?,
        eduYear: String?,
        userId: String?,
        studentUserId: String?,
        studentSchoolUuid: String?,
        studentGroupUuid: String?,
        chatToken: String?,
        studentGroupUuids: List<String> = emptyList(),
    ) {
        write(KEY_ROLE, role)
        write(KEY_SCHOOL_ID, schoolId)
        write(KEY_GROUP_ID, groupId)
        write(KEY_EDU_YEAR, eduYear)
        write(KEY_USER_ID, userId)
        write(KEY_STUDENT_ID, studentUserId)
        write(KEY_STUDENT_SCHOOL_UUID, studentSchoolUuid)
        write(KEY_STUDENT_GROUP_UUID, studentGroupUuid)
        write(KEY_CHAT_TOKEN, chatToken)
        if (studentGroupUuids.isNotEmpty()) write(KEY_STUDENT_GROUP_UUIDS, studentGroupUuids.joinToString(","))
    }

    fun accessToken(): String? = read(KEY_ACCESS)
    fun refreshToken(): String? = read(KEY_REFRESH)
    fun cookieHeader(): String? = read(KEY_COOKIE)?.let { stored ->
        // Защита от записанных ранее значений с недопустимыми символами.
        stored.split(';')
            .mapNotNull { sanitizeCookiePair(it.trim()) }
            .joinToString("; ")
            .takeIf { it.isNotBlank() }
    }
    fun login(): String? = read(KEY_LOGIN)
    fun displayName(): String? = read(KEY_DISPLAY_NAME)
    fun schoolName(): String? = read(KEY_SCHOOL_NAME)
    fun className(): String? = read(KEY_CLASS_NAME)
    fun role(): String? = read(KEY_ROLE)
    fun schoolId(): String? = read(KEY_SCHOOL_ID)
    fun groupId(): String? = read(KEY_GROUP_ID)

    /**
     * Сервер принимает учебный год одним числом: 2026 = 2026/2027.
     * Старые версии сохраняли «2026/2027», поэтому нормализуем и уже записанные значения.
     */
    fun eduYear(): String? = normalizeEduYear(read(KEY_EDU_YEAR))
    fun userId(): String? = read(KEY_USER_ID)
    fun studentUserId(): String? = read(KEY_STUDENT_ID)
    fun studentSchoolUuid(): String? = read(KEY_STUDENT_SCHOOL_UUID)
    fun studentGroupUuid(): String? = read(KEY_STUDENT_GROUP_UUID)
    fun studentGroupUuids(): List<String> =
        (listOfNotNull(studentGroupUuid()) + read(KEY_STUDENT_GROUP_UUIDS).orEmpty().split(','))
            .filter { it.isNotBlank() }
            .distinct()
    fun chatToken(): String? = read(KEY_CHAT_TOKEN)
    fun isParent(): Boolean = role()?.equals("parent", ignoreCase = true) == true

    fun isLoggedIn(): Boolean =
        !accessToken().isNullOrBlank() || !cookieHeader().isNullOrBlank()

    fun sessionInfo(): SessionInfo = SessionInfo(
        loggedIn = isLoggedIn(),
        expired = expired.value,
        login = login(),
        displayName = displayName(),
        schoolName = schoolName(),
        className = className(),
    )

    fun clear() {
        securePrefs?.edit()?.clear()?.apply()
        memory.clear()
    }

    private companion object {
        const val FILE_NAME = "bilimclass_secure_session"
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_COOKIE = "cookie_header"
        const val KEY_EXPIRES = "expires_at"
        const val KEY_LOGIN = "login"
        const val KEY_MATHRIX = "mathrix"
        const val KEY_DISPLAY_NAME = "display_name"
        const val KEY_SCHOOL_NAME = "school_name"
        const val KEY_CLASS_NAME = "class_name"
        const val KEY_ROLE = "role"
        const val KEY_SCHOOL_ID = "school_id"
        const val KEY_GROUP_ID = "group_id"
        const val KEY_EDU_YEAR = "edu_year"
        const val KEY_USER_ID = "user_id"
        const val KEY_STUDENT_ID = "student_user_id"
        const val KEY_STUDENT_SCHOOL_UUID = "student_school_uuid"
        const val KEY_STUDENT_GROUP_UUID = "student_group_uuid"
        const val KEY_STUDENT_GROUP_UUIDS = "student_group_uuids"
        const val KEY_CHAT_TOKEN = "chat_token"
    }
}

/** «2026/2027», «2026-2027», «2026» → «2026»; мусор → null. */
internal fun normalizeEduYear(raw: String?): String? =
    raw?.let { Regex("20\\d{2}").find(it)?.value }

/** Учебный год, к которому относится дата: с августа начинается новый. */
internal fun eduYearOf(date: java.time.LocalDate): String =
    (if (date.monthValue >= 8) date.year else date.year - 1).toString()
