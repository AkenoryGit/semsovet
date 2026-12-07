package com.akenory.semsovet.server

import com.akenory.semsovet.core.family.Links
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CreateFamilyRequest
import com.akenory.semsovet.core.wire.ErrorBody
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.FilePaths
import com.akenory.semsovet.core.wire.FileRef
import com.akenory.semsovet.core.wire.InviteCreated
import com.akenory.semsovet.core.wire.InviteRequest
import com.akenory.semsovet.core.wire.JoinRequest
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.core.wire.WireJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Duration
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Файлы (шаг 2.2, architecture.md п. 4): загрузка в область, отдача только тем, кому область видна, предел
 * места семьи, чистка файлов без хозяина. Тайна подарков: фото из `gift:<человек>` ему не отдаётся.
 */
class FilesTest {
    private class Kit(app: ApplicationTestBuilder, val database: Database, val services: Services) {
        val http: HttpClient = app.createClient { install(ContentNegotiation) { json(WireJson) } }

        fun signIn(email: String): LoginResponse =
            database.txBlocking { services.accounts.signIn(it, email, ClientInfo(Platform.ANDROID, AppVersion(0, 1, 77)), "Samsung SM-F976B") }

        fun HttpRequestBuilder.by(token: String?) {
            header(ClientInfo.HEADER, ANDROID)
            token?.let { bearerAuth(it) }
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

        /** Паша — владелец, Аня — взрослая, Нина — родственник. */
        suspend fun ivanovy(): Triple<LoginResponse, LoginResponse, LoginResponse> {
            val pasha = signIn("pasha@example.com")
            post("/family", pasha.token, CreateFamilyRequest("Семья Ивановых", "Паша")).ok<FamilyState>()
            val anya = signIn("anya@example.com")
            join(anya.token, pasha.token, Role.ADULT, "Аня")
            val nina = signIn("nina@example.com")
            join(nina.token, pasha.token, Role.RELATIVE, "Нина")
            return Triple(pasha, anya, nina)
        }

        suspend fun upload(token: String?, scope: String, bytes: ByteArray, type: ContentType = ContentType.Image.JPEG): HttpResponse =
            http.post(FilePaths.FILES_PATH) {
                by(token)
                parameter("scope", scope)
                contentType(type)
                setBody(bytes)
            }

        suspend fun download(token: String, id: String): HttpResponse = http.get("${FilePaths.FILES_PATH}/$id") { by(token) }
    }

    private fun files(quota: Long = 10_000_000, test: suspend Kit.() -> Unit) = testApplication {
        val database = Database.connect(TestDb.fresh())
        val services = Services(database, fileStore = FileStore.temporary(), familyQuota = quota)
        application { semsovet(services, version = "0.1.77") }
        Kit(this, database, services).test()
    }

    @Test
    fun wishPhotoGoesToWholeFamily() = files {
        val (pasha, anya, nina) = ivanovy()
        val photo = Random.nextBytes(150_000)
        val ref = upload(pasha.token, Scope.wish(pasha.account.personId).key, photo).ok<FileRef>()
        assertEquals(photo.size.toLong(), ref.size)
        assertEquals(sha256(photo), ref.sha256)
        assertEquals(ref, FileRef.decode(ref.encode()))

        for (who in listOf(pasha, anya, nina)) {
            val response = download(who.token, ref.id)
            assertEquals(HttpStatusCode.OK, response.status)
            assertContentEquals(photo, response.body<ByteArray>())
            assertEquals("image/jpeg", response.headers[HttpHeaders.ContentType])
            assertTrue("immutable" in response.headers[HttpHeaders.CacheControl].orEmpty())
        }

        // Чужая семья файла «не видит» — как будто его нет.
        val lena = signIn("lena@example.com")
        post("/family", lena.token, CreateFamilyRequest("Семья Лены", "Лена")).ok<FamilyState>()
        assertEquals(ErrorCodes.FILE_NOT_FOUND, download(lena.token, ref.id).error().code)
        assertEquals(ErrorCodes.FILE_NOT_FOUND, download(pasha.token, "0".repeat(32)).error().code)
        assertEquals(ErrorCodes.FILE_NOT_FOUND, download(pasha.token, "not-a-file").error().code)
    }

