package com.akenory.semsovet.server

import com.akenory.semsovet.core.family.Links
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.Rejection
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.sync.SyncRules
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CreateFamilyRequest
import com.akenory.semsovet.core.wire.ErrorBody
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.InviteCreated
import com.akenory.semsovet.core.wire.InviteRequest
import com.akenory.semsovet.core.wire.JoinRequest
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.core.wire.PullResponse
import com.akenory.semsovet.core.wire.PushRequest
import com.akenory.semsovet.core.wire.PushResponse
import com.akenory.semsovet.core.wire.ScopeChanges
import com.akenory.semsovet.core.wire.SyncPaths
import com.akenory.semsovet.core.wire.WireChange
import com.akenory.semsovet.core.wire.WireJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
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
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Обмен через сервер (шаг 1.9, architecture.md п. 3.2–3.4): отправка, выдача с фильтром областей, догрузка
 * области, «есть новое». Главное — тайна подарков: записи `gift:<человек>` этому человеку не уходят ни выдачей,
 * ни догрузкой, ни «есть новое». Сервер и база — настоящие (PostgreSQL 16).
 */
class SyncTest {
    private class Kit(app: ApplicationTestBuilder, val database: Database, val services: Services) {
        val http: HttpClient = app.createClient {
            install(ContentNegotiation) { json(WireJson) }
            install(WebSockets)
        }

        fun signIn(email: String): LoginResponse =
            database.txBlocking { services.accounts.signIn(it, email, ClientInfo(Platform.ANDROID, AppVersion(0, 1, 77)), "Samsung SM-F976B") }

        fun HttpRequestBuilder.by(token: String?) {
            header(ClientInfo.HEADER, ANDROID)
            token?.let { bearerAuth(it) }
        }

