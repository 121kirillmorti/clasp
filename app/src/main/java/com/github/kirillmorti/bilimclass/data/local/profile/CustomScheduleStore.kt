/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Режим показа ручного расписания.
 * Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.local.profile

import android.content.Context
import com.github.kirillmorti.bilimclass.domain.model.CustomScheduleMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CustomScheduleStore(context: Context) {
    private val prefs = context.getSharedPreferences("bilimclass_custom_schedule", Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(
        CustomScheduleMode.entries.firstOrNull { it.name == prefs.getString(KEY_MODE, null) }
            ?: CustomScheduleMode.WHEN_EMPTY,
    )
    val mode: StateFlow<CustomScheduleMode> = _mode.asStateFlow()

    fun setMode(mode: CustomScheduleMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
        _mode.value = mode
    }

    private companion object {
        const val KEY_MODE = "mode"
    }
}
