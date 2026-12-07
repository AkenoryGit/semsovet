package com.akenory.semsovet.core.family

/** Ссылка из приглашения или QR-кода: что в ней и какой код. */
sealed interface FamilyLink {
    val code: String

    /** Приглашение в семью: `https://semsovet.planovo-app.ru/i/<код>`, одноразовое, на 7 дней. */
    data class Invite(override val code: String) : FamilyLink

    /** Вход без почты («Войти на его телефоне»): `…/q/<код>`, одноразовый, на 10 минут. */
    data class ChildLogin(override val code: String) : FamilyLink
}

/**
 * Ссылки приглашений и входа по QR (01-family п. 1.1–1.2). В QR-коде — та же ссылка, что в сообщении: камера
 * телефона без Семсовета откроет страницу «Скачать Семсовет», а «Войти по QR-коду» в приложении разберёт её
 * здесь. Ссылка `semsovet://i/<код>` открывает приложение со страницы приглашения.
 *
 * Код — 24 знака из [ALPHABET] (120 случайных бит): подобрать его нельзя, поэтому пределов попыток нет.
 * На сервере хранится только SHA-256 кода.
 */
object Links {
    const val HOST = "semsovet.planovo-app.ru"
    const val APP_SCHEME = "semsovet"
    const val CODE_LENGTH = 24

    /** Base32 Крокфорда маленькими буквами: без «i», «l», «o» и «u» — их не спутать с цифрами. */
    const val ALPHABET = "0123456789abcdefghjkmnpqrstvwxyz"

    private const val INVITE = "i"
    private const val LOGIN = "q"

    fun invite(code: String): String = "https://$HOST/$INVITE/$code"

    fun childLogin(code: String): String = "https://$HOST/$LOGIN/$code"

    /** Та же ссылка для приложения: кнопка «Открыть в Семсовете» на странице приглашения. */
    fun inApp(link: FamilyLink): String = "$APP_SCHEME://${link.path()}/${link.code}"

    fun isCode(text: String): Boolean = text.length == CODE_LENGTH && text.all { it in ALPHABET }

    /** Код из случайных байтов, по 5 бит на знак: 15 байт — 24 знака. */
    fun encode(bytes: ByteArray): String {
        val out = StringBuilder()
        var buffer = 0
        var bits = 0
        for (byte in bytes) {
            buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                out.append(ALPHABET[(buffer shr (bits - 5)) and 31])
                bits -= 5
            }
        }
        if (bits > 0) out.append(ALPHABET[(buffer shl (5 - bits)) and 31])
        return out.toString()
    }

    /**
     * Что за ссылку отсканировали или открыли: `https://semsovet.planovo-app.ru/i/<код>`, без `https://`,
     * `semsovet://i/<код>`; то же с `/q/`. Большие буквы в коде не мешают. Чужая ссылка или неполный код — null.
     */
    fun parse(text: String): FamilyLink? {
        val trimmed = text.trim()
        val lower = trimmed.lowercase()
        val rest = if (lower.startsWith("$APP_SCHEME://")) {
            trimmed.substring(APP_SCHEME.length + 3)
        } else {
            val noScheme = when {
                lower.startsWith("https://") -> trimmed.substring(8)
                lower.startsWith("http://") -> trimmed.substring(7)
                else -> trimmed
            }
            if (!noScheme.substringBefore('/').equals(HOST, ignoreCase = true)) return null
            noScheme.substringAfter('/', "")
        }
        val parts = rest.substringBefore('?').substringBefore('#').trimEnd('/').split('/')
        if (parts.size != 2) return null
        val code = parts[1].lowercase().takeIf(::isCode) ?: return null
        return when (parts[0].lowercase()) {
            INVITE -> FamilyLink.Invite(code)
            LOGIN -> FamilyLink.ChildLogin(code)
            else -> null
        }
    }

    /**
     * Ссылка где-то в тексте: вставили сообщение целиком («Паша зовёт вас в Семсовет: https://…/i/<код>»).
     * Берётся первая подходящая; знаки препинания вокруг не мешают.
     */
    fun find(text: String): FamilyLink? = parse(text) ?: text.split(Regex("\\s+"))
        .map { it.trim('.', ',', ';', ':', '!', '?', '«', '»', '"', '(', ')', '<', '>') }
        .firstNotNullOfOrNull(::parse)

    private fun FamilyLink.path(): String = when (this) {
        is FamilyLink.Invite -> INVITE
        is FamilyLink.ChildLogin -> LOGIN
    }
}
