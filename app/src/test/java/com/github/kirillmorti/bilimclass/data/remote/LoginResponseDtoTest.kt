/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Regression test: user_info.school is an object, not a string.
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.data.remote

import com.github.kirillmorti.bilimclass.data.remote.dto.LoginResponseDto
import org.junit.Assert.assertEquals
import org.junit.Test

class LoginResponseDtoTest {

    @Test
    fun `user_info with nested objects parses without SerializationException`() {
        val raw = """
            {
              "access_token": "access-1",
              "refresh_token": "refresh-1",
              "exp_time": "2026-12-01T00:00:00Z",
              "user_info": {
                "login": "estor",
                "role": "student",
                "school": {"schoolId": 15963, "name": "School"},
                "group": {"id": 77},
                "studentInfo": {"userId": 42, "studentGroupUuids": ["group-1", "group-2"]}
              }
            }
        """.trimIndent()

        val dto = AppJson.decodeFromString<LoginResponseDto>(raw)
        val user = dto.effectiveUser()!!

        assertEquals("access-1", dto.effectiveAccess())
        assertEquals("refresh-1", dto.effectiveRefresh())
        assertEquals("estor", user.displayLogin())
        assertEquals("student", user.roleName())
        assertEquals("15963", user.schoolId())
        assertEquals("77", user.groupId())
        assertEquals("42", user.studentUserId())
        assertEquals("group-1", user.studentGroupUuid())
    }
}
