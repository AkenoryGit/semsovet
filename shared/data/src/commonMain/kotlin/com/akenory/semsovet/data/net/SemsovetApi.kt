package com.akenory.semsovet.data.net

import com.akenory.semsovet.core.wire.*
import com.akenory.semsovet.core.account.LoginTexts
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.ChildLoginCode
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CodeRequest
import com.akenory.semsovet.core.wire.CodeSent
import com.akenory.semsovet.core.wire.CreateFamilyRequest
import com.akenory.semsovet.core.wire.CreateShopListRequest
import com.akenory.semsovet.core.wire.DeviceList
import com.akenory.semsovet.core.wire.Done
import com.akenory.semsovet.core.wire.ErrorBody
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.FilePaths
import com.akenory.semsovet.core.wire.FileRef
import com.akenory.semsovet.core.wire.InviteCreated
import com.akenory.semsovet.core.wire.InviteLoginRequest
import com.akenory.semsovet.core.wire.InvitePreview
import com.akenory.semsovet.core.wire.InviteRequest
import com.akenory.semsovet.core.wire.JoinRequest
import com.akenory.semsovet.core.wire.LeaveRequest
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.MemberChange
import com.akenory.semsovet.core.wire.OwnerRequest
import com.akenory.semsovet.core.wire.ProfileRequest
import com.akenory.semsovet.core.wire.PullResponse
import com.akenory.semsovet.core.wire.PushTokenRequest
import com.akenory.semsovet.core.wire.PushRequest
import com.akenory.semsovet.core.wire.PushResponse
import com.akenory.semsovet.core.wire.QrLoginRequest
import com.akenory.semsovet.core.wire.RenameFamilyRequest
import com.akenory.semsovet.core.wire.ShopListMembers
import com.akenory.semsovet.core.wire.ScopeChanges
import com.akenory.semsovet.core.wire.SyncPaths
import com.akenory.semsovet.core.wire.VerifyRequest
import com.akenory.semsovet.core.wire.WireChange
import com.akenory.semsovet.core.wire.WireJson
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import com.akenory.semsovet.core.gifts.LinkPreviews
import com.akenory.semsovet.core.wire.LinkPreview
import com.akenory.semsovet.core.wire.PreviewPaths
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer

/**
 * Ошибка запроса: [code] — из ответа сервера (`ErrorCodes`) или [OFFLINE]; [message] — текст для человека, его
 * экран показывает как есть; [retryAfter] — через сколько секунд можно снова (`too_many`).
 */
class ApiError(val code: String, override val message: String, val retryAfter: Int? = null) : Exception(message) {
    companion object {
        /** Сервер недоступен: нет сети, обрыв, таймаут. */
        const val OFFLINE = "offline"
    }
}

/**
 * Адреса сервера Семсовета (`server/README.md`): то, что ходит туда и обратно, описано в `core/wire` и
 * кодируется [WireJson] — разойтись с сервером приложение не может. Каждый запрос несёт `X-Semsovet-Client`
 * с версией приложения ([client]), вошедший — ещё и токен. Любой сбой — [ApiError].
 */