        suspend inline fun <reified T> post(path: String, token: String?, body: T): HttpResponse = http.post(path) {
            by(token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        suspend fun get(path: String, token: String?): HttpResponse = http.get(path) { by(token) }

        suspend fun invite(token: String, role: Role): String = post("/family/invites", token, InviteRequest(role)).ok<InviteCreated>().link

        suspend fun join(token: String, link: String, name: String) =
            post("/family/join", token, JoinRequest(Links.parse(link)!!.code, name)).ok<FamilyState>()

        /** Демо-семья: Паша — владелец, Аня — взрослая, Нина — родственник. */
        suspend fun ivanovy(): Demo {
            val pasha = signIn("pasha@example.com")
            post("/family", pasha.token, CreateFamilyRequest("Семья Ивановых", "Паша")).ok<FamilyState>()
            val anya = signIn("anya@example.com")
            join(anya.token, invite(pasha.token, Role.ADULT), "Аня")
            val nina = signIn("nina@example.com")
            join(nina.token, invite(pasha.token, Role.RELATIVE), "Нина")
            return Demo(pasha, anya, nina)
        }

        suspend fun push(token: String, vararg changes: Change): PushResponse =
            post(SyncPaths.PUSH_PATH, token, PushRequest(changes.map(WireChange::of))).ok()

        suspend fun pull(token: String, since: Long = 0, limit: Int = SyncRules.PULL_MAX): PullResponse =
            get("${SyncPaths.PULL_PATH}?since=$since&limit=$limit", token).ok()

        /** Все страницы выдачи с нуля, как первый обмен телефона. */
        suspend fun pullAll(token: String, limit: Int = SyncRules.PULL_MAX): List<PullResponse> {
            val pages = mutableListOf(pull(token, 0, limit))
            while (pages.last().hasMore) pages += pull(token, pages.last().next, limit)
            return pages
        }

        suspend fun received(token: String): List<WireChange> = pullAll(token).flatMap { it.changes }
    }

    private class Demo(val pasha: LoginResponse, val anya: LoginResponse, val nina: LoginResponse) {
        val pashaId get() = pasha.account.personId
        val anyaId get() = anya.account.personId
        val ninaId get() = nina.account.personId
    }

    private fun sync(test: suspend Kit.() -> Unit) = testApplication {
        val database = Database.connect(TestDb.fresh())
        val services = Services(database)
        application { semsovet(services, version = "0.1.77") }
        Kit(this, database, services).test()
    }

    @Test
    fun phonesShareChangesThroughServer() = sync {
        val demo = ivanovy()
        val wish = change(Scope.wish(demo.pashaId), "wish", "w1", "title", "Наушники")
        val want = change(Scope.Menu, "want", "m1", "title", "Сырники")
        assertEquals(PushResponse(2), push(demo.pasha.token, wish, want))

        val anya = pullAll(demo.anya.token).single()
        assertEquals(listOf(wish, want).map(WireChange::of), anya.changes)
        assertFalse(anya.hasMore)
        assertTrue("menu" in anya.visible && "wish:${demo.pashaId}" in anya.visible && "gift:${demo.pashaId}" in anya.visible, anya.visible.toString())
        assertFalse("gift:${demo.anyaId}" in anya.visible, "свои подарки не видны")
        assertTrue(anya.familyVersion != null)

        // Родственнику — только подарки: желание видно, меню нет.
        val nina = pullAll(demo.nina.token).single()
        assertEquals(listOf(WireChange.of(wish)), nina.changes)
        assertFalse("menu" in nina.visible)

        // Дальше номера, который телефон уже видел, нового нет.
        assertEquals(emptyList(), pull(demo.anya.token, anya.next).changes)
    }

    /** Тайна подарков (CLAUDE.md): `gift:pasha` Паше не уходит ни выдачей, ни догрузкой, и писать туда он не может. */
    @Test
    fun giftsNeverReachTheirPerson() = sync {
        val demo = ivanovy()
        val vote = change(Scope.gift(demo.pashaId), "vote", "v1", "value", "1")
        val idea = change(Scope.gift(demo.pashaId), "gift_idea", "i1", "title", "Удочка")
        assertEquals(PushResponse(1), push(demo.anya.token, vote))
        assertEquals(PushResponse(1), push(demo.nina.token, idea))

        val own = push(demo.pasha.token, change(Scope.gift(demo.pashaId), "vote", "v2", "value", "1"))
        assertEquals(0, own.accepted)
        assertEquals(Rejection.NO_ACCESS.name, own.rejected.single().reason)

        val pasha = pullAll(demo.pasha.token)
        assertTrue(pasha.flatMap { it.changes }.none { it.scope == "gift:${demo.pashaId}" })
        assertFalse(pasha.last().visible.any { it == "gift:${demo.pashaId}" })
        val backfill = get("${SyncPaths.SCOPE_PATH}?scope=gift:${demo.pashaId}", demo.pasha.token)
        assertEquals(HttpStatusCode.Forbidden, backfill.status)
        assertEquals(ErrorCodes.FORBIDDEN, backfill.body<ErrorBody>().code)

        // Остальные видят и голос, и тайную идею: и выдачей, и догрузкой.
        assertEquals(listOf(vote, idea).map(WireChange::of), received(demo.anya.token))
        assertEquals(listOf(vote, idea).map(WireChange::of), received(demo.nina.token))
        val scope = get("${SyncPaths.SCOPE_PATH}?scope=gift:${demo.pashaId}", demo.anya.token).ok<ScopeChanges>()
        assertEquals(listOf(vote, idea).map(WireChange::of), scope.changes)
    }

    /** Скрытые правки пропускаются, но номер выдачи идёт дальше них: телефон не спрашивает о них снова. */
    @Test
    fun hiddenChangesStillMoveTheCursor() = sync {
        val demo = ivanovy()
        val votes = (1..3).map { change(Scope.gift(demo.pashaId), "vote", "v$it", "value", "1") }
        val wishes = (1..2).map { change(Scope.wish(demo.anyaId), "wish", "w$it", "title", "Желание $it") }
        assertEquals(5, push(demo.anya.token, *(votes + wishes).toTypedArray()).accepted)

        val pages = pullAll(demo.pasha.token, limit = 2)
        assertEquals(3, pages.size)
        assertEquals(listOf(emptyList(), listOf(wishes[0]), listOf(wishes[1])).map { page -> page.map(WireChange::of) }, pages.map { it.changes })
        assertEquals(listOf(true, true, false), pages.map { it.hasMore })
        assertEquals(pages.map { it.next }.sorted().distinct(), pages.map { it.next })
    }

    @Test
    fun serverRejectsWhatRulesForbid() = sync {
        val demo = ivanovy()
        val now = System.currentTimeMillis()
        val nina = Scope.wish(demo.ninaId)
        val changes = listOf(
            WireChange.of(change(nina, "wish", "w1", "title", "Плед")),
            WireChange.of(change(Scope.Menu, "want", "m1", "title", "Борщ")),
            WireChange.of(change(nina, "vote", "v1", "value", "1")),
            WireChange.of(change(nina, "kite", "k1", "title", "Змей")),
            WireChange.of(change(nina, "wish", "w2", "Title", "Шарф")),
            WireChange.of(Change(nina, "wish", "w3", "title", "Шапка", Hlc(now + 2 * SyncRules.MAX_AHEAD_MS, 0, "nina"))),
            WireChange(nina.key, "wish", "w4", "title", "Варежки", hlc = "вчера"),
            WireChange("garden:1", "wish", "w5", "title", "Лейка", hlc = Hlc(now, 0, "nina").encode()),
        )
        val response = post(SyncPaths.PUSH_PATH, demo.nina.token, PushRequest(changes)).ok<PushResponse>()
        assertEquals(1, response.accepted)
        assertEquals(
            listOf(Rejection.NO_ACCESS, Rejection.WRONG_SCOPE, Rejection.UNKNOWN_ENTITY, Rejection.BAD_FIELD, Rejection.CLOCK_AHEAD, Rejection.BAD_FIELD, Rejection.BAD_FIELD)
                .map { it.name },
            response.rejected.map { it.reason },
        )
        assertEquals(changes.drop(1), response.rejected.map { it.change })
        assertEquals(listOf(changes[0]), received(demo.anya.token))

        val tooMany = (0..SyncRules.PUSH_MAX).map { WireChange.of(change(nina, "wish", "x$it", "title", "$it")) }
        assertEquals(HttpStatusCode.BadRequest, post(SyncPaths.PUSH_PATH, demo.nina.token, PushRequest(tooMany)).status)
        assertEquals(HttpStatusCode.Unauthorized, get(SyncPaths.PULL_PATH, null).status)
        assertEquals(HttpStatusCode.BadRequest, get("${SyncPaths.SCOPE_PATH}?scope=garden", demo.anya.token).status)

        // Не в семье: отправлять некуда, выдача пустая.
        val tema = signIn("tema@example.com")
        assertEquals(ErrorCodes.NO_FAMILY, post(SyncPaths.PUSH_PATH, tema.token, PushRequest(changes.take(1))).body<ErrorBody>().code)
        assertEquals(PullResponse(emptyList(), 0, hasMore = false, visible = emptyList()), pull(tema.token))
    }

    /** Удалили из семьи — выдача без областей: телефон стирает всё семейное (architecture.md п. 3.2). */
    @Test
    fun removedMemberSeesNoScopes() = sync {
        val demo = ivanovy()
        push(demo.anya.token, change(Scope.wish(demo.anyaId), "wish", "w1", "title", "Книга"))
        assertTrue(pull(demo.nina.token).visible.isNotEmpty())
        val before = pull(demo.anya.token).familyVersion!!

        assertEquals(HttpStatusCode.OK, http.delete("/family/members/${demo.ninaId}") { by(demo.pasha.token) }.status)
        val nina = pull(demo.nina.token)
        assertEquals(emptyList(), nina.visible)
        assertEquals(emptyList(), nina.changes)
        assertTrue(pull(demo.anya.token).familyVersion!! > before, "состав изменился — телефоны перечитают семью")
    }

    /** Открытое приложение слышит «есть новое», как только другой телефон что-то прислал. */
    @Test
    fun openAppHearsAboutNewChanges() = sync {
        val demo = ivanovy()
        http.webSocket(SyncPaths.LIVE_PATH, request = { by(demo.pasha.token) }) {
            realTime { services.live.listeners.first { it == 1 } }
            push(demo.anya.token, change(Scope.wish(demo.anyaId), "wish", "w1", "title", "Книга"))
            val frame = realTime { incoming.receive() }
            assertEquals(SyncPaths.NEW_SIGNAL, (frame as Frame.Text).readText())
        }

        http.webSocket(SyncPaths.LIVE_PATH, request = { by("чужой") }) {
            val reason = realTime { closeReason.await() }
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason?.code)
            assertEquals(ErrorCodes.UNAUTHORIZED, reason?.message)
        }
    }

