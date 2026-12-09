package com.akenory.semsovet.server

import com.akenory.semsovet.core.family.Links
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CreateFamilyRequest
import com.akenory.semsovet.core.wire.Done
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.InviteCreated
import com.akenory.semsovet.core.wire.InviteRequest
import com.akenory.semsovet.core.wire.JoinRequest
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.core.wire.PushRequest
import com.akenory.semsovet.core.wire.PushResponse
import com.akenory.semsovet.core.wire.PushTokenRequest
import com.akenory.semsovet.core.wire.SyncPaths
import com.akenory.semsovet.core.wire.WireChange
import com.akenory.semsovet.core.wire.WireJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Тихие пуши (шаг 1.9б): токены телефонов, очередь по семье, кого будить. Главное — тайна подарков: правка
 * `gift:<Аня>` не будит телефон Ани (иначе она узнала бы, что о её подарке что-то решают). Сервер и база —
 * настоящие, Google и Apple — подставные ([Recorder]).
 */
class PushTest {
    /** Подставной Google или Apple: запоминает, кому ушёл пуш; токены из [gone] «больше не действуют». */
    private class Recorder : Pusher {
        val sent = CopyOnWriteArrayList<Pair<String, Map<String, String>>>()
        val gone = mutableSetOf<String>()

        override suspend fun send(token: String, data: Map<String, String>): PushResult {
            sent += token to data
            return if (token in gone) PushResult.GONE else PushResult.SENT
        }

        fun tokens() = sent.map { it.first }
    }

    private class Kit(app: ApplicationTestBuilder, val database: Database, val services: Services, val android: Recorder, val ios: Recorder, val interval: Long) {
        val http: HttpClient = app.createClient { install(ContentNegotiation) { json(WireJson) } }
        private var counter = 0

        fun signIn(email: String, platform: Platform = Platform.ANDROID): LoginResponse =
            database.txBlocking { services.accounts.signIn(it, email, ClientInfo(platform, AppVersion(0, 1, 77)), "Телефон") }

