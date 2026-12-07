package com.akenory.semsovet.core.family

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Ссылки приглашений и входа по QR: какие разбираются и какие — нет. */
class LinksTest {
    private val code = "7q4km2abcdefghjk0123vwxy"

    @Test
    fun linksRoundTrip() {
        assertEquals("https://semsovet.planovo-app.ru/i/$code", Links.invite(code))
        assertEquals(FamilyLink.Invite(code), Links.parse(Links.invite(code)))
        assertEquals(FamilyLink.ChildLogin(code), Links.parse(Links.childLogin(code)))
        assertEquals("semsovet://i/$code", Links.inApp(FamilyLink.Invite(code)))
        assertEquals("semsovet://q/$code", Links.inApp(FamilyLink.ChildLogin(code)))
        assertEquals(FamilyLink.ChildLogin(code), Links.parse("semsovet://q/$code"))
    }

    @Test
    fun forgivingAboutHowLinkArrived() {
        val upper = code.uppercase()
        listOf(
            " https://semsovet.planovo-app.ru/i/$code \n",
            "http://semsovet.planovo-app.ru/i/$code",
            "semsovet.planovo-app.ru/i/$code",
            "HTTPS://Semsovet.Planovo-App.ru/I/$upper",
            "https://semsovet.planovo-app.ru/i/$code/",
            "https://semsovet.planovo-app.ru/i/$code?utm=tg#x",
            "SEMSOVET://i/$code",
        ).forEach { assertEquals(FamilyLink.Invite(code), Links.parse(it), it) }
    }

    @Test
    fun strangersAreNotLinks() {
        listOf(
            "",
            code,
            "https://planovo-app.ru/i/$code",
            "https://semsovet.planovo-app.ru.evil.example/i/$code",
            "https://evil.example/semsovet.planovo-app.ru/i/$code",
            "https://semsovet.planovo-app.ru/x/$code",
            "https://semsovet.planovo-app.ru/i/${code.drop(1)}",
            "https://semsovet.planovo-app.ru/i/${code.dropLast(1)}u",
            "https://semsovet.planovo-app.ru/i/$code/extra",
            "https://semsovet.planovo-app.ru/i",
            "semsovet://i/",
            "WIFI:S:Home;T:WPA;P:secret;;",
        ).forEach { assertNull(Links.parse(it), it) }
    }

    @Test
    fun codesFromRandomBytes() {
        repeat(200) {
            val code = Links.encode(Random.nextBytes(15))
            assertEquals(Links.CODE_LENGTH, code.length)
            assertTrue(Links.isCode(code), code)
            assertEquals(FamilyLink.Invite(code), Links.parse(Links.invite(code)))
        }
        assertEquals("0".repeat(24), Links.encode(ByteArray(15)))
        assertEquals("z".repeat(24), Links.encode(ByteArray(15) { -1 }))
        // 00001000 10000110 01000010 → 00001 00010 00011 00100 0010(0): пять бит на знак, старшие первыми.
        assertEquals("12344", Links.encode(byteArrayOf(0x08, 0x86.toByte(), 0x42)))
        assertEquals(32, Links.ALPHABET.toSet().size)
        assertTrue(Links.ALPHABET.none { it in "ilou" })
    }

    @Test
    fun linkInsideMessage() {
        val code = "7q4km2" + "0".repeat(18)
        assertEquals(FamilyLink.Invite(code), Links.find("Паша зовёт вас в Семсовет: https://semsovet.planovo-app.ru/i/$code."))
        assertEquals(FamilyLink.ChildLogin(code), Links.find("(semsovet://q/$code)"))
        assertEquals(null, Links.find("Приходи в гости https://example.com/i/$code"))
    }
}
