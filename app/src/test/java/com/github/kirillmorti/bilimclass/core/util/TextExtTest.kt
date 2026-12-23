/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Unit-тесты парсинга дат из ответов BilimClass. Contains no code from the official app.
 */
package com.github.kirillmorti.bilimclass.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate

class TextExtTest {

    @Test
    fun `schedule dateFormat dd dot MM dot yyyy is parsed`() {
        assertEquals(LocalDate.of(2026, 11, 29), parseDateOrNull("29.11.2026"))
    }

    @Test
    fun `iso and unix timestamp dates are still parsed`() {
        assertEquals(LocalDate.of(2026, 11, 29), parseDateOrNull("2026-11-29"))
        assertEquals(LocalDate.of(2026, 11, 29), parseDateOrNull("2026-11-29T10:15:00"))
        assertNotNull(parseDateOrNull("1781463600"))
    }
}