        suspend inline fun <reified T> post(path: String, login: LoginResponse, body: T): HttpResponse = http.post(path) {
            header(ClientInfo.HEADER, ANDROID)
            bearerAuth(login.token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        suspend inline fun <reified T> HttpResponse.ok(): T {
            assertEquals(HttpStatusCode.OK, status, bodyAsText())
            return body()
        }

        suspend fun token(login: LoginResponse, token: String?) = post(PushTokenRequest.PATH, login, PushTokenRequest(token))

        suspend fun push(login: LoginResponse, vararg changes: Change): PushResponse =
            post(SyncPaths.PUSH_PATH, login, PushRequest(changes.map(WireChange::of))).ok()

        fun change(scope: Scope, entity: String, id: String, field: String, value: String?): Change =
            Change(scope, entity, id, field, value, Hlc(System.currentTimeMillis(), counter++, "fold"))

        /** Паша (Android) — владелец, Аня (iPhone) — взрослая, Нина (Android) — родственник; у всех токены пушей. */
        suspend fun ivanovy(): Demo {
            val pasha = signIn("pasha@example.com")
            post("/family", pasha, CreateFamilyRequest("Семья Ивановых", "Паша")).ok<FamilyState>()
            val anya = signIn("anya@example.com", Platform.IOS)
            post("/family/join", anya, JoinRequest(code(invite(pasha, Role.ADULT)), "Аня")).ok<FamilyState>()
            val nina = signIn("nina@example.com")
            post("/family/join", nina, JoinRequest(code(invite(pasha, Role.RELATIVE)), "Нина")).ok<FamilyState>()
            for ((login, value) in listOf(pasha to "pasha-fcm", anya to "anya-apns", nina to "nina-fcm")) token(login, value).ok<Done>()
            return Demo(pasha, anya, nina)
        }

        private suspend fun invite(by: LoginResponse, role: Role): String = post("/family/invites", by, InviteRequest(role)).ok<InviteCreated>().link

        private fun code(link: String) = Links.parse(link)!!.code

        fun storedToken(login: LoginResponse): String? = database.txBlocking { c ->
            c.queryOne("SELECT push_token FROM device WHERE person_id = ?", login.account.personId) { it.getString(1) }
        }

        /** Подождать, пока очередь отправит пачку (тест-сервер ходит в базу на других потоках). */
        suspend fun until(check: () -> Boolean) = withContext(Dispatchers.Default) {
            withTimeout(10_000) { while (!check()) delay(20) }
        }

        /** Пачка уже ушла, и за [ms] больше ничего не пришло. */
        suspend fun quiet(ms: Long = 400) = withContext(Dispatchers.Default) { delay(ms) }

        /** Пуши от создания семьи (вход Ани и Нины — тоже «есть новое») дошли — начать счёт с нуля. */
        suspend fun settle() {
            quiet(interval + 500)
            android.sent.clear()
            ios.sent.clear()
        }
    }

    private class Demo(val pasha: LoginResponse, val anya: LoginResponse, val nina: LoginResponse) {
        val anyaId get() = anya.account.personId
    }

    private fun pushes(interval: Long = 0, test: suspend Kit.() -> Unit) = testApplication {
        val database = Database.connect(TestDb.fresh())
        val android = Recorder()
        val ios = Recorder()
        val services = Services(database, pushers = mapOf(Platform.ANDROID to android, Platform.IOS to ios), pushInterval = interval)
        application { semsovet(services, version = "0.1.77") }
        Kit(this, database, services, android, ios, interval).test()
    }

    @Test
    fun changeWakesOtherPhonesOfFamily() = pushes {
        val demo = ivanovy()
        settle()
        push(demo.pasha, change(Scope.Menu, "want", "m1", "title", "Сырники"))
        until { android.tokens().contains("nina-fcm") && ios.tokens().contains("anya-apns") }
        quiet()
        // Свой телефон не будим: он и так знает о своей правке. В пуше — только «sync», без содержимого.
        assertFalse("pasha-fcm" in android.tokens())
        assertEquals(mapOf("type" to "sync"), ios.sent.single().second)
    }

    /** Тайна подарков (CLAUDE.md): голос за подарок Ане будит всех, кроме Ани. */
    @Test
    fun giftChangesNeverWakeTheirPerson() = pushes {
        val demo = ivanovy()
        settle()
        assertEquals(1, push(demo.pasha, change(Scope.gift(demo.anyaId), "vote", "v1", "value", "1")).accepted)
        until { "nina-fcm" in android.tokens() }
        quiet()
        assertTrue(ios.sent.isEmpty(), "телефон Ани не просыпается от правок её подарков: ${ios.sent}")
        // А обычная правка в той же пачке — будит: Аня видит меню.
        push(demo.pasha, change(Scope.gift(demo.anyaId), "vote", "v2", "value", "1"), change(Scope.Menu, "want", "m1", "title", "Блины"))
        until { "anya-apns" in ios.tokens() }
    }

    @Test
    fun changesWithinIntervalGoAsOnePush() = pushes(interval = 1_500) {
        val demo = ivanovy()
        settle()
        push(demo.pasha, change(Scope.Menu, "want", "m1", "title", "Сырники"))
        until { "anya-apns" in ios.tokens() }
        // Ещё три правки за полторы секунды — один пуш в конце.
        repeat(3) { push(demo.pasha, change(Scope.Menu, "want", "m${it + 2}", "title", "Блюдо $it")) }
        until { ios.tokens().size == 2 }
        quiet(2_000)
        assertEquals(2, ios.tokens().size)
    }

    @Test
    fun deadTokensAreForgottenAndTokensMove() = pushes {
        val demo = ivanovy()
        settle()
        android.gone += "nina-fcm"
        push(demo.anya, change(Scope.Menu, "want", "m1", "title", "Сырники"))
        until { storedToken(demo.nina) == null }
        assertEquals("pasha-fcm", storedToken(demo.pasha))

        // Тот же токен на новом входе — старый вход его теряет; null — не будить.
        val again = signIn("anya@example.com", Platform.IOS)
        token(again, "anya-apns").ok<Done>()
        val tokens = database.txBlocking { c ->
            c.query("SELECT push_token FROM device WHERE person_id = ? ORDER BY id", demo.anyaId) { it.getString(1) }
        }
        assertEquals(listOf(null, "anya-apns"), tokens)
        token(again, null).ok<Done>()
        assertNull(database.txBlocking { c -> c.queryOne("SELECT push_token FROM device WHERE push_token IS NOT NULL AND person_id = ?", demo.anyaId) { it.getString(1) } })
    }

    @Test
    fun badTokenIsRejected() = pushes {
        val pasha = signIn("pasha@example.com")
        assertEquals(HttpStatusCode.BadRequest, token(pasha, "с пробелом").status)
        assertEquals(HttpStatusCode.BadRequest, token(pasha, "x".repeat(PushTokenRequest.MAX_LENGTH + 1)).status)
    }

    @Test
    fun withoutKeysNothingIsQueued() = testApplication {
        val database = Database.connect(TestDb.fresh())
        val services = Services(database)
        application { semsovet(services, version = "0.1.77") }
        assertFalse(services.pushes.enabled)
    }

    companion object {
        const val ANDROID = "android/0.1.77"
    }
}
