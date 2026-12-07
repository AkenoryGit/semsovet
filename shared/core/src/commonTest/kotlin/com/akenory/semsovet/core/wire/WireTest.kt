package com.akenory.semsovet.core.wire

import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.Rejection
import com.akenory.semsovet.core.sync.Scope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WireTest {
    @Test
    fun clientHeader() {
        val android = ClientInfo.parse("android/0.1.42")!!
        assertEquals(Platform.ANDROID, android.platform)
        assertEquals(AppVersion(0, 1, 42), android.version)
        assertEquals("android/0.1.42", android.header())
        assertEquals(AppVersion(0, 1, 0), ClientInfo.parse(" IOS/0.1.0+28 ")!!.version)
        assertEquals(Platform.IOS, ClientInfo.parse("ios/0.1.0+28")!!.platform)
        for (bad in listOf(null, "", "android", "android/", "web/0.1.0", "android/0.1", "android/0.1.x", "android/0.1.2/3")) {
            assertNull(ClientInfo.parse(bad), "«$bad»")
        }
    }

    @Test
    fun versionsCompareByNumbersNotText() {
        assertTrue(AppVersion.parse("0.1.10")!! > AppVersion.parse("0.1.9")!!)
        assertTrue(AppVersion.parse("0.2.0")!! > AppVersion.parse("0.1.99")!!)
        assertEquals(0, AppVersion.parse("0.1.42-debug")!!.compareTo(AppVersion(0, 1, 42)))
        assertTrue(AppVersion.ZERO <= AppVersion(0, 0, 1))
    }

    @Test
    fun iosVersionCarriesBuildNumber() {
        // MARKETING_VERSION 0.1.0 не растёт — третье число берётся из номера сборки.
        assertEquals("0.1.28", AppVersion.ios("0.1.0", "28").toString())
        assertEquals("0.2.140", AppVersion.ios("0.2.0", "140").toString())
        assertEquals("0.1.0", AppVersion.ios("0.1.0", null).toString())
        assertEquals("0.1.0", AppVersion.ios("0.1.0", "abc").toString())
        assertEquals("0.0.5", AppVersion.ios(null, "5").toString())
        assertTrue(AppVersion.ios("0.1.0", "29") > AppVersion.ios("0.1.0", "28"))
    }

    @Test
    fun jsonBothWays() {
        val login = LoginResponse("ss1_abc", Account("p1", "pasha@example.com", ""))
        val text = WireJson.encodeToString(LoginResponse.serializer(), login)
        assertEquals(login, WireJson.decodeFromString(LoginResponse.serializer(), text))
        val device = DeviceInfo(7, "Samsung SM-F976B", Platform.IOS, 1_700_000_000_000, 1_700_000_360_000, current = true)
        val list = WireJson.encodeToString(DeviceList.serializer(), DeviceList(listOf(device)))
        assertTrue("\"platform\":\"ios\"" in list, list)
        assertEquals(device, WireJson.decodeFromString(DeviceList.serializer(), list).devices.single())
    }

    @Test
    fun familyJson() {
        val state = FamilyState(
            account = Account("p1", "pasha@example.com", "Паша"),
            family = FamilyInfo(
                id = "f1", name = "Семья Ивановых", ownerId = "p1", version = 3,
                members = listOf(MemberInfo("p1", "Паша", Role.ADULT, hasApp = true, joinedAt = 1), MemberInfo("t1", "Тёма", Role.CHILD, hasApp = false, joinedAt = 2)),
                invites = listOf(PendingInvite(5, Role.RELATIVE, "p1", 1_700_000_000_000)),
            ),
        )
        val text = WireJson.encodeToString(FamilyState.serializer(), state)
        assertTrue("\"role\":\"relative\"" in text && "\"role\":\"child\"" in text, text)
        assertTrue("notice" !in text && "deleteAt" !in text, "пустое не пишется: $text")
        assertEquals(state, WireJson.decodeFromString(FamilyState.serializer(), text))
        // Старый ответ /auth/me без deleteAt читается.
        assertNull(WireJson.decodeFromString(Account.serializer(), """{"personId":"p1","email":null,"name":""}""").deleteAt)
    }

    @Test
    fun newFieldsFromServerDoNotBreakOldApp() {
        val text = """{"personId":"p1","email":null,"name":"Паша","familyId":"f1","role":"adult"}"""
        assertEquals(Account("p1", null, "Паша"), WireJson.decodeFromString(Account.serializer(), text))
        val error = WireJson.decodeFromString(ErrorBody.serializer(), """{"code":"too_many","message":"Слишком часто","retryAfter":42}""")
        assertEquals(42, error.retryAfter)
        assertNull(WireJson.decodeFromString(ErrorBody.serializer(), """{"code":"x","message":"y"}""").retryAfter)
    }

    /** Правка в пути и обратно (шаг 1.9): испорченную область или метку телефон пропускает, а не падает. */
    @Test
    fun syncJson() {
        val vote = Change(Scope.gift("anya"), "vote", "v1", "value", null, Hlc(1_765_000_000_000L, 2, "fold"))
        val wire = WireChange.of(vote)
        assertEquals(vote, WireJson.decodeFromString(WireChange.serializer(), WireJson.encodeToString(WireChange.serializer(), wire)).change())
        assertNull(wire.copy(scope = "garden").change())
        assertNull(wire.copy(hlc = "вчера").change())

        val pushed = PushResponse(1, listOf(RejectedChange(wire, "NO_ACCESS"), RejectedChange(wire, "НОВАЯ"), RejectedChange(wire.copy(hlc = ""), "BAD_FIELD")))
        assertEquals(listOf(vote to Rejection.NO_ACCESS, vote to Rejection.BAD_FIELD), pushed.result().rejected)

        val page = PullResponse(listOf(wire, wire.copy(scope = "garden")), next = 7, hasMore = true, visible = listOf("family", "gift:anya", "garden"))
        assertEquals(listOf(vote), page.page().changes)
        assertEquals(setOf(Scope.Family, Scope.gift("anya")), page.page().visible)
    }
}
