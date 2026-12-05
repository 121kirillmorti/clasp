/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * ViewModelProvider.Factory wired to AppContainer. Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.github.kirillmorti.bilimclass.presentation.analytics.AnalyticsViewModel
import com.github.kirillmorti.bilimclass.presentation.auth.AuthViewModel
import com.github.kirillmorti.bilimclass.presentation.diary.DiaryViewModel
import com.github.kirillmorti.bilimclass.presentation.growth.GrowthViewModel
import com.github.kirillmorti.bilimclass.presentation.home.HomeViewModel
import com.github.kirillmorti.bilimclass.presentation.more.MoreViewModel
import com.github.kirillmorti.bilimclass.presentation.radar.RadarViewModel
import com.github.kirillmorti.bilimclass.presentation.schedule.ScheduleViewModel
import com.github.kirillmorti.bilimclass.presentation.settings.SettingsViewModel

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(AuthViewModel::class.java) ->
            AuthViewModel(container.loginUseCase, container.repository) as T

        modelClass.isAssignableFrom(DiaryViewModel::class.java) ->
            DiaryViewModel(container.observeDiary, container.syncUseCase) as T

        modelClass.isAssignableFrom(HomeViewModel::class.java) ->
            HomeViewModel(
                container.localProfile,
                container.growthPlan,
                container.observeDiary,
                container.observeSchedule,
                container.repository,
                container.syncUseCase,
            ) as T

        modelClass.isAssignableFrom(GrowthViewModel::class.java) ->
            GrowthViewModel(
                container.observeDiary,
                container.observeSchedule,
                container.repository,
                container.growthPlan,
                container.setHomeworkDone,
                container.syncUseCase,
            ) as T

        modelClass.isAssignableFrom(ScheduleViewModel::class.java) ->
            ScheduleViewModel(
                container.observeSchedule,
                container.setHomeworkDone,
                container.syncUseCase,
                container.repository,
            ) as T

        modelClass.isAssignableFrom(AnalyticsViewModel::class.java) ->
            AnalyticsViewModel(container.observeAnalytics) as T

        modelClass.isAssignableFrom(RadarViewModel::class.java) ->
            RadarViewModel(container.observeRadar, container.setHomeworkDone) as T

        modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
            SettingsViewModel(container.settings, container.logoutUseCase) as T

        modelClass.isAssignableFrom(MoreViewModel::class.java) ->
            MoreViewModel(
                context = container.appContext,
                profileStore = container.localProfile,
                growthPlanStore = container.growthPlan,
                reminderStore = container.reminders,
                settings = container.settings,
                repository = container.repository,
                logoutUseCase = container.logoutUseCase,
            ) as T

        else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}
