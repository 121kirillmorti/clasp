/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Application entry point. Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass

import android.app.Application
import com.github.kirillmorti.bilimclass.di.AppContainer
import com.github.kirillmorti.bilimclass.notifications.LessonReminderWorker
import com.github.kirillmorti.bilimclass.widget.WidgetUpdateWorker

class BilimClassApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        WidgetUpdateWorker.enqueue(this)
        LessonReminderWorker.ensureChannel(this)
        // После перезапуска восстанавливаем расписание напоминаний, если пользователь их включил.
        if (container.reminders.enabled.value) {
            LessonReminderWorker.setEnabled(this, true)
        }
    }
}
