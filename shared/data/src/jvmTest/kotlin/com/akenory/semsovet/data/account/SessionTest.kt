package com.akenory.semsovet.data.account

import com.akenory.semsovet.core.account.LoginTexts
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.DeviceInfo
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.db.DatabaseFile
import com.akenory.semsovet.data.db.PhoneData
import com.akenory.semsovet.data.db.SemsovetDatabase
import com.akenory.semsovet.data.db.semsovetDatabase
import com.akenory.semsovet.data.net.ApiError
import com.akenory.semsovet.data.net.FakeServer
import com.akenory.semsovet.data.net.MemoryDatabaseFile
import com.akenory.semsovet.data.net.phone
import com.akenory.semsovet.data.net.signedInBox
import io.ktor.http.HttpHeaders
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Вход на телефоне (шаг 1.7а) против сервера в памяти с теми же ответами, что настоящий. */
class SessionTest {
    private val server = FakeServer()
    private val pasha = "pasha@example.com"

    private suspend fun Session.signIn(email: String = pasha) {
        assertIs<Outcome.Ok<*>>(requestCode(email))
        assertIs<Outcome.Ok<*>>(verify(email, FakeServer.CODE))
    }

    @Test
    fun codeRequestCarriesVersionAndCleanEmail() = runTest {
        val phone = server.phone()

        val sent = phone.requestCode("  Pasha@Example.com ")

        assertEquals(Outcome.Ok(CodeRequested(pasha, resendSeconds = 60, validMinutes = 10)), sent)
        assertEquals(listOf(pasha), server.letters)
        val request = server.requests.single()
        assertEquals("android/0.1.42", request.headers[ClientInfo.HEADER])
        assertNull(request.headers[HttpHeaders.Authorization], "до входа токена нет")
    }

