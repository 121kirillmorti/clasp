/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Domain repository contracts. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.domain.repository

import com.github.kirillmorti.bilimclass.core.designsystem.AccentTheme
import com.github.kirillmorti.bilimclass.core.designsystem.AppShapeStyle
import com.github.kirillmorti.bilimclass.core.designsystem.ThemeMode
import com.github.kirillmorti.bilimclass.core.designsystem.ThemeSettings
import com.github.kirillmorti.bilimclass.domain.model.CustomLesson
import com.github.kirillmorti.bilimclass.domain.model.CustomScheduleMode
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.model.Mark
import com.github.kirillmorti.bilimclass.data.remote.dto.UserDto
import com.github.kirillmorti.bilimclass.domain.model.SessionInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

interface BilimClassRepository {
    fun observeLessons(): Flow<List<Lesson>>

    /** Ручное расписание; в [observeLessons] его уроки уже подмешаны. */
    fun observeCustomLessons(): Flow<List<CustomLesson>>
    fun customScheduleMode(): StateFlow<CustomScheduleMode>
    fun setCustomScheduleMode(mode: CustomScheduleMode)
    suspend fun saveCustomLesson(lesson: CustomLesson)
    suspend fun deleteCustomLesson(id: String)

    /** Заменяет еженедельное расписание уроками официальной недели. Возвращает число уроков. */
    suspend fun copyWeekToCustom(monday: LocalDate): Int
    fun observeMarks(): Flow<List<Mark>>
    suspend fun sync(from: LocalDate, to: LocalDate): Result<Unit>
    suspend fun login(
        login: String,
        password: String,
        turnstileToken: String? = null,
        mathrix: String? = null,
    ): Result<SessionInfo>

    /** Завершает вход после WebView: access-токен пришёл из JS-моста, refresh — из cookie `r_t`. */
    suspend fun completeWebLogin(
        accessToken: String,
        refreshToken: String?,
        cookieHeader: String?,
    ): Result<SessionInfo>
    suspend fun logout()

    /** Удаляет локальный кэш (уроки, оценки, домашку, книги), не трогая сессию. */
    suspend fun clearLocalData()

    suspend fun setHomeworkDone(uuid: String, done: Boolean)
    fun observeHomeworkDone(uuid: String): Flow<Boolean>
    fun observeHomeworkStates(): Flow<Map<String, Boolean>>
    fun session(): SessionInfo
    suspend fun profile(): UserDto?
}

interface SettingsRepository {
    fun observeTheme(): StateFlow<ThemeSettings>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setAmoled(enabled: Boolean)
    suspend fun setTextScale(scale: Float)
    suspend fun setShapeStyle(style: AppShapeStyle)
    suspend fun setAccent(accent: AccentTheme)
}
