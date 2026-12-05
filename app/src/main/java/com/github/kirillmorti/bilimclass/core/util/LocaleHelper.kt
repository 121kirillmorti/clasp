/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Локализация интерфейса: русский / казахский.
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.core.util

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.webkit.WebView
import java.util.Locale

private const val PREFS = "bilimclass_locale"
private const val KEY_LANG = "lang"

private fun prefs(context: Context): SharedPreferences =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

fun savedLanguage(context: Context): String =
    prefs(context).getString(KEY_LANG, "ru") ?: "ru"

fun saveLanguage(context: Context, lang: String) {
    prefs(context).edit().putString(KEY_LANG, lang).apply()
}

fun applyLanguage(context: Context): Context {
    val lang = savedLanguage(context)
    val locale = if (lang == "kk") Locale("kk", "KZ") else Locale("ru", "RU")
    Locale.setDefault(locale)
    val config = context.resources.configuration
    config.setLocale(locale)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        context.createConfigurationContext(config)
    } else {
        @Suppress("DEPRECATION")
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
        context
    }
}

/** WebView тоже должен загружаться с нужным языком (для okulyk.kz). */
fun webViewLocale(lang: String): String = if (lang == "kk") "kk-KZ" else "ru-RU"

/** Ближайшая Activity — нужна для recreate() после смены языка. */
fun Context.findActivity(): android.app.Activity? {
    var ctx: Context = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Suppress("unused")
private fun configureWebViewLocale(webView: WebView, context: Context) {
    webView.settings.userAgentString = webView.settings.userAgentString + " " + webViewLocale(savedLanguage(context))
}