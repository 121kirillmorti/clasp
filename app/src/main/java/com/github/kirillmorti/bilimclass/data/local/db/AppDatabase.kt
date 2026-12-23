/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Room database. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [LessonEntity::class, MarkEntity::class, HomeworkEntity::class, BookEntity::class, CustomLessonEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun lessonDao(): LessonDao
    abstract fun markDao(): MarkDao
    abstract fun homeworkDao(): HomeworkDao
    abstract fun bookDao(): BookDao
    abstract fun customLessonDao(): CustomLessonDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN coverUrl TEXT")
                db.execSQL("ALTER TABLE books ADD COLUMN sourceUrl TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS custom_lessons (id TEXT NOT NULL, title TEXT NOT NULL, " +
                        "dayOfWeek INTEGER NOT NULL, timeStart TEXT NOT NULL, timeEnd TEXT NOT NULL, " +
                        "date TEXT, cabinet TEXT, teacher TEXT, note TEXT, PRIMARY KEY(id))",
                )
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "bilimclass-cache.db")
                .addMigrations(MIGRATION_3_4)
                // Пересоздаём только базы первых альф: с версии 3 в них лежат книги и своё расписание.
                .fallbackToDestructiveMigrationFrom(true, 1, 2)
                .build()
                .also { instance = it }
        }
    }
}
