/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Single Activity hosting Compose. Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.github.kirillmorti.bilimclass.BilimClassApp
import com.github.kirillmorti.bilimclass.core.designsystem.BilimClassTheme
import com.github.kirillmorti.bilimclass.di.AppViewModelFactory
import com.github.kirillmorti.bilimclass.presentation.navigation.AppNavHost

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.github.kirillmorti.bilimclass.core.util.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as BilimClassApp).container
        val factory = AppViewModelFactory(container)

        setContent {
            val theme by container.settings.observeTheme().collectAsState()
            BilimClassTheme(settings = theme) {
                AppNavHost(factory = factory, session = container.session.sessionInfo())
            }
        }
    }
}