    @Test
    fun giftPhotoNeverReachesItsPerson() = files {
        val (pasha, anya, nina) = ivanovy()
        val idea = upload(anya.token, Scope.gift(pasha.account.personId).key, Random.nextBytes(5_000)).ok<FileRef>()
        assertEquals(HttpStatusCode.OK, download(nina.token, idea.id).status)
        val forPasha = download(pasha.token, idea.id)
        assertEquals(HttpStatusCode.NotFound, forPasha.status)
        assertEquals(ErrorCodes.FILE_NOT_FOUND, forPasha.error().code)
        // И положить фото в свою «тайную» область Паша не может.
        assertEquals(HttpStatusCode.Forbidden, upload(pasha.token, Scope.gift(pasha.account.personId).key, Random.nextBytes(10)).status)
    }

    @Test
    fun uploadRules() = files(quota = 2_500) {
        val (pasha, anya, nina) = ivanovy()
        val pashaWishes = Scope.wish(pasha.account.personId).key
        // Чужой список взрослого правит только он сам; родственнику меню не видно; без входа — 401.
        assertEquals(HttpStatusCode.Forbidden, upload(anya.token, pashaWishes, Random.nextBytes(10)).status)
        assertEquals(HttpStatusCode.Forbidden, upload(nina.token, Scope.Menu.key, Random.nextBytes(10)).status)
        assertEquals(HttpStatusCode.Unauthorized, upload(null, pashaWishes, Random.nextBytes(10)).status)
        assertEquals(ErrorCodes.BAD_REQUEST, upload(pasha.token, "wish", Random.nextBytes(10)).error().code)
        assertEquals(ErrorCodes.BAD_REQUEST, upload(pasha.token, pashaWishes, ByteArray(0)).error().code)

        // Место семьи — 2 500 байт: два файла по 1 000 входят, третий — нет. Тип — какой прислали, если знакомый.
        val png = upload(pasha.token, pashaWishes, Random.nextBytes(1_000), ContentType.Image.PNG).ok<FileRef>()
        assertEquals("image/png", download(anya.token, png.id).headers[HttpHeaders.ContentType])
        val odd = upload(pasha.token, pashaWishes, Random.nextBytes(1_000), ContentType.Text.Plain).ok<FileRef>()
        assertEquals("application/octet-stream", download(anya.token, odd.id).headers[HttpHeaders.ContentType])
        val third = upload(pasha.token, pashaWishes, Random.nextBytes(1_000))
        assertEquals(HttpStatusCode.Conflict, third.status)
        assertEquals(ErrorCodes.LIMIT, third.error().code)
    }

    @Test
    fun sweepRemovesFilesWithoutOwner() = files {
        val (pasha, _, _) = ivanovy()
        val ref = upload(pasha.token, Scope.wish(pasha.account.personId).key, Random.nextBytes(100)).ok<FileRef>()
        val store = services.files.store
        val orphan = store.path("f".repeat(32))
        Files.write(orphan, byteArrayOf(1, 2, 3))
        val known = database.txBlocking { c -> c.query("SELECT id FROM file") { it.getString(1) }.toSet() }
        // Возраст «минус 5 секунд» — все файлы уже «старые».
        assertEquals(1, store.sweep(known::contains, age = Duration.ofSeconds(-5)))
        assertFalse(Files.exists(orphan))
        assertTrue(Files.exists(store.path(ref.id)))
    }

    private companion object {
        const val ANDROID = "android/0.1.77"

        fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        suspend inline fun <reified T> HttpResponse.ok(): T {
            assertEquals(HttpStatusCode.OK, status, bodyAsText())
            return body()
        }

        suspend fun HttpResponse.error(): ErrorBody = body()
    }
}
