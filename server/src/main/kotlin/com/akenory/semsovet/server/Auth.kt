package com.akenory.semsovet.server

import com.akenory.semsovet.core.account.LoginCodes
import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.DeviceInfo
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.Platform
import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.Connection
import java.time.OffsetDateTime
import java.util.Base64

/** Итог проверки кода из письма. */
sealed interface CodeCheck {
    data object Ok : CodeCheck

    data class Wrong(val attemptsLeft: Int) : CodeCheck

    data object Expired : CodeCheck
}

/**
 * Коды входа на почту (01-family п. 1.1, как в Планово): 6 цифр, 10 минут, 5 попыток; в базе — только SHA-256.
 * Пределы берегут общий ящик Планово и защищают от перебора: на адрес — не чаще раза в минуту и не больше
 * 5 в час, с одного IP — 20 в час, всего — 200 в сутки. Всё здесь — внутри транзакции вызывающего.
 */
class Logins(private val random: SecureRandom = SecureRandom()) {
    /**
     * Проверить пределы и сохранить новый код для [email]; ответ — код для письма. Прежний код этого адреса
     * перестаёт действовать. Превышен предел — [ApiException] 429 с «через сколько секунд можно».
     */
    fun prepare(c: Connection, email: String, ip: String?): String {
        // Одновременные запросы на один адрес — по очереди, иначе оба пройдут проверку «раз в минуту».
        c.queryOne("SELECT pg_advisory_xact_lock(hashtext(?))", "login:$email") { }
        c.update("DELETE FROM login_send WHERE sent_at < now() - interval '1 day'")
        c.update("DELETE FROM login_code WHERE expires_at < now() - interval '1 day'")
        val (count, since, freeIn) = c.queryOne(
            """
            SELECT count(*), COALESCE(FLOOR(EXTRACT(EPOCH FROM now() - max(sent_at)))::int, 1000000),
                   COALESCE(CEIL(EXTRACT(EPOCH FROM min(sent_at) + interval '1 hour' - now()))::int, 0)
            FROM login_send WHERE email = ? AND sent_at > now() - interval '1 hour'
            """.trimIndent(),
            email,
        ) { Triple(it.getInt(1), it.getInt(2), it.getInt(3)) }!!
        if (since < RESEND_SECONDS) throw Errors.tooMany(RESEND_SECONDS - since)
        if (count >= PER_EMAIL_HOUR) throw Errors.tooMany(freeIn)
        if (ip != null) {
            val (ipCount, ipFreeIn) = c.queryOne(
                "SELECT count(*), COALESCE(CEIL(EXTRACT(EPOCH FROM min(sent_at) + interval '1 hour' - now()))::int, 0) FROM login_send WHERE ip = ? AND sent_at > now() - interval '1 hour'",
                ip,
            ) { it.getInt(1) to it.getInt(2) }!!
            if (ipCount >= PER_IP_HOUR) throw Errors.tooMany(ipFreeIn)
        }
        val day = c.queryOne("SELECT count(*) FROM login_send WHERE sent_at > now() - interval '1 day'") { it.getInt(1) }!!
        if (day >= PER_DAY) throw Errors.tooMany(3600)
        val code = random.nextInt(1_000_000).toString().padStart(LoginCodes.LENGTH, '0')
        c.update(
            """
            INSERT INTO login_code (email, code_hash, expires_at) VALUES (?, ?, now() + make_interval(mins => ?))
            ON CONFLICT (email) DO UPDATE SET code_hash = EXCLUDED.code_hash, expires_at = EXCLUDED.expires_at, attempts = 0
            """.trimIndent(),
            email, hash(email, code), LoginCodes.VALID_MINUTES,
        )
        c.update("INSERT INTO login_send (email, ip) VALUES (?, ?)", email, ip)
        return code
    }

