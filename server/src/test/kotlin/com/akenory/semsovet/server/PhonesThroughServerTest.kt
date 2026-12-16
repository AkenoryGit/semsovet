package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.*
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.core.family.Links
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.Price
import com.akenory.semsovet.core.gifts.GiftIdeas
import com.akenory.semsovet.core.gifts.GiftSecrets
import com.akenory.semsovet.core.gifts.SecretRecord
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CreateFamilyRequest
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.InviteCreated
import com.akenory.semsovet.core.wire.InviteRequest
import com.akenory.semsovet.core.wire.JoinRequest
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.MemberChange
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.core.wire.WireJson
import com.akenory.semsovet.data.account.MemoryBox
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.db.DatabaseFile
import com.akenory.semsovet.data.db.PhoneData
import com.akenory.semsovet.data.db.inMemorySemsovetDatabase
import com.akenory.semsovet.data.net.SemsovetApi
import com.akenory.semsovet.data.sync.LocalStore
import com.akenory.semsovet.data.sync.NetSyncServer
import com.akenory.semsovet.data.sync.PhoneSync
import com.akenory.semsovet.data.sync.Syncer
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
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
import kotlinx.coroutines.flow.first
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Сквозной тест «телефоны через сервер» (шаг 1.9а): настоящий сервер и PostgreSQL, телефоны — настоящие
 * `Session`, база телефона (Room в памяти), `PhoneSync` и `Syncer` из `shared/data`, запросы — `SemsovetApi`.
 * То же, что «виртуальные телефоны» в `shared/core`, только по сети: в конце у всех одно и то же, у каждого —
 * только разрешённые области, подарки человеку на его телефон не попадают.
 */
class PhonesThroughServerTest {
    @Test
    fun garageAcrossPhones() = phones {
        val demo = ivanovy()
        val owner = phone(demo.pasha, "Fold").session
        val editor = phone(demo.anya, "iPhone").session
        val other = phone(demo.nina, "Нина").session
        suspend fun Session.listCars() = (garage() as Outcome.Ok).value.cars
        suspend fun Session.write(car: Car) = (saveCar(GarageWrite(car)) as Outcome.Ok).value
        owner.write(Car("one", demo.pashaId, "Первая"))
        val shared = owner.write(Car("two", demo.pashaId, "Вторая", editors = setOf(demo.anya.account.personId)))
        assertEquals(2, owner.listCars().size)
        assertTrue(other.listCars().isEmpty())
        assertEquals(shared, editor.listCars().single())
        val check = ServiceEntry("check", "Диагностика", "2026-03-01", ServiceKind.CHECK)
        val tasks = listOf("Масло", "Фильтр").mapIndexed { i, title -> GarageTask("t$i", title, source = check.id) }
        val planned = editor.write(shared.record(check).copy(tasks = tasks))
        val done = owner.write(planned.record(ServiceEntry("oil", "Масло", "2026-03-05", km = 1000,
            cost = 20000, source = check.id), "t0"))
        assertEquals(20000L, editor.listCars().single().spent())
        assertEquals("Фильтр", done.tasks.single().title)
        assertTrue(editor.garagePdf("two", false, false) is Outcome.Ok)
        owner.write(done.copy(editors = emptySet()))
        assertTrue(editor.listCars().isEmpty())
        assertTrue(editor.garagePdf("two", true, true) is Outcome.Failed)
    }

    private class Kit(app: ApplicationTestBuilder, val database: Database, val services: Services) {
        /** Запросы самого теста (семья, роли) — с JSON. */
        val http: HttpClient = app.createClient { install(ContentNegotiation) { json(WireJson) } }

        /** Сеть телефонов: как на Android и iPhone — с WebSocket. */
        val phoneHttp: HttpClient = app.createClient { install(WebSockets) }

        fun signIn(email: String): LoginResponse =
            database.txBlocking { services.accounts.signIn(it, email, ClientInfo(Platform.ANDROID, AppVersion(0, 1, 77)), "Samsung SM-F976B") }

