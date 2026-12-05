/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Напоминания об уроках через WorkManager (локально, без сервера).
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.github.kirillmorti.bilimclass.BilimClassApp
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.presentation.MainActivity
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class LessonReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BilimClassApp ?: return Result.success()
        if (!app.container.reminders.enabled.value) return Result.success()
        if (!canPostNotifications(applicationContext)) return Result.success()

        val lessons = runCatching { app.container.repository.observeLessons().first() }
            .getOrDefault(emptyList())
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        if (lessons.isEmpty()) return Result.success()

        ensureChannel(applicationContext)
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val notified = prefs.getStringSet(KEY_NOTIFIED, emptySet()).orEmpty().toMutableSet()

        lessons.forEach { lesson ->
            if (lesson.date != today) return@forEach
            val start = lesson.timeStart ?: return@forEach
            val end = lesson.timeEnd ?: start.plusMinutes(40)
            val startAt = today.atTime(start)
            val minutesLeft = Duration.between(now, startAt).toMinutes()
            val key = "${lesson.scheduleUuid}@$today"
            if (minutesLeft in 0L..15L && key !in notified) {
                post(
                    context = applicationContext,
                    lessonUuid = lesson.scheduleUuid,
                    title = app.getString(R.string.notif_lesson_soon_title, lesson.title),
                    text = app.getString(
                        R.string.notif_lesson_soon_text,
                        start.format(TIME_FORMAT),
                        end.format(TIME_FORMAT),
                        lesson.cabinet?.takeIf { it.isNotBlank() }
                            ?: app.getString(R.string.cabinet_unspecified),
                    ),
                )
                notified += key
            }
        }

        // Держим только сегодняшние отметки, чтобы SharedPreferences не росли бесконечно.
        val kept = notified.filter { it.endsWith("@$today") }.toSet()
        prefs.edit().putStringSet(KEY_NOTIFIED, kept).apply()
        return Result.success()
    }

    private fun post(context: Context, lessonUuid: String, title: String, text: String) {
        // Lint требует локальную проверку разрешения непосредственно перед notify().
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            lessonUuid.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(lessonUuid.hashCode(), notification)
        }
    }

    companion object {
        private const val CHANNEL_ID = "lesson_reminders"
        private const val WORK_NAME = "bilimclass_lesson_reminders"
        private const val PREFS = "bilimclass_notified_lessons"
        private const val KEY_NOTIFIED = "notified_keys"
        private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun canPostNotifications(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED

        fun setEnabled(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<LessonReminderWorker>(15, TimeUnit.MINUTES)
                .setInitialDelay(1, TimeUnit.MINUTES)
                .build()
            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_description)
            }
            manager.createNotificationChannel(channel)
        }

        /** Совместимость: сегодняшняя дата нужна и в других местах. */
        fun today(): LocalDate = LocalDate.now()
    }
}
