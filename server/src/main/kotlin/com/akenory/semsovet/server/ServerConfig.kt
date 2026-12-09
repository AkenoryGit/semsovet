package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.FileRules
import com.akenory.semsovet.core.wire.Platform

/**
 * Настройки сервера — из переменных окружения (architecture.md п. 6). На VPS их задаёт файл окружения службы
 * `/etc/semsovet/semsovet.env` с правами только для неё; его пишет выкладка (`deploy/setup.sh`).
 *
 * - `SEMSOVET_DB_URL`, `SEMSOVET_DB_USER`, `SEMSOVET_DB_PASSWORD` — база PostgreSQL;
 * - `SEMSOVET_HOST`, `SEMSOVET_PORT` — где слушать (по умолчанию 127.0.0.1:8100: снаружи — только через Caddy);
 * - `SEMSOVET_SMTP_HOST`, `SEMSOVET_SMTP_PORT` (465), `SEMSOVET_SMTP_TLS` (`ssl`, `starttls`, `none`; по умолчанию —
 *   по порту), `SEMSOVET_SMTP_USER`, `SEMSOVET_SMTP_PASSWORD`, `SEMSOVET_MAIL_FROM` — ящик для писем с кодами входа
 *   (шаг 1.7; ящик Планово на Mail.ru, его берёт `setup.sh`). Нет ящика — вход по почте отвечает «не настроен»;
 * - `SEMSOVET_MIN_ANDROID`, `SEMSOVET_MIN_IOS` — самая старая версия приложения, с которой сервер работает
 *   («0.1.42»): старее — «Обновите Семсовет». Не заданы — любая;
 * - `SEMSOVET_FCM_CREDENTIALS` — файл JSON-ключа сервисного аккаунта Firebase (тихие пуши на Android, шаг 1.9б;
 *   на сервере — `/etc/semsovet/fcm.json` из секрета `FCM_SERVICE_ACCOUNT`);
 * - `SEMSOVET_APNS_KEY`, `SEMSOVET_APNS_KEY_ID`, `SEMSOVET_APNS_TEAM_ID`, `SEMSOVET_APNS_TOPIC` — ключ APNs (файл .p8,
 *   на сервере — `/etc/semsovet/apns.p8` из секретов `APNS_KEY`, `APNS_KEY_ID`), номер команды Apple и пакет приложения
 *   (по умолчанию `com.akenory.semsovet`) — тихие пуши на iPhone. Нет ключей — без пушей.
 */
