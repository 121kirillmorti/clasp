/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Offline-first repository: network → Room → StateFlow. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.repository

import com.github.kirillmorti.bilimclass.data.local.profile.BellStore
import com.github.kirillmorti.bilimclass.domain.usecase.applyBells
import androidx.room.withTransaction
import com.github.kirillmorti.bilimclass.core.util.parseDateOrNull
import com.github.kirillmorti.bilimclass.data.local.db.AppDatabase
import com.github.kirillmorti.bilimclass.data.local.db.HomeworkEntity
import com.github.kirillmorti.bilimclass.data.local.profile.CustomScheduleStore
import com.github.kirillmorti.bilimclass.data.local.secure.SessionManager
import com.github.kirillmorti.bilimclass.data.mapper.toDomain
import com.github.kirillmorti.bilimclass.data.mapper.toEntity
import com.github.kirillmorti.bilimclass.data.mapper.toLessonEntities
import com.github.kirillmorti.bilimclass.data.remote.BilimClassApi
import com.github.kirillmorti.bilimclass.data.remote.dto.LoginRequestDto
import com.github.kirillmorti.bilimclass.domain.model.CustomLesson
import com.github.kirillmorti.bilimclass.domain.model.CustomScheduleMode
import com.github.kirillmorti.bilimclass.domain.model.Lesson
import com.github.kirillmorti.bilimclass.domain.model.Mark
import com.github.kirillmorti.bilimclass.domain.model.SessionInfo
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import com.github.kirillmorti.bilimclass.domain.usecase.mergeCustomLessons
import com.github.kirillmorti.bilimclass.domain.usecase.weekTemplate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val BILIM_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