class SemsovetApi(
    private val http: HttpClient,
    private val baseUrl: String,
    private val client: ClientInfo,
) {
    suspend fun garage(token: String) = send(HttpMethod.Get, "/garage", token, Garage.serializer())

    suspend fun saveCar(token: String, write: GarageWrite) =
        send(HttpMethod.Post, "/garage", token, Car.serializer(), body(GarageWrite.serializer(), write))

    suspend fun garageFile(token: String, id: String, path: String) =
        send(HttpMethod.Get, "/garage/$id/$path", token, GarageFile.serializer())

    /** `POST /auth/code`: письмо с кодом на [email]. */
    suspend fun requestCode(email: String): CodeSent =
        send(HttpMethod.Post, "/auth/code", null, CodeSent.serializer(), body(CodeRequest.serializer(), CodeRequest(email)))

    /** `POST /auth/verify`: код из письма → токен этого телефона и человек. */
    suspend fun verify(email: String, code: String, deviceName: String): LoginResponse =
        send(HttpMethod.Post, "/auth/verify", null, LoginResponse.serializer(), body(VerifyRequest.serializer(), VerifyRequest(email, code, deviceName)))

    /** `GET /auth/me`: кто вошёл; заодно проверка, что токен ещё действует. */
    suspend fun me(token: String): Account = send(HttpMethod.Get, "/auth/me", token, Account.serializer())

    /** `GET /auth/devices`: «Мои телефоны», этот — первым. */
    suspend fun devices(token: String): DeviceList = send(HttpMethod.Get, "/auth/devices", token, DeviceList.serializer())

    /** `DELETE /auth/devices/{id}`: выйти на другом своём телефоне, например потерянном. */
    suspend fun signOutDevice(token: String, id: Long): Done = send(HttpMethod.Delete, "/auth/devices/$id", token, Done.serializer())

    /** `POST /auth/logout`: выйти на этом телефоне. */
    suspend fun logout(token: String): Done = send(HttpMethod.Post, "/auth/logout", token, Done.serializer())

    /** `POST /auth/push`: токен тихих пушей этого телефона (шаг 1.9в); `null` — не будить. */
    suspend fun pushToken(token: String, pushToken: String?): Done =
        send(HttpMethod.Post, PushTokenRequest.PATH, token, Done.serializer(), body(PushTokenRequest.serializer(), PushTokenRequest(pushToken)))

    // ------------------------------------------------------------ семья (шаг 1.8, server/README.md → «Семья»)

    /** `GET /family`: человек, его семья (null — «Новая семья») и почему семьи больше нет. */
    suspend fun family(token: String): FamilyState = send(HttpMethod.Get, "/family", token, FamilyState.serializer())

    /** `POST /family`: новая семья, её создатель — владелец. */
    suspend fun createFamily(token: String, familyName: String, name: String): FamilyState =
        send(HttpMethod.Post, "/family", token, FamilyState.serializer(), body(CreateFamilyRequest.serializer(), CreateFamilyRequest(familyName, name)))

    /** `PATCH /family`: новое название. */
    suspend fun renameFamily(token: String, familyName: String): FamilyState =
        send(HttpMethod.Patch, "/family", token, FamilyState.serializer(), body(RenameFamilyRequest.serializer(), RenameFamilyRequest(familyName)))

    /** `DELETE /family`: удалить семью (владелец). */
    suspend fun deleteFamily(token: String): FamilyState = send(HttpMethod.Delete, "/family", token, FamilyState.serializer())

    /** `POST /family/invites`: приглашение с ролью [role] или на место профиля [personId]. */
    suspend fun invite(token: String, role: Role, personId: String?): InviteCreated =
        send(HttpMethod.Post, "/family/invites", token, InviteCreated.serializer(), body(InviteRequest.serializer(), InviteRequest(role, personId)))

    /** `DELETE /family/invites/{id}`: отменить приглашение. */
    suspend fun cancelInvite(token: String, id: Long): FamilyState =
        send(HttpMethod.Delete, "/family/invites/$id", token, FamilyState.serializer())

    /** `GET /invites/{code}`: куда зовут — до входа и до ответа. */
    suspend fun invitePreview(code: String): InvitePreview = send(HttpMethod.Get, "/invites/$code", null, InvitePreview.serializer())

    /** `POST /family/join`: принять приглашение; [name] — если ещё не назвались. */
    suspend fun join(token: String, code: String, name: String): FamilyState =
        send(HttpMethod.Post, "/family/join", token, FamilyState.serializer(), body(JoinRequest.serializer(), JoinRequest(code, name)))

    /** `POST /auth/invite`: принять приглашение ребёнка без почты и войти. */
    suspend fun inviteLogin(code: String, deviceName: String, name: String): LoginResponse =
        send(HttpMethod.Post, "/auth/invite", null, LoginResponse.serializer(), body(InviteLoginRequest.serializer(), InviteLoginRequest(code, deviceName, name)))

    /** `POST /auth/qr`: войти по QR-коду «Войти на его телефоне». */
    suspend fun qrLogin(code: String, deviceName: String): LoginResponse =
        send(HttpMethod.Post, "/auth/qr", null, LoginResponse.serializer(), body(QrLoginRequest.serializer(), QrLoginRequest(code, deviceName)))

    /** `POST /family/shop-lists`: новый список покупок (шаг 3.1); [members] = null — вся семья без родственников. */
    suspend fun createShopList(token: String, id: String, members: List<String>?): FamilyState =
        send(HttpMethod.Post, "/family/shop-lists", token, FamilyState.serializer(), body(CreateShopListRequest.serializer(), CreateShopListRequest(id, members)))

    /** `PATCH /family/shop-lists/{id}`: кто видит список. */
    suspend fun shopListMembers(token: String, id: String, members: List<String>?): FamilyState =
        send(HttpMethod.Patch, "/family/shop-lists/$id", token, FamilyState.serializer(), body(ShopListMembers.serializer(), ShopListMembers(members)))

    /** `DELETE /family/shop-lists/{id}`: удалить список. */
    suspend fun deleteShopList(token: String, id: String): FamilyState = send(HttpMethod.Delete, "/family/shop-lists/$id", token, FamilyState.serializer())

    /** `POST /family/profiles`: человек без приложения. */
    suspend fun addProfile(token: String, name: String, role: Role): FamilyState =
        send(HttpMethod.Post, "/family/profiles", token, FamilyState.serializer(), body(ProfileRequest.serializer(), ProfileRequest(name, role)))

    /** `PATCH /family/members/{id}`: имя и роль; null — не менять. */
    suspend fun changeMember(token: String, id: String, name: String?, role: Role?): FamilyState =
        send(HttpMethod.Patch, "/family/members/$id", token, FamilyState.serializer(), body(MemberChange.serializer(), MemberChange(name, role)))

    /** `DELETE /family/members/{id}`: удалить из семьи; [forget] — стереть и его желания. */
    suspend fun removeMember(token: String, id: String, forget: Boolean): FamilyState =
        send(HttpMethod.Delete, "/family/members/$id" + if (forget) "?forget=true" else "", token, FamilyState.serializer())

    /** `POST /family/members/{id}/login`: QR-код входа без почты на 10 минут. */
    suspend fun childLogin(token: String, id: String): ChildLoginCode =
        send(HttpMethod.Post, "/family/members/$id/login", token, ChildLoginCode.serializer())

    /** `POST /family/leave`: выйти из семьи; [forget] — стереть и свои желания. */
    suspend fun leave(token: String, forget: Boolean): FamilyState =
        send(HttpMethod.Post, "/family/leave", token, FamilyState.serializer(), body(LeaveRequest.serializer(), LeaveRequest(forget)))

    /** `POST /family/owner`: передать семью взрослому. */
    suspend fun transferOwner(token: String, personId: String): FamilyState =
        send(HttpMethod.Post, "/family/owner", token, FamilyState.serializer(), body(OwnerRequest.serializer(), OwnerRequest(personId)))

    /** `DELETE /auth/account`: удалить аккаунт через 7 дней. */
    suspend fun deleteAccount(token: String): FamilyState = send(HttpMethod.Delete, "/auth/account", token, FamilyState.serializer())

    /** `POST /auth/account/restore`: отменить удаление аккаунта. */
    suspend fun restoreAccount(token: String): FamilyState = send(HttpMethod.Post, "/auth/account/restore", token, FamilyState.serializer())

    // ---------------------------------------------------------------- обмен (шаг 1.9а, server/README.md)

    /** `POST /sync/push`: свои правки; что не принято — с причиной. */
    suspend fun push(token: String, changes: List<WireChange>): PushResponse =
        send(HttpMethod.Post, SyncPaths.PUSH_PATH, token, PushResponse.serializer(), body(PushRequest.serializer(), PushRequest(changes)))

    /** `GET /sync/pull`: страница выдачи после номера [since]. */
    suspend fun pull(token: String, since: Long, limit: Int): PullResponse =
        send(HttpMethod.Get, "${SyncPaths.PULL_PATH}?since=$since&limit=$limit", token, PullResponse.serializer())

    /** `GET /sync/scope`: область целиком — её только что открыли. */
    suspend fun scope(token: String, scope: String): ScopeChanges =
        send(HttpMethod.Get, "${SyncPaths.SCOPE_PATH}?scope=${scope.encodeURLParameter()}", token, ScopeChanges.serializer())

    // ---------------------------------------------------------------- файлы (шаг 2.2, server/README.md)

    /** `POST /files?scope=…`: фото или документ в область [scope]; ответ — ссылка на файл для записи. */
    suspend fun upload(token: String, scope: String, bytes: ByteArray, type: String): FileRef = send(
        HttpMethod.Post, "${FilePaths.FILES_PATH}?scope=${scope.encodeURLParameter()}", token, FileRef.serializer(),
        content = ByteArrayContent(bytes, ContentType.parse(type)),
    )

    /** `GET /link-preview?url=…` (шаг 2.8): название, картинка и цена со страницы магазина — что нашлось. */
    suspend fun linkPreview(token: String, url: String): LinkPreview =
        send(HttpMethod.Get, "${PreviewPaths.PATH}?url=${url.encodeURLParameter()}", token, LinkPreview.serializer())

    /** Картинка магазина из превью — прямо с его сайта, как в браузере; не больше [LinkPreviews.IMAGE_MAX]. Не вышло — null. */
    suspend fun image(url: String): ByteArray? = try {
        network {
            val response = http.get(url)
            if (response.status.isSuccess()) response.body<ByteArray>().takeIf { it.size <= LinkPreviews.IMAGE_MAX } else null
        }
    } catch (e: ApiError) {
        null
    }

    /** `GET /files/<id>`: сам файл. */
    suspend fun file(token: String, id: String): ByteArray {
        val response = request(HttpMethod.Get, "${FilePaths.FILES_PATH}/$id", token, null)
        if (response.status.isSuccess()) return network { response.body<ByteArray>() }
        throw failure(response, network { response.bodyAsText() })
    }

    /**
     * `WS /sync/live`, пока приложение открыто: [onNew] — сразу после подключения (пока сокета не было, могло
     * прийти новое) и на каждое «есть новое». Возвращается, когда сокет закрылся; не подключился — [ApiError].
     */
    suspend fun live(token: String, onNew: () -> Unit) = network {
        http.webSocket(request = {
            url(liveUrl())
            header(ClientInfo.HEADER, client.header())
            bearerAuth(token)
        }) {
            onNew()
            for (frame in incoming) {
                if (frame is Frame.Text && frame.readText() == SyncPaths.NEW_SIGNAL) onNew()
            }
        }
    }

    private fun liveUrl(): String {
        val base = baseUrl.trimEnd('/')
        val ws = when {
            base.startsWith("https://") -> "wss://" + base.removePrefix("https://")
            base.startsWith("http://") -> "ws://" + base.removePrefix("http://")
            else -> base
        }
        return ws + SyncPaths.LIVE_PATH
    }

    private fun <T> body(serializer: KSerializer<T>, value: T): String = WireJson.encodeToString(serializer, value)

    private suspend fun <T> send(
        method: HttpMethod,
        path: String,
        token: String?,
        answer: KSerializer<T>,
        body: String? = null,
        content: OutgoingContent? = null,
    ): T {
        val response = request(method, path, token, content ?: body?.let { TextContent(it, ContentType.Application.Json) })
        val text = network { response.bodyAsText() }
        if (response.status.isSuccess()) {
            return runCatching { WireJson.decodeFromString(answer, text) }.getOrNull() ?: throw serverError()
        }
        throw failure(response, text)
    }

    private suspend fun request(method: HttpMethod, path: String, token: String?, content: OutgoingContent?): HttpResponse = network {
        http.request(baseUrl.trimEnd('/') + path) {
            this.method = method
            header(ClientInfo.HEADER, client.header())
            if (token != null) bearerAuth(token)
            if (content != null) setBody(content)
        }
    }

    /** Ответ с ошибкой. Не от Семсовета (страница Caddy, обрыв) — без кода: общий текст, а не «войдите заново». */
    private fun failure(response: HttpResponse, text: String): ApiError {
        val error = runCatching { WireJson.decodeFromString(ErrorBody.serializer(), text) }.getOrNull() ?: return serverError()
        val retryAfter = error.retryAfter ?: response.headers[HttpHeaders.RetryAfter]?.toIntOrNull()
        return ApiError(error.code, error.message, retryAfter)
    }

    private suspend fun <T> network(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw ApiError(ApiError.OFFLINE, LoginTexts.OFFLINE)
    }

    private fun serverError() = ApiError(ErrorCodes.SERVER, LoginTexts.SERVER)

    companion object {
        /** Сервер семьи (`architecture.md` п. 6): за Caddy на VPS Планово. */
        const val SERVER_URL = "https://semsovet.planovo-app.ru"
    }
}
