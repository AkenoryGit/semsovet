package com.akenory.semsovet.server

import com.akenory.semsovet.core.format.Waits
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.ErrorBody
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.Platform
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.PayloadTooLargeException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.path
import io.ktor.server.response.respond

/** Ошибка для ответа: HTTP-код, код ошибки (`core/wire` → `ErrorCodes`) и текст; [retryAfter] — секунды (429). */
class ApiException(
    val status: HttpStatusCode,
    val code: String,
    override val message: String,
    val retryAfter: Int? = null,
) : RuntimeException(message)

/** Ошибки ответа. Тексты — для человека, их показывает приложение. */
object Errors {
    fun badRequest(message: String) = ApiException(HttpStatusCode.BadRequest, ErrorCodes.BAD_REQUEST, message)
    fun unauthorized() = ApiException(HttpStatusCode.Unauthorized, ErrorCodes.UNAUTHORIZED, "Вход устарел — войдите заново")
    fun noClient() = ApiException(HttpStatusCode.BadRequest, ErrorCodes.NO_CLIENT, "В запросе нет версии приложения")
    fun updateRequired(min: AppVersion) =
        ApiException(HttpStatusCode.UpgradeRequired, ErrorCodes.UPDATE_REQUIRED, "Обновите Семсовет до версии $min или новее")

    fun invalidEmail() = ApiException(HttpStatusCode.BadRequest, ErrorCodes.INVALID_EMAIL, "Проверьте адрес почты")
    fun tooMany(seconds: Int) = seconds.coerceAtLeast(1).let {
        ApiException(HttpStatusCode.TooManyRequests, ErrorCodes.TOO_MANY, "Слишком часто — попробуйте через ${Waits.text(it)}", retryAfter = it)
    }
    fun mailDisabled() = ApiException(HttpStatusCode.ServiceUnavailable, ErrorCodes.MAIL_DISABLED, "Вход по почте пока не настроен")
    fun mailFailed() = ApiException(HttpStatusCode.ServiceUnavailable, ErrorCodes.MAIL_FAILED, "Не удалось отправить письмо — попробуйте позже")
    fun wrongCode(left: Int) = ApiException(HttpStatusCode.BadRequest, ErrorCodes.WRONG_CODE, "Неверный код. Осталось попыток: $left")
    fun codeExpired() = ApiException(HttpStatusCode.BadRequest, ErrorCodes.CODE_EXPIRED, "Код устарел — запросите новый")
    fun deviceNotFound() = ApiException(HttpStatusCode.NotFound, ErrorCodes.DEVICE_NOT_FOUND, "Этот телефон уже вышел")

    // Семья (шаг 1.8)
    fun noFamily() = ApiException(HttpStatusCode.NotFound, ErrorCodes.NO_FAMILY, "Вы пока не в семье")
    fun alreadyInFamily(name: String) = ApiException(
        HttpStatusCode.Conflict, ErrorCodes.ALREADY_IN_FAMILY,
        "Вы уже в семье «$name». Чтобы перейти в другую, сначала выйдите из неё",
    )
    fun alreadyHere() = ApiException(HttpStatusCode.Conflict, ErrorCodes.ALREADY_IN_FAMILY, "Вы уже в этой семье")
    fun inviteNotFound() = ApiException(
        HttpStatusCode.NotFound, ErrorCodes.INVITE_NOT_FOUND,
        "Приглашение не действует: оно устарело, уже принято или отменено. Попросите новое",
    )
    fun qrNotFound() = ApiException(
        HttpStatusCode.NotFound, ErrorCodes.INVITE_NOT_FOUND,
        "Код не действует: он живёт 10 минут и подходит один раз. Попросите показать новый",
    )
    fun emailNeeded() = ApiException(
        HttpStatusCode.BadRequest, ErrorCodes.EMAIL_NEEDED,
        "Это приглашение принимают после входа по почте: войдите и откройте его снова",
    )
    fun memberNotFound() = ApiException(HttpStatusCode.NotFound, ErrorCodes.MEMBER_NOT_FOUND, "Этого человека нет в семье")
    fun shopListNotFound() = ApiException(HttpStatusCode.NotFound, ErrorCodes.SHOP_LIST_NOT_FOUND, "Этого списка уже нет")
    fun forbidden(message: String) = ApiException(HttpStatusCode.Forbidden, ErrorCodes.FORBIDDEN, message)
    fun invalidName() = ApiException(HttpStatusCode.BadRequest, ErrorCodes.INVALID_NAME, "Напишите имя — до 40 знаков")
    fun invalidFamilyName() = ApiException(HttpStatusCode.BadRequest, ErrorCodes.INVALID_NAME, "Напишите название семьи — до 60 знаков")
    fun limit(message: String) = ApiException(HttpStatusCode.Conflict, ErrorCodes.LIMIT, message)

