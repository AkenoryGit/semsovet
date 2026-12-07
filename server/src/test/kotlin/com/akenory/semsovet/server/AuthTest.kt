package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CodeRequest
import com.akenory.semsovet.core.wire.CodeSent
import com.akenory.semsovet.core.wire.DeviceList
import com.akenory.semsovet.core.wire.ErrorBody
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.core.wire.VerifyRequest
import com.akenory.semsovet.core.wire.WireJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Вход (шаг 1.7, 01-family п. 1.1): код на почту, токены телефонов, «Мои телефоны», выход, пределы и ошибки.
 * Сервер — настоящий, база — настоящий PostgreSQL 16, почта — в памяти.
 */
class AuthTest {
    /** Почта в памяти: письма по порядку; [fail] — следующее письмо «не уходит». */
    private class MemoryMailer : Mailer {
        val letters = mutableListOf<Triple<String, String, String>>()
        var fail = false

        override suspend fun send(to: String, subject: String, text: String) {
            if (fail) throw MailException("smtp.example: 421 попробуйте позже")
            letters += Triple(to, subject, text)
        }

        /** Код из последнего письма на [to]. */
        fun code(to: String): String = Regex("""\b(\d{6})\b""").find(letters.last { it.first == to }.third)!!.groupValues[1]
    }

    private class Kit(val app: ApplicationTestBuilder, val mailer: MemoryMailer, val database: Database) {
        val http: HttpClient = app.createClient { install(ContentNegotiation) { json(WireJson) } }

        suspend fun requestCode(email: String, ip: String? = null, client: String? = ANDROID): HttpResponse =
            http.post("/auth/code") {
                client?.let { header(ClientInfo.HEADER, it) }
                ip?.let { header("X-Forwarded-For", "203.0.113.9, $it") }
                contentType(ContentType.Application.Json)
                setBody(CodeRequest(email))
            }

        suspend fun verify(email: String, code: String, device: String = "Samsung SM-F976B", client: String = ANDROID): HttpResponse =
            http.post("/auth/verify") {
                header(ClientInfo.HEADER, client)
                contentType(ContentType.Application.Json)
                setBody(VerifyRequest(email, code, device))
            }

        /** Войти целиком: код, письмо, проверка. Пределы «раз в минуту» сдвигаются назад — тест не ждёт. */
        suspend fun signIn(email: String, device: String = "Samsung SM-F976B", client: String = ANDROID): LoginResponse {
            olderSends()
            assertEquals(HttpStatusCode.OK, requestCode(email, client = client).status)
            val response = verify(email, mailer.code(email.trim().lowercase()), device, client)
            assertEquals(HttpStatusCode.OK, response.status)
            return response.body()
        }

        suspend fun get(path: String, token: String?, client: String = ANDROID): HttpResponse =
            http.get(path) {
                header(ClientInfo.HEADER, client)
                token?.let { bearerAuth(it) }
            }

        suspend fun devices(token: String): DeviceList = get("/auth/devices", token).body()

        /** Все отправленные коды — на [minutes] минут раньше: так проверяются пределы без ожидания. */
        fun olderSends(minutes: Int = 2) = database.txBlocking {
            it.update("UPDATE login_send SET sent_at = sent_at - make_interval(mins => ?)", minutes)
        }
    }

    private fun auth(
        mailer: MemoryMailer = MemoryMailer(),
        minVersions: Map<Platform, AppVersion> = emptyMap(),
        mail: Boolean = true,
        test: suspend Kit.() -> Unit,
    ) = testApplication {
        val database = Database.connect(TestDb.fresh())
        application { semsovet(Services(database, if (mail) mailer else NoMailer, minVersions), version = "0.1.77") }
        Kit(this, mailer, database).test()
    }

    private suspend fun HttpResponse.error(): ErrorBody = body()

    @Test
    fun codeByMailThenSignIn() = auth {
        val sent = requestCode("  Pasha@Example.com ")
        assertEquals(HttpStatusCode.OK, sent.status)
        assertEquals(CodeSent(resendSeconds = 60, validMinutes = 10), sent.body())
        val (to, subject, text) = mailer.letters.single()
        assertEquals("pasha@example.com", to)
        val code = mailer.code("pasha@example.com")
        assertEquals("Код для входа в Семсовет: $code", subject)
        assertTrue("Он действует 10 минут." in text, text)

        val login: LoginResponse = verify("pasha@example.com", code).body()
        assertTrue(login.token.startsWith("ss1_"), login.token)
        assertEquals("pasha@example.com", login.account.email)
        assertEquals("", login.account.name)
        assertTrue(Regex("^[0-9a-f]{32}$").matches(login.account.personId), login.account.personId)

        val me: Account = get("/auth/me", login.token).body()
        assertEquals(login.account, me)
        val device = devices(login.token).devices.single()
        assertEquals("Samsung SM-F976B", device.name)
        assertEquals(Platform.ANDROID, device.platform)
        assertTrue(device.current)
        assertTrue(device.lastSeenAt >= device.signedInAt)
    }

