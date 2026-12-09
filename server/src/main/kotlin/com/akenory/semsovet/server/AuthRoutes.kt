package com.akenory.semsovet.server

import com.akenory.semsovet.core.account.Emails
import com.akenory.semsovet.core.account.LoginCodes
import com.akenory.semsovet.core.wire.CodeRequest
import com.akenory.semsovet.core.wire.CodeSent
import com.akenory.semsovet.core.wire.DeviceList
import com.akenory.semsovet.core.wire.Done
import com.akenory.semsovet.core.wire.PushTokenRequest
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.VerifyRequest
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.log
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post

/**
 * Вход (шаг 1.7, 01-family п. 1.1; адреса — server/README.md):
 * `POST /auth/code`, `POST /auth/verify`, `GET /auth/me`, `GET /auth/devices`, `DELETE /auth/devices/{id}`,
 * `POST /auth/logout`. В каждом запросе — заголовок `X-Semsovet-Client` с версией приложения.
 */
fun Route.auth(s: Services) {
    post("/auth/code") {
        call.client(s.minVersions)
        if (!s.mailer.enabled) throw Errors.mailDisabled()
        val email = Emails.normalize(call.receive<CodeRequest>().email) ?: throw Errors.invalidEmail()
        val ip = call.ip()
        val code = s.database.tx { s.logins.prepare(it, email, ip) }
        val letter = Letters.loginCode(code)
        try {
            s.mailer.send(email, letter.subject, letter.text)
        } catch (e: MailException) {
            call.application.log.warn("Письмо с кодом не ушло: ${e.message}")
            s.database.tx { s.logins.cancel(it, email) }
            throw Errors.mailFailed()
        }
        call.respond(CodeSent(Logins.RESEND_SECONDS, LoginCodes.VALID_MINUTES))
    }

    post("/auth/verify") {
        val client = call.client(s.minVersions)
        val request = call.receive<VerifyRequest>()
        val email = Emails.normalize(request.email) ?: throw Errors.invalidEmail()
        // Неверную попытку надо сохранить, поэтому ошибка — уже после транзакции.
        val result = s.database.tx { c ->
            when (val check = s.logins.check(c, email, request.code)) {
                CodeCheck.Ok -> s.accounts.signIn(c, email, client, request.deviceName)
                else -> check
            }
        }
        when (result) {
            is LoginResponse -> call.respond(result)
            is CodeCheck.Wrong -> throw Errors.wrongCode(result.attemptsLeft)
            else -> throw Errors.codeExpired()
        }
    }

    get("/auth/me") {
        val device = call.device(s)
        call.respond(s.database.tx { s.accounts.account(it, device.personId) } ?: throw Errors.unauthorized())
    }

    get("/auth/devices") {
        val device = call.device(s)
        call.respond(DeviceList(s.database.tx { s.accounts.devices(it, device.personId, device.deviceId) }))
    }

    // Выйти на своём телефоне из «Мои телефоны» — например, на потерянном. Свой же телефон — как /auth/logout.
    delete("/auth/devices/{id}") {
        val device = call.device(s)
        val target = call.parameters["id"]?.toLongOrNull() ?: throw Errors.deviceNotFound()
        if (!s.database.tx { s.accounts.signOut(it, device.personId, target) }) throw Errors.deviceNotFound()
        call.respond(Done())
    }

    // Токен тихих пушей (шаг 1.9б): телефон шлёт его после входа и когда Google или Apple выдали новый.
    post(PushTokenRequest.PATH) {
        val device = call.device(s)
        val token = call.receive<PushTokenRequest>().token?.trim()?.takeIf { it.isNotEmpty() }
        if (token != null && (token.length > PushTokenRequest.MAX_LENGTH || token.any { it.isWhitespace() || it.isISOControl() })) {
            throw Errors.badRequest("Не тот токен пушей")
        }
        s.database.tx { s.accounts.setPushToken(it, device.deviceId, token) }
        call.respond(Done())
    }

    post("/auth/logout") {
        val device = call.device(s)
        s.database.tx { s.accounts.signOut(it, device.personId, device.deviceId) }
        call.respond(Done())
    }
}

/**
 * Кто спрашивает: версия приложения (`X-Semsovet-Client`) и токен (`Authorization: Bearer …`).
 * Ошибки — [ApiException]: 400 без версии, 426 «Обновите», 401 «войдите заново».
 */
suspend fun ApplicationCall.device(s: Services): DeviceSession {
    val client = client(s.minVersions)
    val token = bearer() ?: throw Errors.unauthorized()
    return s.database.tx { s.accounts.session(it, token, client) } ?: throw Errors.unauthorized()
}