    /** «Есть новое» не уходит телефону, который сам прислал правку, и человеку о его же подарках. */
    @Test
    fun liveSkipsOwnPhoneAndOwnGifts() = runBlocking {
        val live = Live()
        val heard = async(start = CoroutineStart.UNDISPATCHED) { live.of("f1", device = 7, personId = "pasha").first() }
        live.notify("f2", fromDevice = 1, scopes = setOf(Scope.wish("anya")))
        live.notify("f1", fromDevice = 7, scopes = setOf(Scope.wish("pasha")))
        live.notify("f1", fromDevice = 1, scopes = setOf(Scope.gift("pasha")))
        live.notify("f1", fromDevice = 1, scopes = setOf(Scope.gift("pasha"), Scope.wish("anya")))
        val event = heard.await()
        assertEquals(setOf(Scope.gift("pasha"), Scope.wish("anya")), event.scopes)
    }

    private companion object {
        const val ANDROID = "android/0.1.77"

        private var counter = 0

        /** Правка с меткой «сейчас»: каждая следующая — новее. */
        fun change(scope: Scope, entity: String, id: String, field: String, value: String?): Change =
            Change(scope, entity, id, field, value, Hlc(System.currentTimeMillis(), counter++, "fold"))

        /** Ждать по настоящим часам: тест-сервер ходит в базу на других потоках. */
        suspend fun <T> realTime(block: suspend () -> T): T = withContext(Dispatchers.Default) { withTimeout(10_000) { block() } }

        suspend inline fun <reified T> HttpResponse.ok(): T {
            assertEquals(HttpStatusCode.OK, status, bodyAsText())
            return body()
        }
    }
}
