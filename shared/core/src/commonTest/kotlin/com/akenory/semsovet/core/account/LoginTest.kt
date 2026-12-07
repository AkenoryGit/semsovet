package com.akenory.semsovet.core.account

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LoginTest {
    @Test
    fun emailIsKeyInLowercase() {
        assertEquals("pasha@example.com", Emails.normalize("  Pasha@Example.COM "))
        assertEquals("anya.v+gifts@mail.example.ru", Emails.normalize("anya.v+gifts@mail.example.ru"))
    }

    @Test
    fun badEmailsAreRejected() {
        for (bad in listOf("", "   ", "pasha", "pasha@", "@example.com", "pasha@example", "pa sha@example.com", "pasha@@example.com")) {
            assertNull(Emails.normalize(bad), "«$bad»")
        }
        val long = "a".repeat(250) + "@b.ru"
        assertNull(Emails.normalize(long))
    }

    @Test
    fun codeIsSixDigits() {
        assertEquals("481516", LoginCodes.clean("481 516"))
        assertEquals("481516", LoginCodes.clean("Код: 481-516."))
        assertEquals("123456", LoginCodes.clean("1234567"))
        assertTrue(LoginCodes.isComplete("000000"))
        assertFalse(LoginCodes.isComplete("48151"))
        assertFalse(LoginCodes.isComplete("48151a"))
        assertFalse(LoginCodes.isComplete("4815160"))
    }
}
