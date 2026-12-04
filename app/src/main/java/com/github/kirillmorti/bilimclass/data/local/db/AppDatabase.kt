/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Room database. Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [LessonEntity::class, MarkEntity::class, HomeworkEntity::class, BookEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun lessonDao(): LessonDao
    abstract fun markDao(): MarkDao
    abstract fun homeworkDao(): HomeworkDao
    abstract fun bookDao(): BookDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "bilimclass-cache.db")
                .fallbackToDestructiveMigration()
                .build()
                .also { instance = it }
        }
    }
}