    @Test
    fun wrongEmailIsNotSent() = runTest {
        val phone = server.phone()

        assertEquals(Outcome.Failed(Session.FORM, LoginTexts.EMAIL_WRONG), phone.requestCode("pasha@"))
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun codeSignsInAndKeepsTokenInBox() = runTest {
        val box = MemoryBox()
        val file = MemoryDatabaseFile()
        val phone = server.phone(box, file)

        phone.requestCode(pasha)
        val result = phone.verify(pasha, "481 516")

        val account = assertIs<Outcome.Ok<*>>(result).value
        assertEquals(SessionState.SignedIn(server.people.getValue(pasha).let { Account(it.id, pasha, "") }), phone.state.value)
        assertEquals(phone.state.value.let { (it as SessionState.SignedIn).account }, account)
        val device = server.devices.single()
        assertEquals(device.token, box.read(Session.TOKEN))
        assertEquals("Samsung SM-F976B", device.name)
        assertEquals(Platform.ANDROID, device.platform)
        assertEquals(1, file.wipes, "перед входом прежние данные телефона стёрты")
    }

    @Test
    fun wrongCodeShowsServerText() = runTest {
        val phone = server.phone()
        phone.requestCode(pasha)

        val wrong = phone.verify(pasha, "000000")

        assertEquals(Outcome.Failed(ErrorCodes.WRONG_CODE, "Неверный код. Осталось попыток: 4"), wrong)
        assertEquals(SessionState.SignedOut, phone.state.value)
        assertEquals(Outcome.Failed(Session.FORM, "Введите все 6 цифр"), phone.verify(pasha, "123"))
    }

    @Test
    fun tooOftenCarriesWait() = runTest {
        val phone = server.phone()
        server.tooManyFor = 42

        val result = assertIs<Outcome.Failed>(phone.requestCode(pasha))

        assertEquals(ErrorCodes.TOO_MANY, result.code)
        assertEquals(42, result.retryAfter)
    }

    @Test
    fun offlineKeepsStateAndSaysSo() = runTest {
        val box = server.signedInBox(pasha)
        val phone = server.phone(box)
        server.offline = true

        assertEquals(Outcome.Failed(ApiError.OFFLINE, LoginTexts.OFFLINE), phone.refresh())
        assertIs<SessionState.SignedIn>(phone.state.value, "без связи вошедший остаётся со своими данными")
        assertNotNull(box.read(Session.TOKEN))
    }

    @Test
    fun startsSignedInWithoutNetwork() {
        server.offline = true
        val phone = server.phone(server.signedInBox(pasha))

        assertEquals(pasha, assertIs<SessionState.SignedIn>(phone.state.value).account.email)
        assertEquals(SessionState.SignedOut, server.phone().state.value)
    }

    @Test
    fun unauthorizedWipesDataAndToken() = runTest {
        val box = server.signedInBox(pasha)
        val file = MemoryDatabaseFile()
        val data = PhoneData(file)
        val phone = Session(server.api(), box, data, "Samsung SM-F976B")
        val wish = Scope.wish("anya")
        data.store().edit(wish, "wish", "plaid", mapOf("title" to "Плед"))
        // С другого телефона этот вывели из «Мои телефоны».
        server.devices.clear()

        val result = phone.devices()

        assertEquals(ErrorCodes.UNAUTHORIZED, assertIs<Outcome.Failed>(result).code)
        assertEquals(SessionState.SignedOut, phone.state.value)
        assertNull(box.read(Session.TOKEN))
        assertNull(box.read(Session.ACCOUNT))
        assertEquals(1, file.wipes)
        assertTrue(data.store().records(wish, "wish").isEmpty(), "данных семьи на телефоне не осталось")
    }

    @Test
    fun oldVersionAsksToUpdateAndKeepsSignIn() = runTest {
        val box = server.signedInBox(pasha)
        val phone = server.phone(box)
        server.minVersion = AppVersion(0, 2, 0)

        phone.refresh()

        assertEquals(SessionState.UpdateRequired("Обновите Семсовет до версии 0.2.0 или новее"), phone.state.value)
        assertNotNull(box.read(Session.TOKEN), "обновление не требует входить заново")

        server.minVersion = null
        phone.refresh()
        assertIs<SessionState.SignedIn>(phone.state.value)
    }

    @Test
    fun oldVersionBeforeSignInAsksToUpdate() = runTest {
        val phone = server.phone(client = ClientInfo(Platform.IOS, AppVersion(0, 1, 27)))
        server.minVersion = AppVersion(0, 1, 28)

        phone.requestCode(pasha)

        assertIs<SessionState.UpdateRequired>(phone.state.value)
        assertEquals("ios/0.1.27", server.requests.single().headers[ClientInfo.HEADER])
        phone.refresh()
        assertEquals(SessionState.SignedOut, phone.state.value, "«Проверить снова» без входа — обратно ко входу")
    }

    @Test
    fun devicesCurrentFirstAndSignOutLostPhone() = runTest {
        val fold = server.phone(server.signedInBox(pasha))
        val iphone = server.otherPhone(pasha, "iPhone · iOS 26.1")
        val iphoneSession = server.phone(MemoryBox(Session.TOKEN to iphone.token, Session.ACCOUNT to """{"personId":"x","email":"$pasha","name":""}"""))

        val list = assertIs<Outcome.Ok<List<DeviceInfo>>>(fold.devices()).value
        assertEquals(listOf(true, false), list.map { it.current })
        assertEquals("iPhone · iOS 26.1", list[1].name)

        assertEquals(Outcome.Ok(Unit), fold.signOutDevice(list[1]))
        assertFalse(server.signedIn(iphone.token))
        // Уже вышел — не ошибка.
        assertEquals(Outcome.Ok(Unit), fold.signOutDevice(list[1]))

        // Потерянный iPhone выходит на связь — стирает данные и показывает вход.
        iphoneSession.refresh()
        assertEquals(SessionState.SignedOut, iphoneSession.state.value)
        assertIs<SessionState.SignedIn>(fold.state.value)
    }

    @Test
    fun logoutWipesEvenOffline() = runTest {
        val box = server.signedInBox(pasha)
        val token = box.read(Session.TOKEN)!!
        val file = MemoryDatabaseFile()
        val phone = server.phone(box, file)
        server.offline = true

        assertEquals(Outcome.Ok(Unit), phone.logout())

        assertEquals(SessionState.SignedOut, phone.state.value)
        assertNull(box.read(Session.TOKEN))
        assertEquals(1, file.wipes)
        assertTrue(server.signedIn(token), "без связи сервер о выходе не узнал — телефон выводят из «Мои телефоны»")
    }

    @Test
    fun logoutTellsServer() = runTest {
        val box = server.signedInBox(pasha)
        val token = box.read(Session.TOKEN)!!
        val phone = server.phone(box)
        val self = assertIs<Outcome.Ok<List<DeviceInfo>>>(phone.devices()).value.single()

        assertEquals(Outcome.Ok(Unit), phone.signOutDevice(self))

        assertFalse(server.signedIn(token))
        assertEquals(SessionState.SignedOut, phone.state.value)
    }

    @Test
    fun pushTokenGoesToServerOncePerSignIn() = runTest {
        val phone = server.phone()
        phone.signIn()
        assertTrue(phone.registerPush(), "токена ещё нет — отправлять нечего")

        phone.pushToken("  push-1 ")
        assertTrue(phone.registerPush())
        assertEquals("push-1", server.devices.single().pushToken)
        val sent = server.requests.size
        assertTrue(phone.registerPush())
        assertEquals(sent, server.requests.size, "тот же токен второй раз не уходит")

        phone.pushToken("push-2")
        server.offline = true
        assertFalse(phone.registerPush(), "без связи — попробовать позже")
        server.offline = false
        assertTrue(phone.registerPush())
        assertEquals("push-2", server.devices.single().pushToken)

        // Вышел и вошёл снова — на сервере новый телефон, ему токен нужен заново.
        phone.logout()
        phone.signIn()
        assertTrue(phone.registerPush())
        assertEquals("push-2", server.devices.single().pushToken)
    }

    @Test
    fun wipeDeletesDatabaseFiles() = runTest {
        val path = File.createTempFile("semsovet", ".db").apply { delete() }.absolutePath
        val file = object : DatabaseFile {
            override fun open(): SemsovetDatabase = semsovetDatabase(path)
            override fun delete() {
                listOf("", "-wal", "-shm", "-journal").forEach { File(path + it).delete() }
            }
        }
        val data = PhoneData(file)
        data.store().edit(Scope.wish("anya"), "wish", "plaid", mapOf("title" to "Плед"))
        assertTrue(File(path).exists())

        data.wipe()

        assertFalse(File(path).exists(), "файл базы удалён")
        assertTrue(data.store().records(Scope.wish("anya"), "wish").isEmpty())
        data.wipe()
    }
}
