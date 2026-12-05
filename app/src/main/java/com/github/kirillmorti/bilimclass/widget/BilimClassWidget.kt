/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Material You Glance widget: nearest lesson, time and subject progress.
 */
package com.github.kirillmorti.bilimclass.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.github.kirillmorti.bilimclass.BilimClassApp
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.util.formatDate
import com.github.kirillmorti.bilimclass.core.util.formatTime
import com.github.kirillmorti.bilimclass.core.util.pretty
import com.github.kirillmorti.bilimclass.presentation.MainActivity
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class BilimClassWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as BilimClassApp).container
        val lessons = container.repository.observeLessons().first()
        val subjects = container.observeDiary().first()

        val cabinetUnspecified = context.getString(R.string.cabinet_unspecified)
        val today = LocalDate.now()
        val now = LocalDateTime.now()
        val nearest = lessons
            .filter { it.date != null && !it.date!!.isBefore(today) }
            .sortedWith(compareBy<com.github.kirillmorti.bilimclass.domain.model.Lesson> { it.date }
                .thenBy { it.timeStart })
            .firstOrNull()
        val countdown = nearest?.let { lesson ->
            val startTime = lesson.timeStart ?: return@let null
            val endTime = lesson.timeEnd ?: return@let null
            if (lesson.date != today) return@let null
            val start = today.atTime(startTime)
            val end = today.atTime(endTime)
            when {
                now.isBefore(start) -> context.getString(
                    R.string.widget_in_minutes,
                    Duration.between(now, start).toMinutes().coerceAtLeast(1),
                )
                now.isBefore(end) -> context.getString(
                    R.string.widget_now_left,
                    Duration.between(now, end).toMinutes().coerceAtLeast(1),
                )
                else -> null
            }
        }

        provideContent {
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .cornerRadius(28.dp)
                        .background(GlanceTheme.colors.surfaceVariant)
                        .padding(16.dp)
                        .clickable(actionStartActivity<MainActivity>()),
                ) {
                    Text(
                        context.getString(R.string.widget_header, formatDate(today)),
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontWeight = FontWeight.Bold),
                    )
                    Spacer(GlanceModifier.height(8.dp))
                    if (nearest == null) {
                        Text(
                            context.getString(R.string.widget_no_lessons),
                            style = TextStyle(color = GlanceTheme.colors.onSurface),
                        )
                    } else {
                        Text(
                            nearest.title,
                            style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold),
                        )
                        Text(
                            context.getString(
                                R.string.widget_lesson_meta,
                                formatTime(nearest.timeStart),
                                formatTime(nearest.timeEnd),
                                nearest.cabinet?.takeIf { it.isNotBlank() } ?: cabinetUnspecified,
                            ),
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant),
                        )
                        if (countdown != null) {
                            Text(
                                countdown,
                                style = TextStyle(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                    Spacer(GlanceModifier.height(8.dp))
                    val top = subjects.filter { it.averagePercent != null }
                        .sortedByDescending { it.averagePercent }
                        .take(3)
                    top.forEach { subject ->
                        Row(GlanceModifier.fillMaxWidth()) {
                            Text(
                                subject.name.take(14),
                                modifier = GlanceModifier.defaultWeight(),
                                style = TextStyle(color = GlanceTheme.colors.onSurface),
                            )
                            Text(
                                "${subject.averagePercent?.pretty() ?: "—"}%",
                                style = TextStyle(color = GlanceTheme.colors.primary),
                            )
                        }
                    }
                    if (top.isEmpty()) {
                        Text(
                            context.getString(R.string.widget_no_marks),
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant),
                        )
                    }
                }
            }
        }
    }
}

class BilimClassWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BilimClassWidget()
}

/** Периодическое обновление: сервер+кэш, затем перерисовка всех экземпляров виджета. */
class WidgetUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as BilimClassApp
        app.container.syncUseCase()
        val ids = GlanceAppWidgetManager(applicationContext).getGlanceIds(BilimClassWidget::class.java)
        ids.forEach { BilimClassWidget().update(applicationContext, it) }
        return Result.success()
    }

    companion object {
        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "bilimclass_widget_sync",
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
