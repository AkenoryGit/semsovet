package com.akenory.semsovet.data.net

import com.akenory.semsovet.core.wire.Car
import com.akenory.semsovet.core.wire.Garage
import com.akenory.semsovet.core.wire.GarageWrite
import com.akenory.semsovet.core.account.Emails
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CodeRequest
import com.akenory.semsovet.core.wire.CodeSent
import com.akenory.semsovet.core.wire.DeviceInfo
import com.akenory.semsovet.core.wire.DeviceList
import com.akenory.semsovet.core.wire.Done
import com.akenory.semsovet.core.wire.ErrorBody
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.FilePaths
import com.akenory.semsovet.core.wire.FileRef
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.core.wire.PushTokenRequest
import com.akenory.semsovet.core.wire.VerifyRequest
import com.akenory.semsovet.core.wire.WireJson
import com.akenory.semsovet.data.account.MemoryBox
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.db.DatabaseFile
import com.akenory.semsovet.data.db.PhoneData
import com.akenory.semsovet.data.db.SemsovetDatabase
import com.akenory.semsovet.data.db.inMemorySemsovetDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import com.akenory.semsovet.core.wire.LinkPreview
import com.akenory.semsovet.core.wire.PreviewPaths
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.serialization.KSerializer
import java.io.IOException

/**
 * Сервер входа в памяти — те же адреса, ответы и коды ошибок, что `server/.../AuthRoutes.kt` и `Api.kt`
 * (как FakeServer Персоналки). Код в письме всегда [CODE]; [offline] — нет связи; [minVersion] — «Обновите».
 * Для тестов слоя данных и экранов (`shared/ui`).
 */
class FakeServer {
    val garageCars = mutableMapOf<String, Car>()
    /**
     * Человек — и аккаунт, и строка семьи, как `person` на сервере: [email] null у профиля без телефона и у
     * ребёнка, вошедшего по QR; [familyId] null — без семьи.
     */
    class Person(
        val id: String,
        val email: String?,
        var name: String = "",
        var familyId: String? = null,
        var role: Role = Role.ADULT,
        var hasApp: Boolean = true,
        var left: Boolean = false,
        var joinedAt: Long = 0,
        var deleteAt: Long? = null,
        var notice: String? = null,
    )

    class Device(val id: Long, var person: Person, val name: String, val platform: Platform, val token: String, val signedInAt: Long, var lastSeenAt: Long) {
        /** Токен тихих пушей (`POST /auth/push`, шаг 1.9в). */
        var pushToken: String? = null
    }

    /** Люди с почтой — по почте. */
    val people = mutableMapOf<String, Person>()

    /** Люди без почты: профили без телефона, вышедшие из семьи, дети после входа по QR. */
    val others = mutableListOf<Person>()

    val families = mutableListOf<FakeFamily>()
    val invites = mutableListOf<FakeInvite>()
    val devices = mutableListOf<Device>()

    /** Запросы по порядку: «POST /auth/code» и заголовки — для проверок. */
    val requests = mutableListOf<HttpRequestData>()

    /** Кому ушли письма с кодом. */
    val letters = mutableListOf<String>()

    var offline = false
    var minVersion: AppVersion? = null

    /** Следующий `/auth/code` ответит «слишком часто», ждать столько секунд. */
    var tooManyFor: Int? = null

    /** Часы сервера для «на связи», миллисекунды UTC. */
    var now = 1_797_933_600_000L

    private val pending = mutableMapOf<String, Int>()
    internal var next = 1L
    private var personCount = 0

    /** Человек с почтой [email] уже входил с другого телефона [name], [hoursAgo] часов назад. */
    fun otherPhone(email: String, name: String, platform: Platform = Platform.IOS, hoursAgo: Int = 30): Device {
        val person = person(email)
        val at = now - hoursAgo * 3_600_000L
        return Device(next++, person, name, platform, "ss1_${next}", at, at).also { devices += it }
    }

    /** Телефон с этим токеном — вышел ли на нём человек (сервер забыл токен). */
    fun signedIn(token: String): Boolean = devices.any { it.token == token }

    /** Файлы семьи (шаг 2.2а): номер → байты, без проверки областей — её проверяют тесты сервера. */
    val files = mutableMapOf<String, ByteArray>()

    /** Превью ссылок (шаг 2.8): ссылка → что «нашёл» сервер; картинки магазинов — адрес → байты. */
    val previews = mutableMapOf<String, LinkPreview>()
    val shop = mutableMapOf<String, ByteArray>()

    val engine = MockEngine { request -> handle(request) }

