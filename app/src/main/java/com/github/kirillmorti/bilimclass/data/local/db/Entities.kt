/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Room entities: offline cache + local homework state. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "lessons")
data class LessonEntity(
    @PrimaryKey val scheduleUuid: String,
    val subjectId: String? = null,
    val title: String = "",
    val type: String = "regular",
    val maxScore: Double? = null,
    val theme: String? = null,
    val teacher: String? = null,
    val cabinet: String? = null,
    val homework: String? = null,
    val hasFiles: Boolean = false,
    val hasBooks: Boolean = false,
    val date: String? = null,
    val timeStart: String? = null,
    val timeEnd: String? = null,
)

@Entity(tableName = "marks")
data class MarkEntity(
    @PrimaryKey val scheduleUuid: String,
    val subjectId: String? = null,
    val attendance: String? = null,
    val formattedScore: String? = null,
    val regularValue: Double? = null,
    val regularFormatted: String? = null,
    val regularMax: Double? = null,
    val regularComment: String? = null,
    val sorValue: Double? = null,
    val sorFormatted: String? = null,
    val sorMax: Double? = null,
    val sorComment: String? = null,
    val sochValue: Double? = null,
    val sochFormatted: String? = null,
    val sochMax: Double? = null,
    val sochComment: String? = null,
    val poValue: Double? = null,
    val poFormatted: String? = null,
    val poMax: Double? = null,
    val poComment: String? = null,
    val comment: String? = null,
)

@Entity(tableName = "homework_state")
data class HomeworkEntity(
    @PrimaryKey val scheduleUuid: String,
    val done: Boolean = false,
    val doneAt: Long? = null,
)

/**
 * Импортированная пользователем книга. PDF лежит в filesDir по пути [filePath],
 * в APK/assets не попадает — в базе только метаданные.
 */
@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val name: String,
    val filePath: String,
    val pageCount: Int = 0,
    val importedAt: Long = 0L,
    val lastPage: Int = 1,
    val progress: Float = 0f,
    val coverUrl: String? = null,
    /** Адрес PDF, с которого книга скачана: по нему каталог видит, что она уже на полке. */
    val sourceUrl: String? = null,
)

/**
 * Урок, который пользователь добавил сам. Без [date] повторяется каждую неделю
 * в [dayOfWeek] (1 = понедельник), с датой — разовый.
 */
@Entity(tableName = "custom_lessons")
data class CustomLessonEntity(
    @PrimaryKey val id: String,
    val title: String,
    val dayOfWeek: Int,
    val timeStart: String,
    val timeEnd: String,
    val date: String? = null,
    val cabinet: String? = null,
    val teacher: String? = null,
    val note: String? = null,
)
