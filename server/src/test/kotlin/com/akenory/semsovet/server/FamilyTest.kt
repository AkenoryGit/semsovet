package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.*
import com.akenory.semsovet.core.family.FamilyLink
import com.akenory.semsovet.core.family.FamilyRules
import com.akenory.semsovet.core.family.Links
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.sync.ScopeKind
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ChildLoginCode
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CreateFamilyRequest
import com.akenory.semsovet.core.wire.CreateShopListRequest
import com.akenory.semsovet.core.wire.ErrorBody
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.FamilyInfo
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.InviteCreated
import com.akenory.semsovet.core.wire.InviteLoginRequest
import com.akenory.semsovet.core.wire.InvitePreview
import com.akenory.semsovet.core.wire.InviteRequest
import com.akenory.semsovet.core.wire.JoinRequest
import com.akenory.semsovet.core.wire.LeaveRequest
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.MemberChange
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.core.wire.OwnerRequest
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.core.wire.ProfileRequest
import com.akenory.semsovet.core.wire.QrLoginRequest
import com.akenory.semsovet.core.wire.RenameFamilyRequest
import com.akenory.semsovet.core.wire.ShopListInfo
import com.akenory.semsovet.core.wire.ShopListMembers
import com.akenory.semsovet.core.wire.WireJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Семья (шаг 1.8, 01-family п. 1.2–1.3, 1.6): создать, пригласить ссылкой, роли, вход ребёнка по QR и без почты,
 * профиль без телефона и его передача, выход, удаление из семьи, удаление семьи и аккаунта, права на области.
 * Сервер — настоящий, база — настоящий PostgreSQL 16; вход по почте — напрямую через `Accounts.signIn`
 * (сам вход проверяет `AuthTest`).
 */
class FamilyTest {
    private class Kit(app: ApplicationTestBuilder, val database: Database, val services: Services) {
        val http: HttpClient = app.createClient { install(ContentNegotiation) { json(WireJson) } }

        /** Войти по почте на новом телефоне. */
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

