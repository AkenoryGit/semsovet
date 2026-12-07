package com.akenory.semsovet.data.net

import com.akenory.semsovet.core.account.LoginTexts
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CodeRequest
import com.akenory.semsovet.core.wire.CodeSent
import com.akenory.semsovet.core.wire.DeviceList
import com.akenory.semsovet.core.wire.Done
import com.akenory.semsovet.core.wire.ErrorBody
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.VerifyRequest
import com.akenory.semsovet.core.wire.WireJson
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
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

    private fun <T> body(serializer: KSerializer<T>, value: T): String = WireJson.encodeToString(serializer, value)

    private suspend fun <T> send(method: HttpMethod, path: String, token: String?, answer: KSerializer<T>, body: String? = null): T {
        val response = network {
            http.request(baseUrl.trimEnd('/') + path) {
                this.method = method
                header(ClientInfo.HEADER, client.header())
                if (token != null) bearerAuth(token)
                if (body != null) setBody(TextContent(body, ContentType.Application.Json))
            }
        }
        val text = network { response.bodyAsText() }
        if (response.status.isSuccess()) {
            return runCatching { WireJson.decodeFromString(answer, text) }.getOrNull() ?: throw serverError()
        }
        // Ответ не от Семсовета (страница Caddy, обрыв) — без кода: общий текст, а не «войдите заново».
        val error = runCatching { WireJson.decodeFromString(ErrorBody.serializer(), text) }.getOrNull() ?: throw serverError()
        val retryAfter = error.retryAfter ?: response.headers[HttpHeaders.RetryAfter]?.toIntOrNull()
        throw ApiError(error.code, error.message, retryAfter)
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