    /** Письмо не ушло — код и отметка об отправке не нужны (иначе человек упрётся в «раз в минуту»). */
    fun cancel(c: Connection, email: String) {
        c.update("DELETE FROM login_code WHERE email = ?", email)
        c.update(
            "DELETE FROM login_send WHERE ctid = (SELECT ctid FROM login_send WHERE email = ? ORDER BY sent_at DESC LIMIT 1)",
            email,
        )
    }

    /**
     * Проверить код. Неверный — попытка засчитывается: вызывающий не бросает ошибку внутри транзакции, иначе
     * откат вернул бы попытку и перебор не упирался бы в предел. Верный код одноразовый — стирается.
     */
    fun check(c: Connection, email: String, code: String): CodeCheck {
        val row = c.queryOne(
            "SELECT code_hash, expires_at > now(), attempts FROM login_code WHERE email = ? FOR UPDATE",
            email,
        ) { Triple(it.getBytes(1), it.getBoolean(2), it.getInt(3)) } ?: return CodeCheck.Expired
        val (stored, alive, attempts) = row
        if (!alive || attempts >= LoginCodes.MAX_ATTEMPTS) {
            c.update("DELETE FROM login_code WHERE email = ?", email)
            return CodeCheck.Expired
        }
        val clean = code.trim()
        if (!LoginCodes.isComplete(clean) || !MessageDigest.isEqual(stored, hash(email, clean))) {
            val used = attempts + 1
            if (used >= LoginCodes.MAX_ATTEMPTS) {
                c.update("DELETE FROM login_code WHERE email = ?", email)
                return CodeCheck.Expired
            }
            c.update("UPDATE login_code SET attempts = ? WHERE email = ?", used, email)
            return CodeCheck.Wrong(LoginCodes.MAX_ATTEMPTS - used)
        }
        c.update("DELETE FROM login_code WHERE email = ?", email)
        return CodeCheck.Ok
    }

    private fun hash(email: String, code: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest("$email:$code".toByteArray(Charsets.UTF_8))

    companion object {
        const val RESEND_SECONDS = 60
        const val PER_EMAIL_HOUR = 5
        const val PER_IP_HOUR = 20
        const val PER_DAY = 200
    }
}

/**
 * Токен входа телефона: 32 случайных байта с приставкой. В базе — только SHA-256 токена: по копии базы не войти
 * (architecture.md п. 6). Телефон хранит токен в Android Keystore или Связке ключей iPhone (шаг 1.7а).
 */
object Tokens {
    private val random = SecureRandom()
    private const val PREFIX = "ss1_"

    fun new(): String {
        val bytes = ByteArray(32).also(random::nextBytes)
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun hash(token: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))

    fun looksValid(token: String): Boolean = token.startsWith(PREFIX) && token.length in 40..60
}

/** Вошедший телефон: какой ([deviceId]) и чей ([personId]). */
data class DeviceSession(val deviceId: Long, val personId: String, val platform: Platform)

/**
 * Люди и их телефоны: вход, кто спрашивает по токену, «Мои телефоны», выход. Токены не устаревают — потерянный
 * телефон выводят из «Мои телефоны» (01-family п. 1.1). Всё здесь — внутри транзакции вызывающего.
 */
class Accounts {
    /**
     * Вход по почте: найти человека с этим адресом или завести нового, выдать телефону токен. Каждый вход —
     * новый телефон в «Мои телефоны» со своим токеном.
     */
    fun signIn(c: Connection, email: String, client: ClientInfo, deviceName: String): LoginResponse {
        // Два входа нового человека разом не заводят двух людей: второй найдёт первого.
        c.update("INSERT INTO person (id, email) VALUES (?, ?) ON CONFLICT (email) DO NOTHING", Ids.newId(), email)
        val person = c.queryOne("SELECT id FROM person WHERE email = ?", email) { it.getString(1) }!!
        return newDevice(c, person, client, deviceName)
    }

