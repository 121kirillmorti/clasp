/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Manual DI container (easy to replace with Hilt/Koin). Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.di

import com.github.kirillmorti.bilimclass.data.local.profile.BellStore
import android.content.Context
import com.github.kirillmorti.bilimclass.data.books.BookStore
import com.github.kirillmorti.bilimclass.data.local.db.AppDatabase
import com.github.kirillmorti.bilimclass.data.local.profile.CustomScheduleStore
import com.github.kirillmorti.bilimclass.data.local.profile.GrowthPlanStore
import com.github.kirillmorti.bilimclass.data.local.profile.LocalProfileStore
import com.github.kirillmorti.bilimclass.data.local.profile.ReminderStore
import com.github.kirillmorti.bilimclass.data.local.secure.SessionManager
import com.github.kirillmorti.bilimclass.data.remote.BilimClassApiImpl
import com.github.kirillmorti.bilimclass.data.remote.OfficeApi
import com.github.kirillmorti.bilimclass.data.remote.TokenRefresher
import com.github.kirillmorti.bilimclass.data.remote.createAuthenticatedClient
import com.github.kirillmorti.bilimclass.data.remote.createUnauthenticatedClient
import com.github.kirillmorti.bilimclass.data.repository.BilimClassRepositoryImpl
import com.github.kirillmorti.bilimclass.data.repository.SettingsRepositoryImpl
import com.github.kirillmorti.bilimclass.domain.repository.BilimClassRepository
import com.github.kirillmorti.bilimclass.domain.repository.SettingsRepository
import com.github.kirillmorti.bilimclass.domain.usecase.LogoutUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.LoginUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveAnalyticsUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveDiaryUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveRadarUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.ObserveScheduleUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SetHomeworkDoneUseCase
import com.github.kirillmorti.bilimclass.domain.usecase.SyncUseCase

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val session: SessionManager = SessionManager(appContext)
    val localProfile: LocalProfileStore = LocalProfileStore(appContext)
    val growthPlan: GrowthPlanStore = GrowthPlanStore(appContext)
    val reminders: ReminderStore = ReminderStore(appContext)
    private val refresher = TokenRefresher(session)
    private val plainClient = createUnauthenticatedClient()
    private val authClient = createAuthenticatedClient(session, refresher)
    val office = OfficeApi(authClient, plainClient, session)
    private val api = BilimClassApiImpl(authClient, plainClient, session)
    private val database = AppDatabase.get(appContext)

    val bells = BellStore(appContext)
    val repository: BilimClassRepository = BilimClassRepositoryImpl(
        api,
        database,
        session,
        CustomScheduleStore(appContext),
        bells,
    )
    val books: BookStore = BookStore(appContext, database.bookDao())
    val settings: SettingsRepository = SettingsRepositoryImpl(appContext)

    val loginUseCase = LoginUseCase(repository)
    val logoutUseCase = LogoutUseCase(repository)
    val syncUseCase = SyncUseCase(repository)
    val observeDiary = ObserveDiaryUseCase(repository)
    val observeSchedule = ObserveScheduleUseCase(repository)
    val observeRadar = ObserveRadarUseCase(repository)
    val observeAnalytics = ObserveAnalyticsUseCase(observeDiary, repository)
    val setHomeworkDone = SetHomeworkDoneUseCase(repository)
}