    @Test
    fun samePersonOnSecondPhoneHasOwnToken() = auth {
        val fold = signIn("pasha@example.com")
        val iphone = signIn("PASHA@example.com", device = "iPhone · iOS 26.5", client = IOS)
        assertNotEquals(fold.token, iphone.token)
        assertEquals(fold.account.personId, iphone.account.personId)
        val anya = signIn("anya@example.com")
        assertNotEquals(fold.account.personId, anya.account.personId)

        val seenFromIphone = devices(iphone.token).devices
        assertEquals(listOf("iPhone · iOS 26.5", "Samsung SM-F976B"), seenFromIphone.map { it.name })
        assertEquals(listOf(true, false), seenFromIphone.map { it.current })
        assertEquals(listOf(Platform.IOS, Platform.ANDROID), seenFromIphone.map { it.platform })
        assertEquals("Samsung SM-F976B", devices(fold.token).devices.first().name)
        // Телефоны Ани в «Мои телефоны» Паши не попадают.
        assertEquals(1, devices(anya.token).devices.size)
    }

    @Test
    fun wrongCodeUsesAttemptsThenCodeIsGone() = auth {
        requestCode("pasha@example.com")
        val right = mailer.code("pasha@example.com")
        val wrong = if (right == "000000") "111111" else "000000"
        for (left in 4 downTo 1) {
            val response = verify("pasha@example.com", wrong)
            assertEquals(HttpStatusCode.BadRequest, response.status)
            assertEquals(ErrorBody(ErrorCodes.WRONG_CODE, "Неверный код. Осталось попыток: $left"), response.error())
        }
        assertEquals(ErrorCodes.CODE_EXPIRED, verify("pasha@example.com", wrong).error().code)
        // Пятая неверная попытка стирает код: верный уже не подходит.
        assertEquals(ErrorCodes.CODE_EXPIRED, verify("pasha@example.com", right).error().code)
        assertEquals(ErrorCodes.WRONG_CODE, run { olderSends(); requestCode("pasha@example.com"); verify("pasha@example.com", "12345").error().code })
    }

    @Test
    fun codeIsSingleUseAndExpires() = auth {
        requestCode("pasha@example.com")
        val code = mailer.code("pasha@example.com")
        assertEquals(HttpStatusCode.OK, verify("pasha@example.com", code).status)
        assertEquals(ErrorCodes.CODE_EXPIRED, verify("pasha@example.com", code).error().code)

        olderSends()
        requestCode("pasha@example.com")
        database.txBlocking { it.update("UPDATE login_code SET expires_at = now() - interval '1 second'") }
        assertEquals(ErrorCodes.CODE_EXPIRED, verify("pasha@example.com", mailer.code("pasha@example.com")).error().code)
        // Кода для адреса не было вовсе.
        assertEquals(ErrorCodes.CODE_EXPIRED, verify("nina@example.com", "123456").error().code)
    }

    @Test
    fun newCodeReplacesOld() = auth {
        requestCode("pasha@example.com")
        val first = mailer.code("pasha@example.com")
        olderSends()
        requestCode("pasha@example.com")
        val second = mailer.code("pasha@example.com")
        if (first != second) assertEquals(ErrorCodes.WRONG_CODE, verify("pasha@example.com", first).error().code)
        assertEquals(HttpStatusCode.OK, verify("pasha@example.com", second).status)
    }

    @Test
    fun oneCodeAMinuteAndFiveAnHour() = auth {
        assertEquals(HttpStatusCode.OK, requestCode("pasha@example.com").status)
        val again = requestCode("pasha@example.com")
        assertEquals(HttpStatusCode.TooManyRequests, again.status)
        val error = again.error()
        assertEquals(ErrorCodes.TOO_MANY, error.code)
        assertTrue(error.retryAfter!! in 55..60, "${error.retryAfter}")
        assertEquals(error.retryAfter.toString(), again.headers[HttpHeaders.RetryAfter])
        assertTrue(error.message.startsWith("Слишком часто — попробуйте через ") && error.message.endsWith("секунд"), error.message)
        assertEquals(1, mailer.letters.size)

        repeat(4) {
            olderSends()
            assertEquals(HttpStatusCode.OK, requestCode("pasha@example.com").status)
        }
        olderSends()
        val sixth = requestCode("pasha@example.com")
        assertEquals(HttpStatusCode.TooManyRequests, sixth.status)
        // Первое письмо — 10 минут назад: следующее можно через 50 минут.
        assertEquals("Слишком часто — попробуйте через 50 минут", sixth.error().message)
        // Другой адрес — свой предел.
        assertEquals(HttpStatusCode.OK, requestCode("anya@example.com").status)
    }

