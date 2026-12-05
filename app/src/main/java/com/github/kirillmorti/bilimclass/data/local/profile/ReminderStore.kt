/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Локальный переключатель напоминаний об уроках.
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.data.local.profile

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ReminderStore(context: Context) {
    private val prefs = context.getSharedPreferences("bilimclass_reminders", Context.MODE_PRIVATE)
    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    /** Разрешение POST_NOTIFICATIONS спрашиваем только один раз — при первом включении. */
    private val _permissionAsked = MutableStateFlow(prefs.getBoolean(KEY_PERMISSION_ASKED, false))
    val permissionAsked: StateFlow<Boolean> = _permissionAsked.asStateFlow()

    fun setEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        _enabled.value = value
    }

    fun markPermissionAsked() {
        prefs.edit().putBoolean(KEY_PERMISSION_ASKED, true).apply()
        _permissionAsked.value = true
    }

    fun clear() {
        prefs.edit().clear().apply()
        _enabled.value = false
        _permissionAsked.value = false
    }

    private companion object {
        const val KEY_ENABLED = "lesson_reminders_enabled"
        const val KEY_PERMISSION_ASKED = "notification_permission_asked"
    }
}