    /** Клиент сервера для телефона с версией [client]. */
    fun api(client: ClientInfo = ANDROID): SemsovetApi = SemsovetApi(HttpClient(engine), "https://$HOST", client)

    private fun person(email: String) = people.getOrPut(email) { Person(id = newPersonId(), email = email) }

    internal fun newPersonId(): String = "p" + (++personCount).toString().padStart(31, '0')

    /** Все люди: с почтой и без. */
    internal fun everyone(): List<Person> = people.values + others

    private fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
        if (offline) throw IOException("нет сети")
        // Сайт магазина, не сервер Семсовета: картинка из превью.
        if (request.url.host != HOST) {
            val bytes = shop[request.url.toString()] ?: return respond(ByteArray(0), HttpStatusCode.NotFound)
            return respond(bytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/jpeg"))
        }
        requests += request
        val client = ClientInfo.parse(request.headers[ClientInfo.HEADER])
            ?: return error(HttpStatusCode.BadRequest, ErrorCodes.NO_CLIENT, "В запросе нет версии приложения")
        minVersion?.let { min ->
            if (client.version < min) return error(HttpStatusCode.UpgradeRequired, ErrorCodes.UPDATE_REQUIRED, "Обновите Семсовет до версии $min или новее")
        }
        val path = request.url.encodedPath
        openFamily(this, request, path, client)?.let { return it }
        return when {
            request.method == HttpMethod.Post && path == "/auth/code" -> code(request)
            request.method == HttpMethod.Post && path == "/auth/verify" -> verify(request, client)
            else -> {
                val token = request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")
                val device = devices.firstOrNull { it.token == token }
                    ?: return error(HttpStatusCode.Unauthorized, ErrorCodes.UNAUTHORIZED, "Вход устарел — войдите заново")
                device.lastSeenAt = now
                family(this, request, path, device)?.let { return it }
                when {
                    path == "/garage" && request.method == HttpMethod.Get ->
                        ok(Garage.serializer(), Garage(garageCars.values.filter { it.sees(account(device.person).personId) }))
                    path == "/garage" && request.method == HttpMethod.Post -> {
                        val car = body(request, GarageWrite.serializer()).car
                        val saved = car.copy(version = car.version + 1)
                        garageCars[car.id] = saved
                        ok(Car.serializer(), saved)
                    }
                    request.method == HttpMethod.Get && path == "/auth/me" -> ok(Account.serializer(), account(device.person))
                    request.method == HttpMethod.Get && path == "/auth/devices" -> ok(DeviceList.serializer(), deviceList(device))
                    request.method == HttpMethod.Delete && path.startsWith("/auth/devices/") -> {
                        val id = path.removePrefix("/auth/devices/").toLongOrNull()
                        val target = devices.firstOrNull { it.id == id && it.person == device.person }
                            ?: return error(HttpStatusCode.NotFound, ErrorCodes.DEVICE_NOT_FOUND, "Этот телефон уже вышел")
                        devices.remove(target)
                        ok(Done.serializer(), Done())
                    }
                    request.method == HttpMethod.Post && path == FilePaths.FILES_PATH -> {
                        val bytes = (request.body as OutgoingContent.ByteArrayContent).bytes()
                        val id = (files.size + 1).toString().padStart(32, '0')
                        files[id] = bytes
                        ok(FileRef.serializer(), FileRef(id, bytes.size.toLong(), "0".repeat(64)))
                    }
                    request.method == HttpMethod.Get && path.startsWith(FilePaths.FILES_PATH + "/") -> {
                        val bytes = files[path.removePrefix(FilePaths.FILES_PATH + "/")]
                            ?: return error(HttpStatusCode.NotFound, ErrorCodes.FILE_NOT_FOUND, "Файла нет")
                        respond(bytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/jpeg"))
                    }
                    request.method == HttpMethod.Get && path == PreviewPaths.PATH ->
                        ok(LinkPreview.serializer(), previews[request.url.parameters["url"]] ?: LinkPreview())
                    request.method == HttpMethod.Post && path == PushTokenRequest.PATH -> {
                        device.pushToken = body(request, PushTokenRequest.serializer()).token
                        ok(Done.serializer(), Done())
                    }
                    request.method == HttpMethod.Post && path == "/auth/logout" -> {
                        devices.remove(device)
                        ok(Done.serializer(), Done())
                    }
                    else -> error(HttpStatusCode.NotFound, ErrorCodes.BAD_REQUEST, "Нет такого адреса")
                }
            }
        }
    }

    private fun MockRequestHandleScope.code(request: HttpRequestData): HttpResponseData {
        val email = Emails.normalize(body(request, CodeRequest.serializer()).email)
            ?: return error(HttpStatusCode.BadRequest, ErrorCodes.INVALID_EMAIL, "Проверьте адрес почты")
        tooManyFor?.let { seconds ->
            tooManyFor = null
            return error(HttpStatusCode.TooManyRequests, ErrorCodes.TOO_MANY, "Слишком часто — попробуйте через $seconds секунд", seconds)
        }
        letters += email
        pending[email] = 5
        return ok(CodeSent.serializer(), CodeSent(resendSeconds = 60, validMinutes = 10))
    }

    private fun MockRequestHandleScope.verify(request: HttpRequestData, client: ClientInfo): HttpResponseData {
        val body = body(request, VerifyRequest.serializer())
        val email = Emails.normalize(body.email) ?: return error(HttpStatusCode.BadRequest, ErrorCodes.INVALID_EMAIL, "Проверьте адрес почты")
        val left = pending[email] ?: return error(HttpStatusCode.BadRequest, ErrorCodes.CODE_EXPIRED, "Код устарел — запросите новый")
        if (body.code != CODE) {
            if (left <= 1) pending.remove(email) else pending[email] = left - 1
            return if (left <= 1) {
                error(HttpStatusCode.BadRequest, ErrorCodes.CODE_EXPIRED, "Код устарел — запросите новый")
            } else {
                error(HttpStatusCode.BadRequest, ErrorCodes.WRONG_CODE, "Неверный код. Осталось попыток: ${left - 1}")
            }
        }
        pending.remove(email)
        return ok(LoginResponse.serializer(), login(person(email), body.deviceName, client))
    }

    internal fun account(person: Person) = Account(person.id, person.email, person.name, person.deleteAt)

    /** Вошли на новом телефоне [person]: токен, как у настоящего сервера. */
    internal fun login(person: Person, deviceName: String, client: ClientInfo): LoginResponse {
        val device = Device(next++, person, deviceName, client.platform, "ss1_test_${next}", now, now)
        devices += device
        return LoginResponse(device.token, account(person))
    }

    private fun deviceList(current: Device) = DeviceList(
        devices.filter { it.person == current.person }
            .sortedWith(compareByDescending<Device> { it == current }.thenByDescending { it.lastSeenAt })
            .map { DeviceInfo(it.id, it.name, it.platform, it.signedInAt, it.lastSeenAt, current = it == current) },
    )

    internal fun <T> body(request: HttpRequestData, serializer: KSerializer<T>): T =
        WireJson.decodeFromString(serializer, (request.body as TextContent).text)

    internal fun <T> MockRequestHandleScope.ok(serializer: KSerializer<T>, value: T) =
        respond(WireJson.encodeToString(serializer, value), HttpStatusCode.OK, JSON)

    internal fun MockRequestHandleScope.error(status: HttpStatusCode, code: String, message: String, retryAfter: Int? = null) =
        respond(WireJson.encodeToString(ErrorBody.serializer(), ErrorBody(code, message, retryAfter)), status, JSON)

    companion object {
        /** Код в каждом письме. */
        const val CODE = "481516"
        const val HOST = "semsovet.test"
        val ANDROID = ClientInfo(Platform.ANDROID, AppVersion(0, 1, 42))
        private val JSON = headersOf(HttpHeaders.ContentType, "application/json")
    }
}

/** База телефона в памяти: каждое открытие после стирания — пустая база. [wipes] — сколько раз стирали. */
class MemoryDatabaseFile : DatabaseFile {
    var wipes = 0
        private set

    override fun open(): SemsovetDatabase = inMemorySemsovetDatabase()

    override fun delete() {
        wipes++
    }
}

/**
 * Телефон для тестов: сессия на этом сервере с хранилищем [box] и базой в памяти. Уже вошедший — с [signedInBox].
 */
fun FakeServer.phone(
    box: MemoryBox = MemoryBox(),
    file: MemoryDatabaseFile = MemoryDatabaseFile(),
    client: ClientInfo = FakeServer.ANDROID,
    deviceName: String = "Samsung SM-F976B",
): Session = Session(api(client), box, PhoneData(file), deviceName)

/**
 * Хранилище телефона, на котором [email] уже вошёл: токен выдан этим сервером — как после настоящего входа.
 */
fun FakeServer.signedInBox(email: String, deviceName: String = "Samsung SM-F976B", platform: Platform = Platform.ANDROID): MemoryBox {
    val device = otherPhone(email, deviceName, platform, hoursAgo = 0)
    val account = Account(device.person.id, device.person.email, device.person.name)
    return MemoryBox(
        Session.TOKEN to device.token,
        Session.ACCOUNT to WireJson.encodeToString(Account.serializer(), account),
    )
}
