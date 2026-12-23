/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Хранит время уроков, заданное в настройках.
 */
package com.github.kirillmorti.bilimclass.data.local.profile

import android.content.Context
import com.github.kirillmorti.bilimclass.domain.usecase.BellSettings
import com.github.kirillmorti.bilimclass.domain.usecase.DEFAULT_LESSON_MINUTES
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalTime

class BellStore(context: Context) {
    private val prefs = context.getSharedPreferences("bilimclass_bells", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<BellSettings> = _settings.asStateFlow()

    fun setStart(number: Int, start: LocalTime) = save(_settings.value.run { copy(starts = starts + (number to start)) })

    fun remove(number: Int) = save(_settings.value.run { copy(starts = starts - number) })

    fun reset() = save(BellSettings())

    fun setLessonMinutes(minutes: Int) = save(_settings.value.copy(lessonMinutes = minutes))

    private fun save(value: BellSettings) {
        prefs.edit()
            .putString(KEY_STARTS, value.starts.entries.joinToString(";") { "${it.key}=${it.value}" })
            .putInt(KEY_MINUTES, value.lessonMinutes)
            .apply()
        _settings.value = value
    }

    private fun read(): BellSettings {
        val starts = prefs.getString(KEY_STARTS, null).orEmpty().split(';').mapNotNull { pair ->
            val number = pair.substringBefore('=').toIntOrNull() ?: return@mapNotNull null
            val time = runCatching { LocalTime.parse(pair.substringAfter('=')) }.getOrNull() ?: return@mapNotNull null
            number to time
        }
        return BellSettings(starts.toMap(), prefs.getInt(KEY_MINUTES, DEFAULT_LESSON_MINUTES))
    }

    private companion object {
        const val KEY_STARTS = "starts"
        const val KEY_MINUTES = "minutes"
    }
}