    @Test
    fun twentyCodesAnHourFromOneAddress() = auth {
        repeat(Logins.PER_IP_HOUR) { assertEquals(HttpStatusCode.OK, requestCode("p$it@example.com", ip = "198.51.100.7").status) }
        assertEquals(HttpStatusCode.TooManyRequests, requestCode("nina@example.com", ip = "198.51.100.7").status)
        // Берётся адрес, который дописал Caddy (последний), а не первый, который мог прислать сам телефон.
        assertEquals(HttpStatusCode.OK, requestCode("nina@example.com", ip = "198.51.100.8").status)
    }

    @Test
    fun failedLetterCanBeRequestedAgainAtOnce() = auth {
        mailer.fail = true
        val failed = requestCode("pasha@example.com")
        assertEquals(HttpStatusCode.ServiceUnavailable, failed.status)
        assertEquals(ErrorCodes.MAIL_FAILED, failed.error().code)
        mailer.fail = false
        assertEquals(HttpStatusCode.OK, requestCode("pasha@example.com").status)
        assertEquals(HttpStatusCode.OK, verify("pasha@example.com", mailer.code("pasha@example.com")).status)
    }

    @Test
    fun noMailboxMeansLoginIsOff() = auth(mail = false) {
        val response = requestCode("pasha@example.com")
        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
        assertEquals(ErrorBody(ErrorCodes.MAIL_DISABLED, "Вход по почте пока не настроен"), response.error())
    }

    @Test
    fun badEmail() = auth {
        val response = requestCode("pasha@")
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(ErrorCodes.INVALID_EMAIL, response.error().code)
        assertEquals(ErrorCodes.INVALID_EMAIL, verify("pasha", "123456").error().code)
        assertTrue(mailer.letters.isEmpty())
    }

    @Test
    fun appVersionIsRequiredAndOldAppMustUpdate() = auth(minVersions = mapOf(Platform.ANDROID to AppVersion(0, 1, 50))) {
        val none = requestCode("pasha@example.com", client = null)
        assertEquals(HttpStatusCode.BadRequest, none.status)
        assertEquals(ErrorCodes.NO_CLIENT, none.error().code)
        val old = requestCode("pasha@example.com", client = "android/0.1.49")
        assertEquals(HttpStatusCode.UpgradeRequired, old.status)
        assertEquals(ErrorBody(ErrorCodes.UPDATE_REQUIRED, "Обновите Семсовет до версии 0.1.50 или новее"), old.error())
        // Предел — только для Android; iPhone той же версии работает.
        assertEquals(HttpStatusCode.OK, requestCode("pasha@example.com", client = "ios/0.1.0+28").status)
        assertEquals(HttpStatusCode.OK, run { olderSends(); requestCode("anya@example.com", client = "android/0.1.50") }.status)
        assertTrue(mailer.letters.size == 2)
    }

    @Test
    fun withoutValidTokenIsUnauthorized() = auth {
        for (token in listOf(null, "", "ss1_", "Bearer", "ss1_" + "A".repeat(43))) {
            val response = get("/auth/me", token?.takeIf { it.isNotEmpty() })
            assertEquals(HttpStatusCode.Unauthorized, response.status, "«$token»")
            assertEquals(ErrorBody(ErrorCodes.UNAUTHORIZED, "Вход устарел — войдите заново"), response.error())
        }
        val login = signIn("pasha@example.com")
        assertEquals(HttpStatusCode.OK, get("/auth/me", login.token).status)
        assertEquals(HttpStatusCode.OK, http.get("/auth/me") { header(ClientInfo.HEADER, ANDROID); header(HttpHeaders.Authorization, "bearer ${login.token}") }.status)
        // Без версии приложения — не 401, а «нет версии»: вход ещё действует.
        assertEquals(ErrorCodes.NO_CLIENT, http.get("/auth/me") { bearerAuth(login.token) }.error().code)
    }