        fun HttpRequestBuilder.by(token: String) {
            header(ClientInfo.HEADER, ANDROID)
            bearerAuth(token)
        }

        suspend inline fun <reified T> post(path: String, token: String, body: T): HttpResponse = http.post(path) {
            by(token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        suspend fun join(token: String, inviter: String, role: Role, name: String) {
            val link = post("/family/invites", inviter, InviteRequest(role)).ok<InviteCreated>().link
            post("/family/join", token, JoinRequest(Links.parse(link)!!.code, name)).ok<FamilyState>()
        }

        /** Демо-семья: Паша — владелец (Fold), Аня — взрослая (iPhone), Нина — родственник. */
        suspend fun ivanovy(): Demo {
            val pasha = signIn("pasha@example.com")
            post("/family", pasha.token, CreateFamilyRequest("Семья Ивановых", "Паша")).ok<FamilyState>()
            val anya = signIn("anya@example.com")
            join(anya.token, pasha.token, Role.ADULT, "Аня")
            val nina = signIn("nina@example.com")
            join(nina.token, pasha.token, Role.RELATIVE, "Нина")
            return Demo(pasha, anya, nina)
        }

        /** Телефон, на котором [login] уже вошёл: токен, человек и семья — как после входа. */
        suspend fun phone(login: LoginResponse, name: String): Phone {
            val family = http.get("/family") { by(login.token) }.ok<FamilyState>()
            val box = MemoryBox(
                Session.TOKEN to login.token,
                Session.ACCOUNT to WireJson.encodeToString(Account.serializer(), family.account),
                Session.FAMILY to WireJson.encodeToString(FamilyState.serializer(), family),
            )
            val data = PhoneData(object : DatabaseFile {
                override fun open() = inMemorySemsovetDatabase()

                override fun delete() = Unit
            })
            val api = SemsovetApi(phoneHttp, "http://localhost", ClientInfo(Platform.ANDROID, AppVersion(0, 1, 77)))
            return Phone(Session(api, box, data, name), data)
        }
    }

    private class Phone(val session: Session, private val data: PhoneData) {
        suspend fun store(): LocalStore = data.store()

        suspend fun sync() = PhoneSync(store(), NetSyncServer(session)).sync()

        suspend fun snapshot(scope: Scope) = store().snapshot(scope)
    }

    private class Demo(val pasha: LoginResponse, val anya: LoginResponse, val nina: LoginResponse) {
        val pashaId get() = pasha.account.personId
        val ninaId get() = nina.account.personId
    }

    private fun phones(test: suspend Kit.() -> Unit) = testApplication {
        val database = Database.connect(TestDb.fresh())
        val services = Services(database)
        application { semsovet(services, version = "0.1.77") }
        Kit(this, database, services).test()
    }

    @Test
    fun phonesAgreeAndGiftsStaySecret() = phones {
        val demo = ivanovy()
        val fold = phone(demo.pasha, "Fold")
        val iphone = phone(demo.anya, "iPhone")
        val nina = phone(demo.nina, "Нина")
        val wishes = Scope.wish(demo.pashaId)
        val gifts = Scope.gift(demo.pashaId)

        fold.store().edit(wishes, "wish", "w1", mapOf("title" to "Наушники", "price" to "12000"))
        iphone.store().edit(gifts, "vote", "v1", mapOf("on" to "true"))
        nina.store().edit(gifts, "gift_idea", "i1", mapOf("title" to "Удочка"))
        // Правки одного поля на двух телефонах: побеждает поздняя метка, у всех одинаково.
        fold.store().edit(Scope.Menu, "want", "m1", mapOf("title" to "Сырники"))
        iphone.store().edit(Scope.Menu, "want", "m1", mapOf("title" to "Блины"))
        // Чужой список желаний взрослому не правится: сервер отклоняет, у остальных этой правки нет.
        iphone.store().edit(wishes, "wish", "w1", mapOf("note" to "Чёрные"))
        repeat(2) { listOf(fold, iphone, nina).forEach { it.sync() } }

        val wish = fold.snapshot(wishes)
        assertEquals(mapOf("title" to "Наушники", "price" to "12000"), wish.values.single())
        assertEquals(wish, nina.snapshot(wishes))
        assertEquals(wish, iphone.snapshot(wishes), "отклонённое сервер вернул как было")
        assertEquals("Блины", fold.snapshot(Scope.Menu).values.single()["title"])
        assertEquals(fold.snapshot(Scope.Menu), iphone.snapshot(Scope.Menu))
        assertTrue(nina.snapshot(Scope.Menu).isEmpty(), "родственнику меню не видно")

        // Тайна подарков: у Паши нет ни голоса, ни тайной идеи, у остальных — обе записи.
        assertFalse(gifts in fold.store().storedScopes())
        assertTrue(fold.snapshot(gifts).isEmpty())
        assertEquals(2, iphone.snapshot(gifts).size)
        assertEquals(iphone.snapshot(gifts), nina.snapshot(gifts))
    }

    /**
     * Тайное шагов 2.4–2.7 (02-gifts п. 2.3–2.5): голос, бронь, общий подарок с долями, комментарий, «куплено»,
     * бюджет и тайная идея — теми же
     * правками, что делают экраны. У Нины и Ани всё есть, у Паши в базе телефона — ни одной записи.
     */
    @Test
    fun giftSecretsNeverReachRecipient() = phones {
        val demo = ivanovy()
        val fold = phone(demo.pasha, "Fold")
        val iphone = phone(demo.anya, "iPhone")
        val nina = phone(demo.nina, "Нина")
        val anyaId = demo.anya.account.personId
        val pashaId = demo.pashaId
        fold.session.gifts.save(pashaId, null, Wish("w1", "Наушники", "a", price = Price(12_000)))
        fold.session.gifts.save(pashaId, null, Wish("w2", "Плед", "b"))
        fold.sync()
        iphone.sync()
        nina.sync()

        var ids = 0
        val newId = { "s${++ids}" }
        val anyaRecords: suspend () -> List<SecretRecord> = { iphone.session.gifts.secrets(pashaId).first() }
        iphone.session.gifts.apply(pashaId, GiftSecrets.vote(anyaRecords(), "w1", anyaId, true, newId))
        iphone.session.gifts.apply(pashaId, listOf(GiftSecrets.take("w1", anyaId), GiftSecrets.bought("w1", anyaId, true)))
        iphone.session.gifts.apply(pashaId, GiftSecrets.startGroup(anyaRecords(), "w2", anyaId, newId))
        iphone.session.gifts.apply(pashaId, listOfNotNull(GiftSecrets.comment("w1", anyaId, "Чёрные, не белые", 1, newId())))
        iphone.session.gifts.apply(pashaId, listOf(GiftSecrets.budget("holiday-holiday_new_year", 15_000)))
        // Тайная идея (шаг 2.7) и голос за неё.
        iphone.session.gifts.saveIdea(pashaId, null, Wish("i1", "Чехол для телефона", "a", note = "Старый треснул", ideaBy = anyaId))
        iphone.session.gifts.apply(pashaId, GiftSecrets.vote(anyaRecords(), "i1", anyaId, true, newId))
        nina.sync()
        val ninaRecords = nina.session.gifts.secrets(pashaId).first()
        nina.session.gifts.apply(pashaId, GiftSecrets.share(ninaRecords, "w2", demo.ninaId, 3000, newId))
        repeat(2) { listOf(fold, iphone, nina).forEach { it.sync() } }

        val gifts = Scope.gift(pashaId)
        val seen = GiftSecrets.parse(nina.session.gifts.secrets(pashaId).first())
        assertEquals(listOf(anyaId), seen.getValue("w1").voters)
        assertTrue(seen.getValue("w1").bought)
        assertEquals(listOf("Чёрные, не белые"), seen.getValue("w1").comments.map { it.text })
        assertEquals(3000, GiftSecrets.collected(seen.getValue("w2")))
        assertEquals(iphone.snapshot(gifts), nina.snapshot(gifts))
        assertEquals(GiftSecrets.ENTITIES.toSet() + GiftIdeas.ENTITY, iphone.snapshot(gifts).keys.map { it.entity }.toSet())
        assertEquals(listOf("Чехол для телефона"), nina.session.gifts.ideas(pashaId).first().map { it.title })
        assertEquals(listOf(anyaId), seen.getValue("i1").voters)

        // У Паши — ни записи и ни области: ни на экране, ни в базе телефона.
        assertFalse(gifts in fold.store().storedScopes())
        assertTrue(fold.snapshot(gifts).isEmpty())
        assertTrue(fold.session.gifts.secrets(pashaId).first().isEmpty())
        assertTrue(fold.session.gifts.ideas(pashaId).first().isEmpty())
        assertEquals(2, fold.snapshot(Scope.wish(pashaId)).size, "свои желания у него на месте")
    }

    /** Доступ дали — область догружается целиком; забрали — стирается с телефона (architecture.md п. 3.2). */
    @Test
    fun scopesOpenAndClose() = phones {
        val demo = ivanovy()
        val fold = phone(demo.pasha, "Fold")
        val nina = phone(demo.nina, "Нина")
        fold.store().edit(Scope.Menu, "want", "m1", mapOf("title" to "Сырники"))
        fold.sync()
        nina.sync()
        assertTrue(nina.snapshot(Scope.Menu).isEmpty(), "родственнику меню не видно")

        // Нина стала взрослой: меню приходит целиком, хотя номер выдачи уже прошёл эту правку.
        http.patch("/family/members/${demo.ninaId}") {
            by(demo.pasha.token)
            contentType(ContentType.Application.Json)
            setBody(MemberChange(role = Role.ADULT))
        }.ok<FamilyState>()
        nina.sync()
        assertEquals("Сырники", nina.snapshot(Scope.Menu).values.single()["title"])

        // Нину удалили из семьи: на её телефоне не остаётся ничего семейного.
        assertEquals(HttpStatusCode.OK, http.delete("/family/members/${demo.ninaId}") { by(demo.pasha.token) }.status)
        nina.sync()
        assertEquals(emptySet(), nina.store().storedScopes())
    }

    /** Правка на Fold видна на iPhone за секунды: «есть новое» по WebSocket, без опроса (POLL_MS — 5 минут). */
    @Test
    fun editOnFoldReachesIphoneLive() = phones {
        val demo = ivanovy()
        val fold = phone(demo.pasha, "Fold")
        val iphone = phone(demo.anya, "iPhone")
        val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            Syncer(fold.session, background).start()
            Syncer(iphone.session, background).start()
            eventually { services.live.listeners.value == 2 }

            val started = TimeSource.Monotonic.markNow()
            fold.store().edit(Scope.wish(demo.pashaId), "wish", "w1", mapOf("title" to "Наушники"))
            eventually { iphone.snapshot(Scope.wish(demo.pashaId)).isNotEmpty() }
            val took = started.elapsedNow()
            assertTrue(took < 3.seconds, "правка дошла за $took")
        } finally {
            background.cancel()
        }
    }

    private companion object {
        const val ANDROID = "android/0.1.77"

        /** Ждать по настоящим часам, до 10 секунд. */
        suspend fun eventually(check: suspend () -> Boolean) = withContext(Dispatchers.Default) {
            withTimeout(10_000) {
                while (!check()) delay(20)
            }
        }

        suspend inline fun <reified T> HttpResponse.ok(): T {
            assertEquals(HttpStatusCode.OK, status, bodyAsText())
            return body()
        }
    }
}
