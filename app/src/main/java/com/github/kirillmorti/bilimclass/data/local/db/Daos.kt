/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Room DAOs. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LessonDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LessonEntity>)

    @Query("SELECT * FROM lessons ORDER BY date ASC, timeStart ASC")
    fun observeAll(): Flow<List<LessonEntity>>

    @Query("SELECT * FROM lessons WHERE date BETWEEN :from AND :to ORDER BY date ASC, timeStart ASC")
    fun observeRange(from: String, to: String): Flow<List<LessonEntity>>

    @Query("SELECT * FROM lessons WHERE lower(type) = 'sor' ORDER BY date ASC")
    fun observeSor(): Flow<List<LessonEntity>>

    @Query("SELECT * FROM lessons")
    suspend fun allOnce(): List<LessonEntity>

    @Query("DELETE FROM lessons WHERE date < :from")
    suspend fun deleteOlderThan(from: String)

    @Query("DELETE FROM lessons WHERE date BETWEEN :from AND :to")
    suspend fun deleteRange(from: String, to: String)

    @Query("DELETE FROM lessons")
    suspend fun clear()
}

@Dao
interface MarkDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MarkEntity>)

    @Query("SELECT * FROM marks")
    fun observeAll(): Flow<List<MarkEntity>>

    @Query("SELECT * FROM marks WHERE scheduleUuid = :uuid")
    fun observeByUuid(uuid: String): Flow<MarkEntity?>

    @Query("DELETE FROM marks")
    suspend fun clear()
}

@Dao
interface HomeworkDao {
    @Query("SELECT done FROM homework_state WHERE scheduleUuid = :uuid")
    fun observeDone(uuid: String): Flow<Boolean?>

    data class DoneFlag(val scheduleUuid: String, val done: Boolean)

    @Query("SELECT scheduleUuid, done FROM homework_state")
    fun observeAllFlags(): Flow<List<DoneFlag>>

    @Query("SELECT scheduleUuid FROM homework_state WHERE done = 0")
    fun observePendingUuids(): Flow<List<String>>

    @Query("UPDATE homework_state SET done = :done, doneAt = :at WHERE scheduleUuid = :uuid")
    suspend fun update(uuid: String, done: Boolean, at: Long?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: HomeworkEntity)

    @Query("DELETE FROM homework_state")
    suspend fun clear()
}

@Dao
interface CustomLessonDao {
    @Query("SELECT * FROM custom_lessons ORDER BY dayOfWeek ASC, timeStart ASC")
    fun observeAll(): Flow<List<CustomLessonEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(items: List<CustomLessonEntity>)

    @Query("DELETE FROM custom_lessons WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM custom_lessons WHERE date IS NULL")
    suspend fun deleteWeekly()

    @Query("DELETE FROM custom_lessons")
    suspend fun clear()
}

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY importedAt DESC")
    fun observeAll(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id")
    fun observeById(id: String): Flow<BookEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(book: BookEntity)

    @Query("UPDATE books SET lastPage = :lastPage, progress = :progress WHERE id = :id")
    suspend fun updateProgress(id: String, lastPage: Int, progress: Float)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM books")
    suspend fun allOnce(): List<BookEntity>

    @Query("DELETE FROM books")
    suspend fun clear()
}