    /** Новый телефон человека [personId] со своим токеном: вход по почте, по QR-коду или по приглашению ребёнка. */
    fun newDevice(c: Connection, personId: String, client: ClientInfo, deviceName: String): LoginResponse {
        val token = Tokens.new()
        c.update(
            "INSERT INTO device (person_id, token_hash, platform, name, app_version) VALUES (?, ?, ?, ?, ?)",
            personId, Tokens.hash(token), client.platform.wire, cleanDeviceName(deviceName, client.platform), client.version.toString(),
        )
        return LoginResponse(token, account(c, personId) ?: throw Errors.unauthorized())
    }

    /**
     * Кто вошёл по этому токену; не действует — null. «На связи» и версия приложения обновляются не чаще раза
     * в час (и сразу, если приложение обновилось), чтобы не писать в базу на каждый запрос.
     */
    fun session(c: Connection, token: String, client: ClientInfo): DeviceSession? {
        if (!Tokens.looksValid(token)) return null
        val (session, fresh) = c.queryOne(
            "SELECT id, person_id, platform, last_seen_at > now() - interval '1 hour' AND app_version = ? FROM device WHERE token_hash = ?",
            client.version.toString(), Tokens.hash(token),
        ) { rs ->
            DeviceSession(rs.getLong(1), rs.getString(2), Platform.of(rs.getString(3)) ?: client.platform) to rs.getBoolean(4)
        } ?: return null
        if (!fresh) c.update("UPDATE device SET last_seen_at = now(), app_version = ? WHERE id = ?", client.version.toString(), session.deviceId)
        return session
    }

    fun account(c: Connection, personId: String): Account? =
        c.queryOne("SELECT id, email, name, delete_at FROM person WHERE id = ?", personId) {
            Account(it.getString(1), it.getString(2), it.getString(3), it.getObject(4, OffsetDateTime::class.java)?.millis())
        }

    /** «Мои телефоны»: этот — первым, остальные — кто недавно был на связи. */
    fun devices(c: Connection, personId: String, current: Long): List<DeviceInfo> =
        c.query(
            "SELECT id, name, platform, created_at, last_seen_at FROM device WHERE person_id = ? ORDER BY id = ? DESC, last_seen_at DESC, id DESC",
            personId, current,
        ) { rs ->
            DeviceInfo(
                id = rs.getLong(1),
                name = rs.getString(2),
                platform = Platform.of(rs.getString(3)) ?: Platform.ANDROID,
                signedInAt = rs.getObject(4, OffsetDateTime::class.java).millis(),
                lastSeenAt = rs.getObject(5, OffsetDateTime::class.java).millis(),
                current = rs.getLong(1) == current,
            )
        }

    /** Выйти на телефоне [deviceId] человека [personId]: его токен больше не действует. Чужой телефон — false. */
    fun signOut(c: Connection, personId: String, deviceId: Long): Boolean =
        c.update("DELETE FROM device WHERE id = ? AND person_id = ?", deviceId, personId) > 0

    /**
     * Токен тихих пушей телефона [deviceId] (шаг 1.9б); `null` — не будить. Тот же токен у другого телефона —
     * забыть: так бывает после переустановки, а будить надо только нынешний вход.
     */
    fun setPushToken(c: Connection, deviceId: Long, token: String?) {
        if (token != null) c.update("UPDATE device SET push_token = NULL WHERE push_token = ? AND id <> ?", token, deviceId)
        c.update("UPDATE device SET push_token = ? WHERE id = ?", token, deviceId)
    }

    companion object {
        const val DEVICE_NAME_MAX = 60

        /** Имя телефона из приложения: одна строка, без управляющих знаков, не длиннее 60; пустое — по платформе. */
        fun cleanDeviceName(name: String, platform: Platform): String {
            val clean = name.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().replace(Regex("\\s+"), " ").take(DEVICE_NAME_MAX).trim()
            return clean.ifEmpty { if (platform == Platform.IOS) "iPhone" else "Android" }
        }
    }
}

/** Время из базы — миллисекунды от 1970 года (UTC), как в JSON обмена. */
fun OffsetDateTime.millis(): Long = toInstant().toEpochMilli()