class BilimClassRepositoryImpl(
    private val api: BilimClassApi,
    private val db: AppDatabase,
    private val session: SessionManager,
    private val customSchedule: CustomScheduleStore,
    private val bells: BellStore,
) : BilimClassRepository {

    override fun observeLessons(): Flow<List<Lesson>> = combine(
        db.lessonDao().observeAll().map { list -> list.map { it.toDomain() } },
        observeCustomLessons(),
        customSchedule.mode,
        bells.settings,
    ) { server, custom, mode, bell -> mergeCustomLessons(applyBells(server, bell), custom, mode, LocalDate.now()) }

    override fun observeCustomLessons(): Flow<List<CustomLesson>> =
        db.customLessonDao().observeAll().map { list -> list.mapNotNull { it.toDomain() } }

    override fun customScheduleMode(): StateFlow<CustomScheduleMode> = customSchedule.mode
    override fun setCustomScheduleMode(mode: CustomScheduleMode) = customSchedule.setMode(mode)

    override suspend fun saveCustomLesson(lesson: CustomLesson) =
        db.customLessonDao().upsert(listOf(lesson.toEntity()))

    override suspend fun deleteCustomLesson(id: String) = db.customLessonDao().deleteById(id)

    override suspend fun copyWeekToCustom(monday: LocalDate): Int {
        val week = db.lessonDao()
            .observeRange(monday.toString(), monday.plusDays(6).toString())
            .first()
            .map { it.toDomain() }
        val template = weekTemplate(week)
        if (template.isNotEmpty()) {
            db.withTransaction {
                db.customLessonDao().deleteWeekly()
                db.customLessonDao().upsert(template.map { it.toEntity() })
            }
        }
        return template.size
    }

    override fun observeMarks(): Flow<List<Mark>> =
        db.markDao().observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun sync(from: LocalDate, to: LocalDate): Result<Unit> = runCatching {
        // Сервер ждёт dd.MM.yyyy; API сам разбивает диапазон на недели.
        val fromRaw = from.format(BILIM_DATE)
        val toRaw = to.format(BILIM_DATE)
        // После входа через WebView контекст профиля мог не сохраниться — догружаем его.
        if (session.schoolId().isNullOrBlank()) {
            refreshProfile()
        }

        val lessons = api.schedule(fromRaw, toRaw).pickDays().toLessonEntities()
        val marks = api.marks(fromRaw, toRaw).pickMarks().map { (key, dto) -> dto.toEntity(key) }

        db.withTransaction {
            // Непустую неделю заменяем целиком, чтобы отменённые уроки не висели в кэше.
            // Пустую не трогаем: сервер иногда временно отдаёт расписание без уроков.
            lessons.mapNotNull { parseDateOrNull(it.date)?.with(DayOfWeek.MONDAY) }.distinct().forEach { monday ->
                db.lessonDao().deleteRange(monday.toString(), monday.plusDays(6).toString())
            }
            db.lessonDao().upsertAll(lessons)
            // В Room даты лежат в ISO (yyyy-MM-dd), а fromRaw — dd.MM.yyyy.
            db.lessonDao().deleteOlderThan(from.toString())
            if (marks.isNotEmpty()) {
                db.markDao().clear()
                db.markDao().upsertAll(marks)
            }
        }
        // С cached данными работает весь UI, даже если следующая sync упадёт.
    }

    override suspend fun login(
        login: String,
        password: String,
        turnstileToken: String?,
        mathrix: String?,
    ): Result<SessionInfo> = runCatching {
        mathrix?.takeIf { it.isNotBlank() }?.let(session::saveMathrix)
        val request = LoginRequestDto(
            login = login.trim(),
            password = password,
            turnstileResponse = turnstileToken?.takeIf { it.isNotBlank() },
        )
        val (body, _) = api.login(request)
        if (body.success == false || !body.errorText().isNullOrBlank()) {
            throw IllegalStateException(body.errorText() ?: "Неверный логин или пароль")
        }
        if (!session.isLoggedIn()) {
            throw IllegalStateException("Сервер не вернул токен или cookie — проверьте заголовки в ApiConfig")
        }
        refreshProfile()
        session.sessionInfo()
    }

    /**
     * Вход через официальную страницу в WebView: SPA сам решает Turnstile и отдаёт
     * access-токен в JS-мост `Android.refreshToken`, а refresh-токен кладёт в cookie `r_t`.
     */
    override suspend fun completeWebLogin(
        accessToken: String,
        refreshToken: String?,
        cookieHeader: String?,
    ): Result<SessionInfo> = runCatching {
        if (accessToken.isBlank()) {
            throw IllegalStateException("Сервер не вернул access-токен")
        }
        session.saveTokens(accessToken, refreshToken, null)
        session.saveCookieHeader(cookieHeader)
        cookieHeader
            ?.split(';')
            ?.map { it.trim() }
            ?.firstOrNull { it.startsWith("gmtx=") }
            ?.substringAfter('=')
            ?.takeIf { it.isNotBlank() }
            ?.let(session::saveMathrix)
        refreshProfile()
        session.sessionInfo()
    }

    /** Подтягиваем профиль, чтобы сохранить имя, школу и класс (login-ответ их не отдаёт). */
    private suspend fun refreshProfile() {
        // Профиль не критичен для входа: если сервер его не отдал, вход всё равно считается успешным.
        runCatching { api.profile() }.getOrNull()?.let { profile ->
            session.saveLogin(profile.displayName() ?: profile.firstNameValue() ?: session.login())
            session.saveContext(
                role = profile.roleName() ?: session.role(),
                schoolId = profile.schoolId() ?: session.schoolId(),
                groupId = profile.groupId() ?: session.groupId(),
                eduYear = profile.eduYearValue() ?: session.eduYear(),
                userId = profile.userId() ?: session.userId(),
                studentUserId = profile.studentUserId() ?: session.studentUserId(),
                studentSchoolUuid = profile.studentSchoolUuid() ?: session.studentSchoolUuid(),
                studentGroupUuid = profile.studentGroupUuid() ?: session.studentGroupUuid(),
                chatToken = profile.chatTokenValue() ?: session.chatToken(),
                studentGroupUuids = profile.allStudentGroupUuids(),
            )
            session.saveProfile(
                displayName = profile.displayName(),
                schoolName = profile.schoolNameValue(),
                className = profile.groupNameValue(),
            )
        }
    }

    override suspend fun logout() {
        session.clear()
        // Иначе встроенный сайт остался бы открыт под прежним аккаунтом.
        withContext(Dispatchers.Main) {
            runCatching {
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.WebStorage.getInstance().deleteAllData()
            }
        }
        db.lessonDao().clear()
        db.markDao().clear()
        db.homeworkDao().clear()
    }

    override suspend fun clearLocalData() {
        db.lessonDao().clear()
        db.markDao().clear()
        db.homeworkDao().clear()
        db.bookDao().clear()
        db.customLessonDao().clear()
    }

    override suspend fun setHomeworkDone(uuid: String, done: Boolean) {
        // INSERT ... REPLACE, потому что строки для ещё не отмеченных уроков в БД нет.
        db.homeworkDao().insert(
            HomeworkEntity(
                scheduleUuid = uuid,
                done = done,
                doneAt = if (done) System.currentTimeMillis() else null,
            ),
        )
    }

    override fun observeHomeworkDone(uuid: String): Flow<Boolean> =
        db.homeworkDao().observeDone(uuid).map { it == true }

    override fun observeHomeworkStates(): Flow<Map<String, Boolean>> =
        db.homeworkDao().observeAllFlags().map { flags -> flags.associate { it.scheduleUuid to it.done } }

    override fun session(): SessionInfo = session.sessionInfo()
    override suspend fun profile(): com.github.kirillmorti.bilimclass.data.remote.dto.UserDto? = api.profile()
}
