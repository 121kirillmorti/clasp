/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.core.util

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** «Математика» часто приходит с хвостовым пробелом — чистим перед группировкой. */
fun String?.cleanLabel(): String =
    this?.trim()?.replace(Regex("\\s+"), " ").orEmpty()

/** Безопасный парсинг чисел: server может прислать и 5, и "5", и "4,5". */
fun String?.flexibleDouble(): Double? {
    if (this.isNullOrBlank()) return null
    val normalized = replace(',', '.')
        .replace(Regex("[^0-9.\\-]"), "")
    return normalized.toDoubleOrNull()
}

fun Double?.safePercent(max: Double?): Double? {
    val value = this
    val denominator = max
    if (value == null || denominator == null || denominator <= 0.0) return null
    return ((value / denominator) * 100.0).coerceIn(0.0, 100.0)
}

fun Double?.toFivePoint(): Double? = this?.let { (it * 5.0 * 100.0).roundToInt() / 100.0 }

fun Double?.pretty(): String = when {
    this == null -> "—"
    this % 1.0 == 0.0 -> this.toInt().toString()
    else -> String.format("%.2f", this).trimEnd('0').trimEnd('.')
}

fun parseDateOrNull(raw: String?): LocalDate? {
    if (raw.isNullOrBlank()) return null
    val value = raw.trim()
    return runCatching {
        LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME).toLocalDate()
    }.getOrElse {
        runCatching {
            LocalDate.parse(value.take(10), DateTimeFormatter.ISO_LOCAL_DATE)
        }.getOrElse {
            // BilimClass schedule: days[].dateFormat = "29.11.2026".
            runCatching {
                LocalDate.parse(value.take(10), DateTimeFormatter.ofPattern("dd.MM.yyyy"))
            }.getOrElse {
                // Иногда день приходит Unix-timestamp в секундах.
                runCatching {
                    java.time.Instant.ofEpochSecond(value.toLong())
                        .atZone(java.time.ZoneId.systemDefault())
                        .toLocalDate()
                }.getOrNull()
            }
        }
    }
}

fun parseTimeOrNull(raw: String?): LocalTime? {
    if (raw.isNullOrBlank()) return null
    val candidate = if (raw.contains('T')) raw.substringAfter('T') else raw
    return runCatching { LocalTime.parse(candidate.take(5), DateTimeFormatter.ofPattern("HH:mm")) }
        .getOrElse { runCatching { LocalTime.parse(candidate.take(5)) }.getOrNull() }
}

fun formatTime(time: LocalTime?): String =
    time?.format(DateTimeFormatter.ofPattern("HH:mm")).orPlaceholder()

fun formatDate(date: LocalDate?): String =
    date?.format(DateTimeFormatter.ofPattern("d MMM", java.util.Locale.getDefault())).orPlaceholder()

fun String?.orPlaceholder(placeholder: String = "—"): String =
    if (this.isNullOrBlank()) placeholder else this

/** Убирает мусорный комментарий вида null / "null" / пустые кавычки. */
fun String?.cleanComment(): String? {
    val trimmed = this?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    return trimmed
}

/** "минус 5" -> "-5", защита от неожиданных форматов. */
fun parseDurationMinutes(raw: String?): Int? = raw?.flexibleDouble()?.toInt()