data class ServerConfig(
    /** Адрес базы, например `jdbc:postgresql://127.0.0.1:5432/semsovet`. */
    val dbUrl: String,
    val dbUser: String,
    val dbPassword: String,
    /** Сервер слушает только сам VPS: снаружи к нему ходит Caddy. */
    val host: String = DEFAULT_HOST,
    /** Свой порт: Планово и Персоналка заняли другие. */
    val port: Int = DEFAULT_PORT,
    /** Ящик для писем; null — письма не отправляются. */
    val smtp: SmtpSettings? = null,
    val minVersions: Map<Platform, AppVersion> = emptyMap(),
    /** Папка файлов семей (шаг 2.2): её служба пишет сама (`ReadWritePaths` в semsovet.service). */
    val filesDir: String = DEFAULT_FILES_DIR,
    /** Место одной семьи на сервере, байт. */
    val familyQuota: Long = FileRules.FAMILY_QUOTA,
    /** Файл ключа Firebase; null — без пушей на Android. */
    val fcmCredentials: String? = null,
    /** Файл ключа APNs (.p8); null — без пушей на iPhone. */
    val apnsKey: String? = null,
    val apnsKeyId: String? = null,
    val apnsTeamId: String? = null,
    val apnsTopic: String = DEFAULT_APNS_TOPIC,
) {
    companion object {
        const val DEFAULT_HOST = "127.0.0.1"
        const val DEFAULT_PORT = 8100
        const val DEFAULT_FILES_DIR = "/var/lib/semsovet/files"
        const val DEFAULT_APNS_TOPIC = "com.akenory.semsovet"

        /** Все ошибки сразу, а не по одной: на сервере каждый запуск — это перезапуск службы. */
        fun fromEnv(env: Map<String, String> = System.getenv()): ServerConfig {
            fun value(name: String) = env[name]?.trim()?.takeIf { it.isNotEmpty() }
            val problems = mutableListOf<String>()
            val required = listOf(DB_URL, DB_USER, DB_PASSWORD).filter { value(it) == null }
            if (required.isNotEmpty()) problems += "не заданы ${required.joinToString(", ")}"
            val dbUrl = value(DB_URL)
            if (dbUrl != null && !dbUrl.startsWith("jdbc:postgresql://")) problems += "$DB_URL должен начинаться с jdbc:postgresql://"
            fun port(name: String): Int? = value(name)?.let { text ->
                text.toIntOrNull()?.takeIf { it in 1..65535 } ?: run {
                    problems += "$name — не номер порта: $text"
                    null
                }
            }
            val port = port(PORT)
            val smtp = value(SMTP_HOST)?.let { host ->
                val smtpPort = port(SMTP_PORT) ?: 465
                val tls = runCatching { SmtpSecurity.parse(value(SMTP_TLS), smtpPort) }.getOrElse {
                    problems += it.message.orEmpty()
                    SmtpSecurity.SSL
                }
                val user = value(SMTP_USER).orEmpty()
                SmtpSettings(
                    host = host,
                    port = smtpPort,
                    security = tls,
                    user = user,
                    password = value(SMTP_PASSWORD).orEmpty(),
                    // Mail.ru принимает письмо только от адреса самого ящика.
                    from = value(MAIL_FROM) ?: if ('@' in user) "Семсовет <$user>" else "Семсовет <no-reply@planovo-app.ru>",
                )
            }
            val minVersions = mapOf(Platform.ANDROID to MIN_ANDROID, Platform.IOS to MIN_IOS).mapNotNull { (platform, name) ->
                val text = value(name) ?: return@mapNotNull null
                val version = AppVersion.parse(text) ?: run {
                    problems += "$name — не версия вида 0.1.42: $text"
                    return@mapNotNull null
                }
                platform to version
            }.toMap()
            val quotaGb = value(FAMILY_QUOTA_GB)?.let { text ->
                text.toIntOrNull()?.takeIf { it in 1..1000 } ?: run {
                    problems += "$FAMILY_QUOTA_GB — не число гигабайт от 1 до 1000: $text"
                    null
                }
            }
            if (problems.isNotEmpty()) throw IllegalArgumentException("Настройки сервера: ${problems.joinToString("; ")}")
            return ServerConfig(
                dbUrl = dbUrl!!,
                dbUser = value(DB_USER)!!,
                dbPassword = value(DB_PASSWORD)!!,
                host = value(HOST) ?: DEFAULT_HOST,
                port = port ?: DEFAULT_PORT,
                smtp = smtp,
                minVersions = minVersions,
                filesDir = value(FILES_DIR) ?: DEFAULT_FILES_DIR,
                familyQuota = quotaGb?.let { it * 1024L * 1024 * 1024 } ?: FileRules.FAMILY_QUOTA,
                fcmCredentials = value(FCM_CREDENTIALS),
                apnsKey = value(APNS_KEY),
                apnsKeyId = value(APNS_KEY_ID),
                apnsTeamId = value(APNS_TEAM_ID),
                apnsTopic = value(APNS_TOPIC) ?: DEFAULT_APNS_TOPIC,
            )
        }

        const val DB_URL = "SEMSOVET_DB_URL"
        const val DB_USER = "SEMSOVET_DB_USER"
        const val DB_PASSWORD = "SEMSOVET_DB_PASSWORD"
        const val HOST = "SEMSOVET_HOST"
        const val PORT = "SEMSOVET_PORT"
        const val SMTP_HOST = "SEMSOVET_SMTP_HOST"
        const val SMTP_PORT = "SEMSOVET_SMTP_PORT"
        const val SMTP_TLS = "SEMSOVET_SMTP_TLS"
        const val SMTP_USER = "SEMSOVET_SMTP_USER"
        const val SMTP_PASSWORD = "SEMSOVET_SMTP_PASSWORD"
        const val MAIL_FROM = "SEMSOVET_MAIL_FROM"
        const val MIN_ANDROID = "SEMSOVET_MIN_ANDROID"
        const val MIN_IOS = "SEMSOVET_MIN_IOS"
        const val FILES_DIR = "SEMSOVET_FILES_DIR"
        const val FAMILY_QUOTA_GB = "SEMSOVET_FAMILY_QUOTA_GB"
        const val FCM_CREDENTIALS = "SEMSOVET_FCM_CREDENTIALS"
        const val APNS_KEY = "SEMSOVET_APNS_KEY"
        const val APNS_KEY_ID = "SEMSOVET_APNS_KEY_ID"
        const val APNS_TEAM_ID = "SEMSOVET_APNS_TEAM_ID"
        const val APNS_TOPIC = "SEMSOVET_APNS_TOPIC"
    }

    /** Без паролей: строка попадает в журнал службы. */
    override fun toString(): String {
        val mail = smtp?.toString() ?: "почта не настроена"
        val min = minVersions.entries.joinToString(", ") { "${it.key.wire} ≥ ${it.value}" }.ifEmpty { "любые версии" }
        val push = "пуши: Android ${if (fcmCredentials != null) "да" else "нет"}, iPhone ${if (apnsKey != null) "да" else "нет"}"
        return "ServerConfig(db=$dbUrl, user=$dbUser, $host:$port, $mail, $min, файлы $filesDir, на семью ${familyQuota / (1024 * 1024 * 1024)} ГБ, $push)"
    }
}

/** Ящик для писем по SMTP. [from] — «Семсовет <адрес ящика>». */
data class SmtpSettings(
    val host: String,
    val port: Int,
    val security: SmtpSecurity,
    val user: String,
    val password: String,
    val from: String,
) {
    /** Без пароля и без адреса ящика целиком: «smtp.mail.ru:465 ssl, bo***@mail.ru». */
    override fun toString(): String {
        val shown = if ('@' in user) user.take(2) + "***@" + user.substringAfter('@') else if (user.isEmpty()) "без входа" else "***"
        return "почта $host:$port ${security.name.lowercase()}, $shown"
    }
}