    // Файлы (шаг 2.2)
    fun fileNotFound() = ApiException(HttpStatusCode.NotFound, ErrorCodes.FILE_NOT_FOUND, "Файл не найден")
    fun fileTooLarge(max: Long) =
        ApiException(HttpStatusCode.PayloadTooLarge, ErrorCodes.TOO_LARGE, "Файл больше ${max / (1024 * 1024)} МБ")
}

/**
 * Ошибки — ответом JSON [ErrorBody] (`core/wire`): известные — со своим кодом, неверный JSON — `bad_request`,
 * слишком большой запрос — `too_large`, остальное — `server` и запись в журнал службы (без тела запроса).
 */
fun Application.installErrors() {
    install(StatusPages) {
        exception<ApiException> { call, e ->
            e.retryAfter?.let { call.response.headers.append(HttpHeaders.RetryAfter, it.toString()) }
            call.respond(e.status, ErrorBody(e.code, e.message, e.retryAfter))
        }
        exception<PayloadTooLargeException> { call, _ -> call.respondTooLarge() }
        exception<BadRequestException> { call, e ->
            if (e.tooLarge()) call.respondTooLarge() else call.respond(HttpStatusCode.BadRequest, ErrorBody(ErrorCodes.BAD_REQUEST, "Неверный запрос"))
        }
        exception<Throwable> { call, e ->
            if (e.tooLarge()) {
                call.respondTooLarge()
            } else {
                call.application.log.error("Ошибка при обработке ${call.request.path()}", e)
                call.respond(HttpStatusCode.InternalServerError, ErrorBody(ErrorCodes.SERVER, "Ошибка сервера — попробуйте позже"))
            }
        }
    }
}

private fun Throwable.tooLarge(): Boolean = generateSequence(this) { it.cause }.take(10).any { it is PayloadTooLargeException }

private suspend fun ApplicationCall.respondTooLarge() =
    respond(HttpStatusCode.PayloadTooLarge, ErrorBody(ErrorCodes.TOO_LARGE, "Слишком большой запрос"))

/** Платформа и версия приложения из заголовка `X-Semsovet-Client`; нет — 400, старее нужной — 426 «Обновите». */
fun ApplicationCall.client(minVersions: Map<Platform, AppVersion>): ClientInfo {
    val client = ClientInfo.parse(request.headers[ClientInfo.HEADER]) ?: throw Errors.noClient()
    val min = minVersions[client.platform]
    if (min != null && client.version < min) throw Errors.updateRequired(min)
    return client
}

/** Токен из `Authorization: Bearer …`; нет — null. */
fun ApplicationCall.bearer(): String? {
    val parts = request.headers[HttpHeaders.Authorization]?.trim()?.split(' ', limit = 2) ?: return null
    if (parts.size != 2 || !parts[0].equals("Bearer", ignoreCase = true)) return null
    return parts[1].trim().takeIf { it.isNotEmpty() }
}

/**
 * Адрес телефона — для предела писем с одного IP. Сервер слушает только 127.0.0.1, снаружи к нему ходит Caddy,
 * а Caddy дописывает адрес клиента в конец `X-Forwarded-For` — поэтому берётся последний (первые мог прислать
 * сам клиент), как в Персоналке. Без заголовка (тесты) — адрес соединения.
 */
fun ApplicationCall.ip(): String? =
    request.headers["X-Forwarded-For"]?.split(',')?.lastOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        ?: request.local.remoteAddress.takeIf { it.isNotEmpty() }
