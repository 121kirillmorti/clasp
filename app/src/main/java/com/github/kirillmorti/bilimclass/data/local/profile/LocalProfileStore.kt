/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Локальный профиль пользователя: имя и аватар хранятся на устройстве.
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.data.local.profile

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LocalProfile(val name: String = "Ученик", val avatarUri: String? = null)

class LocalProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("bilimclass_profile", Context.MODE_PRIVATE)
    private val _profile = MutableStateFlow(
        LocalProfile(
            name = prefs.getString("name", "Ученик") ?: "Ученик",
            avatarUri = prefs.getString("avatar", null),
        )
    )
    val profile: StateFlow<LocalProfile> = _profile.asStateFlow()

    fun setName(name: String) {
        prefs.edit().putString("name", name).apply()
        _profile.value = _profile.value.copy(name = name)
    }

    fun setAvatar(uri: Uri?) {
        val value = uri?.toString()
        prefs.edit().putString("avatar", value).apply()
        _profile.value = _profile.value.copy(avatarUri = value)
    }
}