    @Test
    fun signOutLostPhoneFromMyPhones() = auth {
        val fold = signIn("pasha@example.com")
        val lost = signIn("pasha@example.com", device = "iPhone · iOS 26.5", client = IOS)
        val anya = signIn("anya@example.com")
        val lostId = devices(fold.token).devices.single { !it.current }.id

        assertEquals(HttpStatusCode.OK, http.delete("/auth/devices/$lostId") { header(ClientInfo.HEADER, ANDROID); bearerAuth(fold.token) }.status)
        assertEquals(HttpStatusCode.Unauthorized, get("/auth/me", lost.token, IOS).status)
        assertEquals(HttpStatusCode.OK, get("/auth/me", fold.token).status)
        assertEquals(1, devices(fold.token).devices.size)
        val again = http.delete("/auth/devices/$lostId") { header(ClientInfo.HEADER, ANDROID); bearerAuth(fold.token) }
        assertEquals(HttpStatusCode.NotFound, again.status)
        assertEquals(ErrorCodes.DEVICE_NOT_FOUND, again.error().code)

        // Чужой телефон вывести нельзя.
        val anyaPhone = devices(anya.token).devices.single().id
        assertEquals(HttpStatusCode.NotFound, http.delete("/auth/devices/$anyaPhone") { header(ClientInfo.HEADER, ANDROID); bearerAuth(fold.token) }.status)
        assertEquals(HttpStatusCode.OK, get("/auth/me", anya.token).status)
        assertEquals(HttpStatusCode.NotFound, http.delete("/auth/devices/abc") { header(ClientInfo.HEADER, ANDROID); bearerAuth(fold.token) }.status)
    }

    @Test
    fun logoutEndsOnlyThisPhone() = auth {
        val fold = signIn("pasha@example.com")
        val iphone = signIn("pasha@example.com", client = IOS)
        assertEquals(HttpStatusCode.OK, http.post("/auth/logout") { header(ClientInfo.HEADER, ANDROID); bearerAuth(fold.token) }.status)
        assertEquals(HttpStatusCode.Unauthorized, get("/auth/me", fold.token).status)
        assertEquals(HttpStatusCode.OK, get("/auth/me", iphone.token, IOS).status)
        assertEquals(HttpStatusCode.Unauthorized, http.post("/auth/logout") { header(ClientInfo.HEADER, ANDROID); bearerAuth(fold.token) }.status)
    }

    @Test
    fun databaseKeepsOnlyHashes() = auth {
        requestCode("pasha@example.com")
        val code = mailer.code("pasha@example.com")
        val codeRow = database.txBlocking { c -> c.queryOne("SELECT code_hash FROM login_code") { it.getBytes(1) }!! }
        assertFalse(String(codeRow, Charsets.ISO_8859_1).contains(code))
        val login: LoginResponse = verify("pasha@example.com", code).body()
        val stored = database.txBlocking { c -> c.query("SELECT token_hash FROM device") { it.getBytes(1) } }.single()
        assertTrue(stored.contentEquals(Tokens.hash(login.token)))
        assertFalse(String(stored, Charsets.ISO_8859_1).contains(login.token.removePrefix("ss1_").take(8)))
        // Верный код стёрт.
        assertNull(database.txBlocking { c -> c.queryOne("SELECT 1 FROM login_code") { true } })
    }

    @Test
    fun appUpdateIsSeenAtOnce() = auth {
        val login = signIn("pasha@example.com", client = "android/0.1.40")
        fun version() = database.txBlocking { c -> c.queryOne("SELECT app_version FROM device") { it.getString(1) } }
        assertEquals("0.1.40", version())
        get("/auth/me", login.token, "android/0.1.41")
        assertEquals("0.1.41", version())
    }

    @Test
    fun deviceNameIsOneShortLine() = auth {
        signIn("pasha@example.com", device = "  Samsung\nSM-F976B\u0000 ")
        val long = signIn("pasha@example.com", device = "Ф".repeat(200))
        signIn("pasha@example.com", device = " ", client = IOS)
        val names = devices(long.token).devices.map { it.name }.toSet()
        assertEquals(setOf("Samsung SM-F976B", "Ф".repeat(60), "iPhone"), names)
        assertEquals("Android", Accounts.cleanDeviceName("\t", Platform.ANDROID))
    }

    @Test
    fun brokenAndHugeRequests() = auth {
        val broken = http.post("/auth/code") {
            header(ClientInfo.HEADER, ANDROID)
            contentType(ContentType.Application.Json)
            setBody("""{"mail": 1""")
        }
        assertEquals(HttpStatusCode.BadRequest, broken.status)
        assertEquals(ErrorCodes.BAD_REQUEST, broken.error().code)
        val huge = http.post("/auth/code") {
            header(ClientInfo.HEADER, ANDROID)
            contentType(ContentType.Application.Json)
            setBody("""{"email": "${"a".repeat(MAX_BODY_BYTES.toInt())}@example.com"}""")
        }
        assertEquals(HttpStatusCode.PayloadTooLarge, huge.status)
        assertEquals(ErrorCodes.TOO_LARGE, huge.error().code)
        assertTrue(mailer.letters.isEmpty())
    }

    private companion object {
        const val ANDROID = "android/0.1.77"
        const val IOS = "ios/0.1.0+28"
    }
}
