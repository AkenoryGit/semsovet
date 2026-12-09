package com.akenory.semsovet.core.wire

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Что ходит между телефоном и сервером (JSON) — одно описание для сервера и приложений, как wire в Планово:
// разойтись они не могут. Адреса — architecture.md п. 6 и server/README.md.

/** Настройки JSON обмена: неизвестные поля пропускаются — новый сервер не ломает старое приложение. */
val WireJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

// ---------------------------------------------------------------- вход (шаг 1.7, 01-family п. 1.1)

/** `POST /auth/code`: прислать код на почту. */
@Serializable
data class CodeRequest(val email: String)

/** Код отправлен: следующий можно запросить через [resendSeconds] секунд, этот действует [validMinutes] минут. */
@Serializable
data class CodeSent(val resendSeconds: Int, val validMinutes: Int)

/** `POST /auth/verify`: код из письма; [deviceName] — имя телефона для «Мои телефоны» («Samsung SM-F976B»). */
@Serializable
data class VerifyRequest(val email: String, val code: String, val deviceName: String)

/** Вошли: [token] телефон хранит в Keystore или Связке ключей и шлёт в `Authorization: Bearer …`. */
@Serializable
data class LoginResponse(val token: String, val account: Account)

/**
 * Человек, который вошёл. [personId] — его id в семье (он же автор правок в журнале). [email] — null у ребёнка,
 * вошедшего по QR (шаг 1.8). [name] пустое, пока человек не назвался (новая семья, шаг 1.8).
 * [deleteAt] — аккаунт удалится в это время (мс UTC), пока можно отменить (01-family п. 1.6).
 *
 * [personId] может смениться: человек вышел из семьи (его желания остаются ей под прежним id) или принял
 * профиль, который вели взрослые. Телефон тогда стирает данные прежней семьи.
 */
@Serializable
data class Account(val personId: String, val email: String?, val name: String, val deleteAt: Long? = null)

/**
 * Телефон в «Мои телефоны»: [signedInAt] — когда вошёл, [lastSeenAt] — когда последний раз был на связи
 * (с точностью до часа), оба — миллисекунды от 1970 года (UTC). [current] — тот, с которого спрашивают.
 */
@Serializable
data class DeviceInfo(
    val id: Long,
    val name: String,
    val platform: Platform,
    val signedInAt: Long,
    val lastSeenAt: Long,
    val current: Boolean,
)

/** `GET /auth/devices`: телефоны человека, этот — первым, остальные — кто недавно был на связи. */
@Serializable
data class DeviceList(val devices: List<DeviceInfo>)

/** Ответ без данных: «сделано». */
@Serializable
data class Done(val ok: Boolean = true)

/**
 * Токен тихих пушей этого телефона (шаг 1.9б): Android — FCM, iPhone — APNs; `null` — не будить.
 * `POST` [PATH]; тот же токен у другого телефона сервер забывает (телефон переустановили, вошли заново).
 */
@Serializable
data class PushTokenRequest(val token: String? = null) {
    companion object {
        const val PATH = "/auth/push"

        /** Длиннее токенов FCM (~160 знаков) и APNs (64) с большим запасом. */
        const val MAX_LENGTH = 4096
    }
}

// ---------------------------------------------------------------- ошибки

/**
 * Ошибка сервера: [code] — для приложения (см. [ErrorCodes]), [message] — текст для человека, по-русски;
 * [retryAfter] — через сколько секунд можно снова (у `too_many`).
 */
@Serializable
data class ErrorBody(val code: String, val message: String, val retryAfter: Int? = null)

/** Коды ошибок, на которые приложение отвечает по-своему; остальные — просто показать [ErrorBody.message]. */
object ErrorCodes {
    /** Токен не действует (вышли на этом телефоне из «Мои телефоны» другого) — стереть данные и показать вход. */
    const val UNAUTHORIZED = "unauthorized"

    /** Приложение старее, чем принимает сервер, — «Обновите Семсовет». */
    const val UPDATE_REQUIRED = "update_required"

    /** Слишком часто — ждать [ErrorBody.retryAfter] секунд. */
    const val TOO_MANY = "too_many"

    const val INVALID_EMAIL = "invalid_email"
    const val WRONG_CODE = "wrong_code"

    /** Код устарел или попытки кончились — запросить новый. */
    const val CODE_EXPIRED = "code_expired"

    /** Почта на сервере не настроена или письмо не ушло. */
    const val MAIL_DISABLED = "mail_disabled"
    const val MAIL_FAILED = "mail_failed"

    const val DEVICE_NOT_FOUND = "device_not_found"

    // Семья (шаг 1.8)

    /** У человека нет семьи — показать «Новая семья». */
    const val NO_FAMILY = "no_family"

    /** Человек уже в семье: создать вторую или принять приглашение нельзя (п. 1.2). */
    const val ALREADY_IN_FAMILY = "already_in_family"

    /** Приглашение или QR-код не найден: устарел, уже использован или отменён. */
    const val INVITE_NOT_FOUND = "invite_not_found"

    /** Приглашение не для ребёнка — принять его можно только после входа по почте. */
    const val EMAIL_NEEDED = "email_needed"

    /** Нет такого человека в семье. */
    const val MEMBER_NOT_FOUND = "member_not_found"

    /** Нельзя по правилам семьи (`FamilyRules`): текст объясняет почему. */
    const val FORBIDDEN = "forbidden"

    /** Имя или название пустое либо слишком длинное. */
    const val INVALID_NAME = "invalid_name"

    /** Предел семьи: людей, приглашений или места для файлов. */
    const val LIMIT = "limit"

    /** Файла нет или он не виден спрашивающему (шаг 2.2) — для телефона одно и то же. */
    const val FILE_NOT_FOUND = "file_not_found"

    /** Списка покупок нет или он не виден спрашивающему (шаг 3.1). */
    const val SHOP_LIST_NOT_FOUND = "shop_list_not_found"
    const val BAD_REQUEST = "bad_request"
    const val NO_CLIENT = "no_client"
    const val TOO_LARGE = "too_large"
    const val SERVER = "server"
}