        suspend inline fun <reified T> patch(path: String, token: String?, body: T): HttpResponse = http.patch(path) {
            by(token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        /** POST без тела: QR-код входа, отмена удаления аккаунта. */
        suspend fun post(path: String, token: String?): HttpResponse = http.post(path) { by(token) }

        suspend fun get(path: String, token: String?): HttpResponse = http.get(path) { by(token) }

        suspend fun delete(path: String, token: String?): HttpResponse = http.delete(path) { by(token) }

        suspend fun state(token: String): FamilyState = get("/family", token).ok()

        suspend fun family(token: String): FamilyInfo = assertNotNull(state(token).family)

        suspend fun create(token: String, name: String, familyName: String = "Семья Ивановых"): FamilyState =
            post("/family", token, CreateFamilyRequest(familyName, name)).ok()

        suspend fun invite(token: String, role: Role, personId: String? = null): InviteCreated =
            post("/family/invites", token, InviteRequest(role, personId)).ok()

        suspend fun join(token: String, link: String, name: String = ""): HttpResponse =
            post("/family/join", token, JoinRequest(Links.parse(link)!!.code, name))

        suspend fun addProfile(token: String, name: String, role: Role): MemberInfo =
            post("/family/profiles", token, ProfileRequest(name, role)).ok<FamilyState>().family!!.members.last { it.name == name }

        /** Демо-семья: Паша — владелец, Аня — взрослая, Нина — родственник (обе вошли по почте и приняли приглашение). */
        suspend fun ivanovy(): Demo {
            val pasha = signIn("pasha@example.com")
            create(pasha.token, "Паша")
            val anya = signIn("anya@example.com")
            join(anya.token, invite(pasha.token, Role.ADULT).link, "Аня").ok<FamilyState>()
            val nina = signIn("nina@example.com")
            join(nina.token, invite(pasha.token, Role.RELATIVE).link, "Нина").ok<FamilyState>()
            return Demo(pasha, anya, nina, family(pasha.token).id)
        }

        fun wish(family: String, personId: String, title: String) = database.txBlocking {
            Journal.append(it, family, personId, listOf(Change(Scope.wish(personId), "wish", title, "title", title, Hlc(1_765_000_000_000L, 0, "fold"))))
        }

        fun journal(family: String): List<String> =
            database.txBlocking { c -> c.query("SELECT scope FROM change_log WHERE family_id = ? ORDER BY seq", family) { it.getString(1) } }
    }

    private class Demo(val pasha: LoginResponse, val anya: LoginResponse, val nina: LoginResponse, val familyId: String)
    @Test
    fun garageOwnerLeaves() = family {
        val demo = ivanovy()
        val car = Car("b", demo.anya.account.personId, "Вторая", everyone = true, editors = setOf(demo.pasha.account.personId))
        val created = post("/garage", demo.anya.token, GarageWrite(car)).ok<Car>()
        assertEquals(created, get("/garage", demo.pasha.token).ok<Garage>().cars.single())
        post("/family/leave", demo.anya.token, LeaveRequest()).ok<FamilyState>()
        assertTrue(get("/garage", demo.pasha.token).ok<Garage>().cars.isEmpty())
        assertEquals(403, get("/garage/b/pdf", demo.pasha.token).status.value)
        assertEquals(403, post("/garage", demo.pasha.token, GarageWrite(created)).status.value)
    }

    @Test
    fun garagePermissions() = family {
        val (owner, editor, viewer) = ivanovy().let { Triple(it.pasha, it.anya, it.nina) }
        val outsider = signIn("garage@example.com")
        create(outsider.token, "Иван")
        suspend fun list(user: LoginResponse) = get("/garage", user.token).ok<Garage>().cars
        suspend fun save(user: LoginResponse, car: Car) = post("/garage", user.token, GarageWrite(car))
        val privateCar = Car("a", owner.account.personId, "Авто")
        val first = save(owner, privateCar).ok<Car>()
        assertTrue(list(editor).isEmpty())
        assertEquals(403, save(editor, first).status.value)
        val shared = save(owner, first.copy(everyone = true, editors = setOf(editor.account.personId))).ok<Car>()
        assertEquals(listOf(shared), list(viewer))
        assertTrue(list(outsider).isEmpty())
        assertEquals(403, save(viewer, shared).status.value)
        assertEquals(403, save(editor, shared.copy(everyone = false)).status.value)
        val entry = ServiceEntry("photo", "Осмотр", "2026-03-15", photo = true)
        assertEquals(400, post("/garage", editor.token, GarageWrite(shared.record(entry), "/9j/2Q==")).status.value)
        val jpeg = java.io.ByteArrayOutputStream().also {
            javax.imageio.ImageIO.write(java.awt.image.BufferedImage(2, 2, 1), "jpeg", it)
        }.toByteArray()
        val changed = post("/garage", editor.token, GarageWrite(shared.record(entry), java.util.Base64.getEncoder().encodeToString(jpeg))).ok<Car>()
        assertEquals(editor.account.personId, changed.entries.single().author)
        assertEquals(409, save(owner, shared).status.value)
        val path = "/garage/a/photo/photo"
        assertEquals(200, get(path, viewer.token).status.value)
        assertEquals(403, get(path, outsider.token).status.value)
        val encoded = java.util.Base64.getEncoder().encodeToString(jpeg)
        val second = entry.copy(id = "new", extraPhotos = 1)
        val updated = post("/garage", owner.token, GarageWrite(changed.record(second), encoded,
            extras = listOf(encoded), coverJpeg = encoded)).ok<Car>()
        assertTrue(updated.cover)
        assertEquals(2, updated.entries.size)
        assertEquals(updated, list(viewer).single())
        for (image in listOf("_cover", "new", "new_0")) {
            assertEquals(200, get("/garage/a/photo/$image", viewer.token).status.value)
            assertEquals(403, get("/garage/a/photo/$image", outsider.token).status.value)
        }
        val privateAgain = save(owner, updated.copy(everyone = false, editors = emptySet())).ok<Car>()
        assertEquals(403, get("/garage/a/photo/_cover", viewer.token).status.value)
        assertEquals(403, get("/garage/a/photo/new_0", editor.token).status.value)
        assertFalse(post("/garage", owner.token, GarageWrite(privateAgain, removeCover = true)).ok<Car>().cover)
        assertEquals(404, get("/garage/a/photo/_cover", owner.token).status.value)
        assertTrue(list(editor).isEmpty())
        assertEquals(403, get(path, editor.token).status.value)
        assertEquals(403, get("/garage/a/pdf", editor.token).status.value)
        assertEquals(200, get("/garage/a/pdf", owner.token).status.value)
        assertEquals(403, save(editor, changed).status.value)
    }


    private fun family(test: suspend Kit.() -> Unit) = testApplication {
        val database = Database.connect(TestDb.fresh())
        val services = Services(database)
        application { semsovet(services, version = "0.1.77") }
        Kit(this, database, services).test()
    }

    @Test
    fun firstPersonCreatesFamilyAndOwnsIt() = family {
        val pasha = signIn("pasha@example.com")
        val empty = state(pasha.token)
        assertNull(empty.family)
        assertNull(empty.notice)
        assertEquals(pasha.account, empty.account)

        val created = create(pasha.token, "  Паша ", "Семья  Ивановых")
        val family = created.family!!
        assertEquals("Семья Ивановых", family.name)
        assertEquals(pasha.account.personId, family.ownerId)
        assertEquals("Паша", created.account.name)
        val me = family.members.single()
        assertEquals(Role.ADULT, me.role)
        assertTrue(me.hasApp)
        assertFalse(me.left)

        // Человек состоит в одной семье.
        val again = post("/family", pasha.token, CreateFamilyRequest("Вторая", "Паша"))
        assertEquals(HttpStatusCode.Conflict, again.status)
        assertEquals(ErrorBody(ErrorCodes.ALREADY_IN_FAMILY, "Вы уже в семье «Семья Ивановых». Чтобы перейти в другую, сначала выйдите из неё"), again.body())

        val anya = signIn("anya@example.com")
        assertEquals(ErrorCodes.INVALID_NAME, post("/family", anya.token, CreateFamilyRequest("Петровы", " ")).error().code)
        assertEquals(ErrorCodes.INVALID_NAME, post("/family", anya.token, CreateFamilyRequest("П".repeat(61), "Аня")).error().code)
        assertEquals(HttpStatusCode.Unauthorized, get("/family", null).status)
    }

    @Test
    fun invitationLinkIsSingleUseAndWaitsUntilAccepted() = family {
        val pasha = signIn("pasha@example.com")
        create(pasha.token, "Паша")
        val invite = invite(pasha.token, Role.RELATIVE)
        assertTrue(invite.link.startsWith("https://semsovet.planovo-app.ru/i/"), invite.link)
        val code = (Links.parse(invite.link) as FamilyLink.Invite).code
        val days = (invite.expiresAt - System.currentTimeMillis()) / 86_400_000.0
        assertTrue(days in 6.99..7.01, "приглашение на 7 дней, а не $days")
        assertEquals(listOf(Role.RELATIVE), invite.state.family!!.invites.map { it.role })

        // До входа видно, что за приглашение.
        val preview: InvitePreview = get("/invites/${code.uppercase()}", null).ok()
        assertEquals(InvitePreview("Семья Ивановых", "Паша", Role.RELATIVE), preview)

        val nina = signIn("nina@example.com")
        // Не назвалась — имя нужно.
        assertEquals(ErrorCodes.INVALID_NAME, join(nina.token, invite.link).error().code)
        val joined: FamilyState = join(nina.token, invite.link, "Нина").ok()
        assertEquals(listOf("Паша" to Role.ADULT, "Нина" to Role.RELATIVE), joined.family!!.members.map { it.name to it.role })
        assertEquals(nina.account.personId, joined.account.personId)
        assertEquals(emptyList(), joined.family!!.invites, "родственнику приглашения не видны")
        assertEquals(emptyList(), family(pasha.token).invites, "принятое приглашение больше не ждёт")

        // Одноразовое.
        val anya = signIn("anya@example.com")
        assertEquals(ErrorCodes.INVITE_NOT_FOUND, join(anya.token, invite.link, "Аня").error().code)
        assertEquals(HttpStatusCode.NotFound, get("/invites/$code", null).status)
        assertEquals(ErrorCodes.INVITE_NOT_FOUND, post("/family/join", anya.token, JoinRequest("abc", "Аня")).error().code)
    }

    @Test
    fun invitationsExpireAndCanBeCancelled() = family {
        val demo = ivanovy()
        val pasha = demo.pasha
        val nina = demo.nina
        val first = invite(pasha.token, Role.ADULT)
        val second = invite(pasha.token, Role.CHILD)
        val waiting = family(pasha.token).invites
        assertEquals(listOf(Role.ADULT, Role.CHILD), waiting.map { it.role })
        assertEquals(pasha.account.personId, waiting.first().createdBy)

        // Отменить может взрослый, родственник — нет.
        assertEquals(HttpStatusCode.Forbidden, delete("/family/invites/${waiting[0].id}", nina.token).status)
        val after: FamilyState = delete("/family/invites/${waiting[0].id}", pasha.token).ok()
        assertEquals(listOf(Role.CHILD), after.family!!.invites.map { it.role })
        assertEquals(ErrorCodes.INVITE_NOT_FOUND, delete("/family/invites/${waiting[0].id}", pasha.token).error().code)

        val tema = signIn("tema@example.com")
        assertEquals(ErrorCodes.INVITE_NOT_FOUND, join(tema.token, first.link, "Тёма").error().code)
        database.txBlocking { it.update("UPDATE invite SET expires_at = now() - interval '1 second'") }
        assertEquals(ErrorCodes.INVITE_NOT_FOUND, join(tema.token, second.link, "Тёма").error().code)
        assertEquals(emptyList(), family(pasha.token).invites)
        assertEquals(1, database.txBlocking { services.families.purgeCodes(it) })

        // Родственник не приглашает.
        val denied = post("/family/invites", nina.token, InviteRequest(Role.RELATIVE))
        assertEquals(ErrorBody(ErrorCodes.FORBIDDEN, "Приглашать может только взрослый"), denied.body())
        assertEquals(HttpStatusCode.Forbidden, denied.status)
    }

    @Test
    fun inFamilyCannotJoinAnother() = family {
        val demo = ivanovy()
        val olga = signIn("olga@example.com")
        create(olga.token, "Ольга", "Петровы")
        val invite = invite(olga.token, Role.ADULT)
        assertEquals(
            "Вы уже в семье «Семья Ивановых». Чтобы перейти в другую, сначала выйдите из неё",
            join(demo.anya.token, invite.link).error().message,
        )
        val own = invite(demo.pasha.token, Role.ADULT)
        assertEquals("Вы уже в этой семье", join(demo.anya.token, own.link).error().message)
        // Приглашения остались тем, кому их отправят.
        assertEquals(1, family(olga.token).invites.size)
    }

    @Test
    fun childJoinsByInvitationWithoutEmail() = family {
        val demo = ivanovy()
        val invite = invite(demo.pasha.token, Role.CHILD)
        val code = Links.parse(invite.link)!!.code
        assertEquals(ErrorCodes.INVALID_NAME, post("/auth/invite", null, InviteLoginRequest(code, "iPhone", "")).error().code)
        val tema: LoginResponse = post("/auth/invite", null, InviteLoginRequest(code, "iPhone", "Тёма")).ok()
        assertNull(tema.account.email)
        assertEquals("Тёма", tema.account.name)
        val me = family(tema.token).members.single { it.id == tema.account.personId }
        assertEquals(Role.CHILD, me.role)
        assertTrue(me.hasApp)
        assertEquals(ErrorCodes.INVITE_NOT_FOUND, post("/auth/invite", null, InviteLoginRequest(code, "iPhone", "Тёма")).error().code)

        // Приглашение взрослого без почты не принять.
        val adult = Links.parse(invite(demo.pasha.token, Role.ADULT).link)!!.code
        assertEquals(ErrorCodes.EMAIL_NEEDED, post("/auth/invite", null, InviteLoginRequest(adult, "iPhone", "Олег")).error().code)
        assertEquals(1, family(demo.pasha.token).invites.size, "приглашение взрослого ждёт входа по почте")
    }

    @Test
    fun childLogsInByQrFromAdultsPhone() = family {
        val demo = ivanovy()
        val tema = addProfile(demo.pasha.token, "Тёма", Role.CHILD)
        assertFalse(tema.hasApp)

        val qr: ChildLoginCode = post("/family/members/${tema.id}/login", demo.anya.token).ok()
        val minutes = (qr.expiresAt - System.currentTimeMillis()) / 60_000.0
        assertTrue(minutes in 9.9..10.1, "код на 10 минут, а не $minutes")
        val code = (Links.parse(qr.link) as FamilyLink.ChildLogin).code
        val login: LoginResponse = post("/auth/qr", null, QrLoginRequest(code.uppercase(), "iPhone · iOS 26.1")).ok()
        assertEquals(Account(tema.id, null, "Тёма"), login.account)
        assertTrue(family(demo.pasha.token).members.single { it.id == tema.id }.hasApp, "у Тёмы теперь свой телефон")
        // Одноразовый: второй телефон по нему не войдёт.
        assertEquals(ErrorCodes.INVITE_NOT_FOUND, post("/auth/qr", null, QrLoginRequest(code, "iPad")).error().code)

        // Новый код заменяет прежний, устаревший не действует.
        val old = Links.parse(post("/family/members/${tema.id}/login", demo.pasha.token).ok<ChildLoginCode>().link)!!.code
        val fresh = Links.parse(post("/family/members/${tema.id}/login", demo.pasha.token).ok<ChildLoginCode>().link)!!.code
        assertEquals(ErrorCodes.INVITE_NOT_FOUND, post("/auth/qr", null, QrLoginRequest(old, "iPad")).error().code)
        database.txBlocking { it.update("UPDATE login_qr SET expires_at = now() - interval '1 second'") }
        assertEquals(ErrorCodes.INVITE_NOT_FOUND, post("/auth/qr", null, QrLoginRequest(fresh, "iPad")).error().code)

        // Код — только взрослый и только для человека без почты.
        assertEquals(HttpStatusCode.Forbidden, post("/family/members/${tema.id}/login", demo.nina.token).status)
        assertEquals(
            "У этого человека есть почта — пусть войдёт по ней",
            post("/family/members/${demo.anya.account.personId}/login", demo.pasha.token).error().message,
        )
        assertEquals(ErrorCodes.MEMBER_NOT_FOUND, post("/family/members/nobody/login", demo.pasha.token).error().code)
    }

    @Test
    fun profileWithoutPhoneIsHandedOverWithItsWishes() = family {
        val demo = ivanovy()
        val leva = addProfile(demo.anya.token, "Лёва", Role.RELATIVE)
        assertFalse(leva.hasApp)
        wish(demo.familyId, leva.id, "Удочка")

        // Родственник профили не добавляет.
        assertEquals(HttpStatusCode.Forbidden, post("/family/profiles", demo.nina.token, ProfileRequest("Кот", Role.CHILD)).status)

        val invite = invite(demo.pasha.token, Role.ADULT, personId = leva.id)
        assertEquals(Role.RELATIVE, invite.role, "роль — профиля")
        assertEquals(leva.id, invite.state.family!!.invites.single().personId)
        assertEquals(InvitePreview("Семья Ивановых", "Паша", Role.RELATIVE, "Лёва"), get("/invites/${Links.parse(invite.link)!!.code}", null).ok())

        val fold = signIn("leva@example.com")
        val joined: FamilyState = join(fold.token, invite.link).ok()
        assertEquals(leva.id, joined.account.personId, "Лёва стал своим профилем")
        assertEquals("leva@example.com", joined.account.email)
        assertEquals("Лёва", joined.account.name)
        assertTrue(joined.family!!.members.single { it.id == leva.id }.hasApp)
        assertEquals(Account(leva.id, "leva@example.com", "Лёва"), get("/auth/me", fold.token).ok())
        // Пустая строка, заведённая при входе, стёрта; желания — у Лёвы.
        assertEquals(0, database.txBlocking { c -> c.queryOne("SELECT count(*) FROM person WHERE id = ?", fold.account.personId) { it.getInt(1) } })
        assertEquals(listOf(Scope.wish(leva.id).key), journal(demo.familyId))
        // Второй вход той же почтой — тот же Лёва.
        assertEquals(leva.id, signIn("leva@example.com").account.personId)

        // Отдать можно только профиль без телефона.
        assertEquals(
            "Этот человек уже пользуется Семсоветом",
            post("/family/invites", demo.pasha.token, InviteRequest(Role.ADULT, leva.id)).error().message,
        )
    }

    @Test
    fun rolesNamesAndOwnership() = family {
        val demo = ivanovy()
        val tema = addProfile(demo.anya.token, "Тёма", Role.CHILD)
        val version = family(demo.pasha.token).version

        val changed: FamilyState = patch("/family/members/${demo.nina.account.personId}", demo.anya.token, MemberChange(role = Role.ADULT)).ok()
        assertEquals(Role.ADULT, changed.family!!.members.single { it.id == demo.nina.account.personId }.role)
        assertTrue(changed.family!!.version > version, "состав поменялся — версия выросла")
        patch("/family/members/${demo.nina.account.personId}", demo.anya.token, MemberChange(role = Role.RELATIVE)).ok<FamilyState>()

        // Родственник роли не меняет, владелец — всегда взрослый.
        assertEquals(HttpStatusCode.Forbidden, patch("/family/members/${tema.id}", demo.nina.token, MemberChange(role = Role.ADULT)).status)
        assertEquals(
            "Владелец семьи — всегда взрослый. Сначала передайте семью другому взрослому",
            patch("/family/members/${demo.pasha.account.personId}", demo.anya.token, MemberChange(role = Role.CHILD)).error().message,
        )

        // Имя: своё — сам, ребёнка — взрослый, чужое взрослое — нет.
        patch("/family/members/${tema.id}", demo.anya.token, MemberChange(name = "Артём")).ok<FamilyState>()
        patch("/family/members/${demo.nina.account.personId}", demo.nina.token, MemberChange(name = "Бабушка Нина")).ok<FamilyState>()
        assertEquals(HttpStatusCode.Forbidden, patch("/family/members/${demo.pasha.account.personId}", demo.anya.token, MemberChange(name = "Павел")).status)
        assertEquals(ErrorCodes.INVALID_NAME, patch("/family/members/${tema.id}", demo.anya.token, MemberChange(name = "")).error().code)
        assertEquals(listOf("Паша", "Аня", "Бабушка Нина", "Артём"), family(demo.pasha.token).members.map { it.name })

        // Название семьи — взрослый.
        assertEquals(HttpStatusCode.Forbidden, patch("/family", demo.nina.token, RenameFamilyRequest("Наши")).status)
        assertEquals("Ивановы", patch("/family", demo.anya.token, RenameFamilyRequest("Ивановы")).ok<FamilyState>().family!!.name)

        // Передать семью — только владелец и только взрослому со своим телефоном.
        assertEquals(HttpStatusCode.Forbidden, post("/family/owner", demo.anya.token, OwnerRequest(demo.anya.account.personId)).status)
        assertEquals(
            "Семью можно передать только взрослому со своим телефоном",
            post("/family/owner", demo.pasha.token, OwnerRequest(demo.nina.account.personId)).error().message,
        )
        val passed: FamilyState = post("/family/owner", demo.pasha.token, OwnerRequest(demo.anya.account.personId)).ok()
        assertEquals(demo.anya.account.personId, passed.family!!.ownerId)
    }

    @Test
    fun leavingKeepsWishesWithFamily() = family {
        val demo = ivanovy()
        val anyaId = demo.anya.account.personId
        wish(demo.familyId, anyaId, "Плед")

        // Владелец не уходит, пока не передал семью.
        assertEquals(
            "Сначала передайте семью другому взрослому или удалите её",
            post("/family/leave", demo.pasha.token, LeaveRequest()).error().message,
        )

        val left: FamilyState = post("/family/leave", demo.anya.token, LeaveRequest()).ok()
        assertNull(left.family)
        assertNull(left.notice)
        assertNotEquals(anyaId, left.account.personId, "у Ани новый id — прежний остался семье")
        assertEquals("anya@example.com", left.account.email)
        assertEquals("Аня", left.account.name)
        assertEquals(left.account, get("/auth/me", demo.anya.token).ok(), "телефон Ани остался вошедшим")

        val seenByPasha = family(demo.pasha.token).members
        assertEquals(listOf("Паша" to false, "Нина" to false, "Аня" to true), seenByPasha.map { it.name to it.left })
        assertFalse(seenByPasha.single { it.left }.hasApp)
        assertEquals(listOf(Scope.wish(anyaId).key), journal(demo.familyId), "желания Ани остались семье")

        // Права: ушедшая ничего не видит, её список виден семье и никем не правится.
        val access = database.txBlocking { services.families.access(it, demo.familyId) }
        assertEquals(emptySet(), access.visibleScopes(anyaId))
        assertTrue(access.canSee(demo.pasha.account.personId, Scope.wish(anyaId)))
        assertFalse(access.canWrite(demo.pasha.account.personId, Scope.wish(anyaId)))

        // В новой семье — с чистого листа.
        val olga = signIn("olga@example.com")
        create(olga.token, "Ольга", "Петровы")
        val again: FamilyState = join(demo.anya.token, invite(olga.token, Role.ADULT).link).ok()
        assertEquals("Петровы", again.family!!.name)
        assertEquals(listOf("Ольга", "Аня"), again.family!!.members.map { it.name })

        // Нина уходит и забирает свои желания.
        wish(demo.familyId, demo.nina.account.personId, "Пряжа")
        post("/family/leave", demo.nina.token, LeaveRequest(forget = true)).ok<FamilyState>()
        assertEquals(listOf("Паша", "Аня"), family(demo.pasha.token).members.map { it.name })
        assertEquals(listOf(Scope.wish(anyaId).key), journal(demo.familyId))
    }

    @Test
    fun removedMemberIsToldWhy() = family {
        val demo = ivanovy()
        val ninaId = demo.nina.account.personId
        wish(demo.familyId, ninaId, "Пряжа")

        assertEquals("Владельца семьи нельзя удалить", delete("/family/members/${demo.pasha.account.personId}", demo.anya.token).error().message)
        assertEquals("Чтобы уйти самому — «Выйти из семьи»", delete("/family/members/${demo.anya.account.personId}", demo.anya.token).error().message)
        assertEquals(HttpStatusCode.Forbidden, delete("/family/members/${demo.anya.account.personId}", demo.nina.token).status)

        delete("/family/members/$ninaId", demo.anya.token).ok<FamilyState>()
        val nina = state(demo.nina.token)
        assertNull(nina.family)
        assertEquals("Вас удалили из семьи «Семья Ивановых»", nina.notice)
        assertEquals(listOf(true), family(demo.pasha.token).members.filter { it.id == ninaId }.map { it.left })
        assertEquals(listOf(Scope.wish(ninaId).key), journal(demo.familyId))

        // Удалить данные вышедшей — строка и желания уходят совсем.
        delete("/family/members/$ninaId", demo.pasha.token).ok<FamilyState>()
        assertEquals(listOf("Паша", "Аня"), family(demo.pasha.token).members.map { it.name })
        assertEquals(emptyList(), journal(demo.familyId))

        // Профиль без телефона — сразу с данными.
        val leva = addProfile(demo.pasha.token, "Лёва", Role.CHILD)
        wish(demo.familyId, leva.id, "Мяч")
        delete("/family/members/${leva.id}?forget=true", demo.pasha.token).ok<FamilyState>()
        assertEquals(listOf("Паша", "Аня"), family(demo.pasha.token).members.map { it.name })
        assertEquals(emptyList(), journal(demo.familyId))

        // Сама Нина может создать новую семью — пометка уходит.
        assertNull(create(demo.nina.token, "Нина", "Нинины").notice)
    }

    @Test
    fun ownerDeletesFamilyAndEveryoneIsWarned() = family {
        val demo = ivanovy()
        val tema = addProfile(demo.pasha.token, "Тёма", Role.CHILD)
        wish(demo.familyId, tema.id, "Конструктор")
        invite(demo.pasha.token, Role.ADULT)

        assertEquals("Удалить семью может только владелец", delete("/family", demo.anya.token).error().message)
        val pasha: FamilyState = delete("/family", demo.pasha.token).ok()
        assertNull(pasha.family)
        assertNull(pasha.notice, "владелец удалил сам — ему пометка не нужна")
        val anya = state(demo.anya.token)
        assertNull(anya.family)
        assertEquals("Семью «Семья Ивановых» удалил владелец", anya.notice)
        assertEquals(demo.anya.account.copy(name = "Аня"), anya.account, "аккаунт Ани остался")

        database.txBlocking { c ->
            assertEquals(0, c.queryOne("SELECT count(*) FROM family") { it.getInt(1) })
            assertEquals(0, c.queryOne("SELECT count(*) FROM change_log") { it.getInt(1) })
            assertEquals(0, c.queryOne("SELECT count(*) FROM invite") { it.getInt(1) })
            assertEquals(0, c.queryOne("SELECT count(*) FROM person WHERE id = ?", tema.id) { it.getInt(1) }, "профиль Тёмы стёрт")
        }
    }

    @Test
    fun accountIsDeletedAfterSevenDaysUnlessRestored() = family {
        val demo = ivanovy()
        val ninaId = demo.nina.account.personId
        wish(demo.familyId, ninaId, "Пряжа")

        val scheduled: FamilyState = delete("/auth/account", demo.nina.token).ok()
        val days = (scheduled.account.deleteAt!! - System.currentTimeMillis()) / 86_400_000.0
        assertTrue(days in 6.99..7.01, "удаление через 7 дней, а не $days")
        assertEquals(scheduled.account.deleteAt, family(demo.pasha.token).members.single { it.id == ninaId }.deleteAt, "семья видит, что Нина уходит")
        assertEquals(scheduled.account.deleteAt, delete("/auth/account", demo.nina.token).ok<FamilyState>().account.deleteAt, "повтор срок не сдвигает")

        assertNull(post("/auth/account/restore", demo.nina.token).ok<FamilyState>().account.deleteAt)
        delete("/auth/account", demo.nina.token).ok<FamilyState>()
        assertEquals(0, services.families.purge(database), "срок ещё не подошёл")

        database.txBlocking { it.update("UPDATE person SET delete_at = now() - interval '1 second' WHERE delete_at IS NOT NULL") }
        assertEquals(1, services.families.purge(database))
        assertEquals(HttpStatusCode.Unauthorized, get("/family", demo.nina.token).status, "телефоны Нины вышли")
        assertEquals(listOf("Паша", "Аня"), family(demo.pasha.token).members.map { it.name })
        assertEquals(emptyList(), journal(demo.familyId), "желаний Нины нет")
    }

    @Test
    fun deletedOwnerPassesFamilyOnOrItIsDeleted() = family {
        val demo = ivanovy()
        // Аня когда-то была в другой семье — её желания там тоже удаляются вместе с аккаунтом.
        val olga = signIn("olga@example.com")
        create(olga.token, "Ольга", "Петровы")

        delete("/auth/account", demo.pasha.token).ok<FamilyState>()
        database.txBlocking { it.update("UPDATE person SET delete_at = now() - interval '1 second' WHERE delete_at IS NOT NULL") }
        services.families.purge(database)
        val family = family(demo.anya.token)
        assertEquals(demo.anya.account.personId, family.ownerId, "семья перешла Ане — взрослой, кто в ней дольше всех")
        assertEquals(listOf("Аня", "Нина"), family.members.map { it.name })

        // Аня уходит к Петровым, оставив желание Ивановым, и удаляет аккаунт: оно удаляется тоже.
        val anyaOld = demo.anya.account.personId
        wish(demo.familyId, anyaOld, "Плед")
        post("/family/owner", demo.anya.token, OwnerRequest(demo.nina.account.personId)).let {
            assertEquals(HttpStatusCode.Forbidden, it.status, "Нина — родственник")
        }
        patch("/family/members/${demo.nina.account.personId}", demo.anya.token, MemberChange(role = Role.ADULT)).ok<FamilyState>()
        post("/family/owner", demo.anya.token, OwnerRequest(demo.nina.account.personId)).ok<FamilyState>()
        post("/family/leave", demo.anya.token, LeaveRequest()).ok<FamilyState>()
        join(demo.anya.token, invite(olga.token, Role.ADULT).link).ok<FamilyState>()
        delete("/auth/account", demo.anya.token).ok<FamilyState>()
        database.txBlocking { it.update("UPDATE person SET delete_at = now() - interval '1 second' WHERE delete_at IS NOT NULL") }
        assertEquals(1, services.families.purge(database))
        assertEquals(emptyList(), journal(demo.familyId), "желание, оставленное Ивановым, удалено")
        assertEquals(listOf("Нина"), family(demo.nina.token).members.map { it.name })
        assertEquals(listOf("Ольга"), family(olga.token).members.map { it.name })

        // Владелец без взрослых рядом — семья удаляется вместе с ним, остальные видят почему.
        addProfile(demo.nina.token, "Тёма", Role.CHILD).let { tema ->
            val login = Links.parse(post("/family/members/${tema.id}/login", demo.nina.token).ok<ChildLoginCode>().link)!!.code
            val temaPhone: LoginResponse = post("/auth/qr", null, QrLoginRequest(login, "iPhone")).ok()
            delete("/auth/account", demo.nina.token).ok<FamilyState>()
            database.txBlocking { it.update("UPDATE person SET delete_at = now() - interval '1 second' WHERE delete_at IS NOT NULL") }
            assertEquals(1, services.families.purge(database))
            val left = state(temaPhone.token)
            assertNull(left.family)
            assertEquals("Семья «Семья Ивановых» удалена вместе с аккаунтом владельца", left.notice)
        }
    }

    /** Права на области — из таблиц сервера по ролям (architecture.md п. 3.2): родственнику — только подарки. */
    @Test
    fun accessFollowsRoles() = family {
        val demo = ivanovy()
        val tema = addProfile(demo.pasha.token, "Тёма", Role.CHILD)
        val access = database.txBlocking { services.families.access(it, demo.familyId) }
        val nina = demo.nina.account.personId

        assertEquals(setOf(ScopeKind.FAMILY, ScopeKind.WISH, ScopeKind.GIFT), access.visibleScopes(nina).mapTo(mutableSetOf()) { it.kind })
        assertFalse(access.canSee(nina, Scope.Menu))
        assertTrue(access.canSee(demo.anya.account.personId, Scope.Menu))
        listOf(demo.pasha, demo.anya, demo.nina).forEach { person ->
            assertFalse(access.canSee(person.account.personId, Scope.gift(person.account.personId)), "тайна подарков")
        }
        assertTrue(access.canWrite(demo.anya.account.personId, Scope.wish(tema.id)), "список Тёмы ведут взрослые")
        assertFalse(access.canWrite(nina, Scope.wish(tema.id)))
    }

    @Test
    fun familyLimits() = family {
        val demo = ivanovy()
        repeat(FamilyRules.MAX_INVITES) { invite(demo.pasha.token, Role.RELATIVE) }
        assertEquals(ErrorCodes.LIMIT, post("/family/invites", demo.pasha.token, InviteRequest(Role.RELATIVE)).error().code)
        repeat(FamilyRules.MAX_PEOPLE - 3) { addProfile(demo.pasha.token, "Профиль $it", Role.CHILD) }
        assertEquals(
            "В семье уже 30 человек — больше нельзя",
            post("/family/profiles", demo.pasha.token, ProfileRequest("Ещё", Role.CHILD)).error().message,
        )
    }

    @Test
    fun invitePagesWithoutApp() = family {
        val demo = ivanovy()
        val link = invite(demo.pasha.token, Role.ADULT).link
        val code = Links.parse(link)!!.code
        val page = http.get(link.removePrefix("https://semsovet.planovo-app.ru"))
        assertEquals(HttpStatusCode.OK, page.status)
        val html = page.bodyAsText()
        assertTrue("Скачать для Android" in html && APK_URL in html && TESTFLIGHT_URL in html, html)
        assertTrue("semsovet://i/$code" in html, "кнопка «Открыть в Семсовете»")
        assertFalse("Ивановых" in html, "название семьи страница не показывает")
        assertEquals("no-store", page.headers["Cache-Control"])

        val qr = http.get("/q/$code")
        assertTrue("semsovet://q/$code" in qr.bodyAsText())
        assertEquals(HttpStatusCode.NotFound, http.get("/i/123").status)

        // В журнал службы код не попадает.
        assertEquals("/i/…", logPath("/i/$code"))
        assertEquals("/invites/…", logPath("/invites/${code.uppercase()}?x=1"))
        assertEquals("/family/members/abc/login", logPath("/family/members/abc/login"))
    }

    @Test
    fun shopListsDecideWhoSeesThem() = family {
        val demo = ivanovy()
        val pasha = demo.pasha.account.personId
        val anya = demo.anya.account.personId
        val nina = demo.nina.account.personId
        // «Продукты» есть сразу: вся семья без родственников.
        assertEquals(listOf(ShopListInfo("products", listOf(pasha, anya), everyone = true)), family(demo.pasha.token).shopLists)
        assertTrue(family(demo.nina.token).shopLists.isEmpty())
        val access = database.txBlocking { services.families.access(it, demo.familyId) }
        assertTrue(access.canSee(anya, Scope.shop("products")))
        assertFalse(access.canSee(nina, Scope.shop("products")))

        // Свой список только для себя: Аня его не видит, повтор запроса ничего не меняет.
        val version = family(demo.pasha.token).version
        val garage = post("/family/shop-lists", demo.pasha.token, CreateShopListRequest("garage", listOf(pasha))).ok<FamilyState>().family!!
        assertEquals(ShopListInfo("garage", listOf(pasha), everyone = false), garage.shopLists.last())
        assertTrue(garage.version > version)
        assertEquals(garage.shopLists, post("/family/shop-lists", demo.pasha.token, CreateShopListRequest("garage", listOf(pasha))).ok<FamilyState>().family!!.shopLists)
        assertEquals(listOf("products"), family(demo.anya.token).shopLists.map { it.id })
        assertFalse(database.txBlocking { services.families.access(it, demo.familyId) }.canSee(anya, Scope.shop("garage")))

        // Чужой список не поменять, родственника не добавить, себя не убрать.
        assertEquals(HttpStatusCode.Forbidden, patch("/family/shop-lists/garage", demo.anya.token, ShopListMembers(listOf(anya))).status)
        assertEquals("Родственникам недоступны покупки", patch("/family/shop-lists/garage", demo.pasha.token, ShopListMembers(listOf(pasha, nina))).error().message)
        assertEquals(HttpStatusCode.Forbidden, patch("/family/shop-lists/products", demo.pasha.token, ShopListMembers(listOf(anya))).status)
        assertEquals(HttpStatusCode.Forbidden, post("/family/shop-lists", demo.nina.token, CreateShopListRequest("nina")).status)
        assertEquals(HttpStatusCode.BadRequest, post("/family/shop-lists", demo.pasha.token, CreateShopListRequest("не id")).status)

        // «Вся семья» — и Аня видит гараж.
        patch("/family/shop-lists/garage", demo.pasha.token, ShopListMembers(null)).ok<FamilyState>()
        assertEquals(ShopListInfo("garage", listOf(pasha, anya), everyone = true), family(demo.anya.token).shopLists.last())

        // Удалить: «Продукты» нельзя, гараж — вместе с журналом его области.
        database.txBlocking {
            Journal.append(it, demo.familyId, pasha, listOf(Change(Scope.shop("garage"), "shop_item", "milk", "name", "Молоко", Hlc(1_765_000_000_000L, 0, "fold"))))
        }
        assertEquals(HttpStatusCode.Forbidden, delete("/family/shop-lists/products", demo.anya.token).status)
        delete("/family/shop-lists/garage", demo.anya.token).ok<FamilyState>()
        assertFalse("shop:garage" in journal(demo.familyId))
        assertEquals(listOf("products"), family(demo.pasha.token).shopLists.map { it.id })
        assertEquals(ErrorCodes.SHOP_LIST_NOT_FOUND, delete("/family/shop-lists/garage", demo.pasha.token).error().code)
    }

    private companion object {
        const val ANDROID = "android/0.1.77"

        suspend inline fun <reified T> HttpResponse.ok(): T {
            assertEquals(HttpStatusCode.OK, status, bodyAsText())
            return body()
        }

        suspend fun HttpResponse.error(): ErrorBody = body()
    }
}
