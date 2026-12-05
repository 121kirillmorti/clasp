/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Локальный профиль пользователя: имя, ник, класс, школа и аватар хранятся на устройстве.
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.data.local.profile

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LocalProfile(
    val name: String = "Ученик",
    val avatarUri: String? = null,
    val className: String = "",
    val schoolNumber: String = "",
    val nickname: String = "",
)

class LocalProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("bilimclass_profile", Context.MODE_PRIVATE)
    private val _profile = MutableStateFlow(readProfile())
    val profile: StateFlow<LocalProfile> = _profile.asStateFlow()

    private fun readProfile(): LocalProfile = LocalProfile(
        name = prefs.getString(KEY_NAME, DEFAULT_NAME)?.takeIf { it.isNotBlank() } ?: DEFAULT_NAME,
        avatarUri = prefs.getString(KEY_AVATAR, null),
        className = prefs.getString(KEY_CLASS, "") ?: "",
        schoolNumber = prefs.getString(KEY_SCHOOL, "") ?: "",
        nickname = prefs.getString(KEY_NICKNAME, "") ?: "",
    )

    fun setName(name: String) {
        val clean = name.trim().ifBlank { DEFAULT_NAME }
        prefs.edit().putString(KEY_NAME, clean).apply()
        _profile.value = _profile.value.copy(name = clean)
    }

    fun setAvatar(uri: Uri?) {
        val value = uri?.toString()
        prefs.edit().putString(KEY_AVATAR, value).apply()
        _profile.value = _profile.value.copy(avatarUri = value)
    }

    fun updateDetails(
        name: String,
        className: String,
        schoolNumber: String,
        nickname: String = _profile.value.nickname,
    ) {
        val cleanName = name.trim().ifBlank { DEFAULT_NAME }
        val cleanClass = className.trim()
        val cleanSchool = schoolNumber.trim()
        val cleanNick = nickname.trim()
        prefs.edit()
            .putString(KEY_NAME, cleanName)
            .putString(KEY_CLASS, cleanClass)
            .putString(KEY_SCHOOL, cleanSchool)
            .putString(KEY_NICKNAME, cleanNick)
            .apply()
        _profile.value = _profile.value.copy(
            name = cleanName,
            className = cleanClass,
            schoolNumber = cleanSchool,
            nickname = cleanNick,
        )
    }

    fun clear() {
        prefs.edit().clear().apply()
        _profile.value = LocalProfile()
    }

    private companion object {
        const val DEFAULT_NAME = "Ученик"
        const val KEY_NAME = "name"
        const val KEY_AVATAR = "avatar"
        const val KEY_CLASS = "class_name"
        const val KEY_SCHOOL = "school_number"
        const val KEY_NICKNAME = "nickname"
    }
}
