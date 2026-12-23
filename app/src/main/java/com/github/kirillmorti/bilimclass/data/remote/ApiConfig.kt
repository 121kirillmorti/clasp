/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Endpoints recovered from the public SPA bundles of bilimclass.kz (no account access).
 * Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.remote

/**
 * Реальные адреса, найденные в публичных JS-бандлах сайта:
 *  - Service-D2eiGjkp.js: domain = https://api.bilimclass.kz, uriTmpAuth = /api/v2/os
 *  - index-BVR3Qe3H.js:    uriLogin = ${uriAuthTmp}/login, uriUserInfo = /api/v2/os/user-info
 *  - VLandingPage-*.js:    fetchLogin({login, password}), заголовок X-Mathrix
 *  - ScheduleService / VDiaryPage / HomeworkService: пути /api/v4/os/...
 */
object ApiConfig {
    /** Vivify/API-origin сайта (не www — именно api.*). */
    const val BASE_URL: String = "https://api.bilimclass.kz"
    const val LOGIN_BASE_URL: String = BASE_URL

    /** Сервис оценок, к которому SPA обращается с заголовком external: 1. */
    const val MARKS_BASE_URL: String = "https://journal-service.bilimclass.kz"

    object Endpoints {
        // Авторизация
        const val LOGIN: String = "/api/v2/os/login"                     // POST {"login","password"}
        const val REFRESH: String = "/api/v2/os/refresh_token"           // POST {"refreshToken"}, со старым Bearer
        const val LOGOUT: String = "/api/logout"
        const val PROFILE: String = "/api/v2/os/user-info"

        // Расписание (ученик / родитель)
        const val SCHEDULE: String = "/api/v4/os/clientoffice/schedule"
        const val SCHEDULE_PARENT: String = "/api/v4/os/clientoffice/parent/schedule"

        // Дневник (дополнительный контекст), оценки и домашки
        const val DIARY: String = "/api/v4/os/clientoffice/diary"
        const val DIARY_PARENT: String = "/api/v4/os/clientoffice/parent/diary"
        const val MARKS: String = "/diary"                               // на MARKS_BASE_URL
        const val MARKS_QUARTER: String = "/diary/quarter"               // на MARKS_BASE_URL, диапазон дат

        // Кабинет ученика: ведомости, домашка, чаты, класс (родитель: /clientoffice/parent/…)
        const val OFFICE: String = "/api/v4/os/clientoffice"
        const val OFFICE_PARENT: String = "/api/v4/os/clientoffice/parent"
        const val CHILDREN: String = "/api/v4/os/system/related-children"
        const val NEED_PASS_CHANGE: String = "/api/v2/os/profile/need-pass-change"
        const val ACTIVE_SESSIONS: String = "/api/v2/os/active-sessions"
        const val ENDED_SESSIONS: String = "/api/v2/os/ended-sessions"
        const val NEWS: String = "/api/v2/os/guest/article"
    }

    /** Заголовки, которые SPA ставит для всех запросов (axios interceptor). */
    val EXTRA_HEADERS: Map<String, String> = mapOf(
        "Accept" to "application/json",
        "Content-Type" to "application/json",
        "X-Localization" to "ru",
    )

    const val CONNECT_TIMEOUT_MS: Long = 20_000
    const val REQUEST_TIMEOUT_MS: Long = 30_000
}
