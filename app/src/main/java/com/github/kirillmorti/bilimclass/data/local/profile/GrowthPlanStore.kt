/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Локальный чеклист «План на неделю» (Зона роста + Совет дня).
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.data.local.profile

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class WeeklyPlanTask(
    val id: String,
    val title: String,
    val done: Boolean = false,
)

class GrowthPlanStore(context: Context) {
    private val prefs = context.getSharedPreferences("bilimclass_growth_plan", Context.MODE_PRIVATE)
    private val _tasks = MutableStateFlow(readAll())
    val tasks: StateFlow<List<WeeklyPlanTask>> = _tasks.asStateFlow()

    private fun readAll(): List<WeeklyPlanTask> {
        val raw = prefs.getString(KEY_TASKS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val title = obj.optString("title").takeIf { it.isNotBlank() } ?: continue
                    add(WeeklyPlanTask(id = id, title = title, done = obj.optBoolean("done", false)))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun save(list: List<WeeklyPlanTask>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().put("id", item.id).put("title", item.title).put("done", item.done))
        }
        prefs.edit().putString(KEY_TASKS, arr.toString()).apply()
        _tasks.value = list
    }

    fun addTask(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        if (_tasks.value.any { it.title.equals(clean, ignoreCase = true) }) return
        save(_tasks.value + WeeklyPlanTask(id = UUID.randomUUID().toString(), title = clean, done = false))
    }

    fun toggleTask(id: String, done: Boolean) {
        save(_tasks.value.map { if (it.id == id) it.copy(done = done) else it })
    }

    fun removeTask(id: String) {
        save(_tasks.value.filterNot { it.id == id })
    }

    fun clear() {
        prefs.edit().clear().apply()
        _tasks.value = emptyList()
    }

    private companion object {
        const val KEY_TASKS = "tasks_json"
    }
}
