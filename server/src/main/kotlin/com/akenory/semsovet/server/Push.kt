package com.akenory.semsovet.server

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.core.wire.WireJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.slf4j.LoggerFactory
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

// Тихие пуши «в семье есть новое» (шаг 1.9б, architecture.md п. 3.4) — по образцу Планово (шаги 11.2 и 12.4 там):
// свёрнутое приложение на мгновение просыпается и забирает изменения. Содержимого в пуше нет — только «sync».

/** Чем закончилась отправка пуша. */
enum class PushResult {
    SENT,

    /** Токен больше не действует (приложение удалили, токен сменился) — забыть его. */
    GONE,

    /** Не вышло сейчас (нет связи с Google, предел) — следующее изменение семьи пришлёт новый пуш. */
    FAILED,
}

/** Отправка тихого пуша на телефон по его токену (Android — FCM, iPhone — APNs). */
interface Pusher {
    val enabled: Boolean get() = true

    suspend fun send(token: String, data: Map<String, String>): PushResult
}

/** Пуши не настроены (нет ключа Firebase или APNs): телефоны узнают о новом при открытии и по WebSocket. */
object NoPusher : Pusher {
    override val enabled = false

    override suspend fun send(token: String, data: Map<String, String>) = PushResult.FAILED
}

/**
 * Пуши из настроек: Android — FCM (ключ сервисного аккаунта Firebase), iPhone — APNs (ключ .p8, его номер и номер
 * команды). Нет ключа или он негодный — эта платформа без пушей, а сервер всё равно работает.
 */
fun ServerConfig.pushers(): Map<Platform, Pusher> {
    val log = LoggerFactory.getLogger("semsovet.push")
    val android = fcmCredentials?.let { path ->
        try {
            FcmPusher(ServiceAccount.parse(File(path).readText()))
        } catch (e: Exception) {
            log.error("Ключ Firebase ($path) не прочитан — пушей на Android не будет: ${e.message}")
            null
        }
    }
    val ios = apnsKey?.let { path ->
        val keyId = apnsKeyId ?: return@let null.also { log.error("Нет номера ключа APNs — пушей на iPhone не будет") }
        val teamId = apnsTeamId ?: return@let null.also { log.error("Нет номера команды Apple — пушей на iPhone не будет") }
        try {
            ApnsPusher(ApnsKey.parse(File(path).readText(), keyId, teamId), apnsTopic)
        } catch (e: Exception) {
            log.error("Ключ APNs ($path) не прочитан — пушей на iPhone не будет: ${e.message}")
            null
        }
    }
    return buildMap {
        android?.let { put(Platform.ANDROID, it) }
        ios?.let { put(Platform.IOS, it) }
    }
}

/**
 * Сервисный аккаунт Google (JSON-ключ из консоли Firebase): проект, адрес аккаунта и закрытый ключ RSA,
 * которым подписывается запрос токена доступа.
 */
class ServiceAccount(
    val projectId: String,
    val clientEmail: String,
    val privateKey: PrivateKey,
    val keyId: String?,
    val tokenUri: String,
) {
    companion object {
        fun parse(json: String): ServiceAccount {
            val o = WireJson.parseToJsonElement(json).jsonObject
            fun field(name: String) = o[name]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("в ключе нет поля $name")
            val pem = field("private_key")
            val der = Base64.getMimeDecoder().decode(
                pem.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "").trim(),
            )
            return ServiceAccount(
                projectId = field("project_id"),
                clientEmail = field("client_email"),
                privateKey = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(der)),
                keyId = o["private_key_id"]?.jsonPrimitive?.contentOrNull,
                tokenUri = o["token_uri"]?.jsonPrimitive?.contentOrNull ?: "https://oauth2.googleapis.com/token",
            )
        }
    }
}

/**
 * Пуши через Firebase Cloud Messaging, HTTP v1 API — без библиотек Google: токен доступа OAuth 2.0
 * получаем сами (JWT RS256, подписанный ключом сервисного аккаунта, → [ServiceAccount.tokenUri]),
 * держим до истечения, пуш — `POST /v1/projects/{проект}/messages:send`.
 *
 * Сообщение — только данные (`data`), без уведомления: приложение решает само, что показать. Приоритет
 * обычный (по умолчанию для данных): телефон в глубоком сне получит его в ближайшее «окно», а открытое
 * приложение догоняет сразу. `collapse_key` — из нескольких ждущих доставки пушей придёт последний.
 */
class FcmPusher(
    private val account: ServiceAccount,
    private val fcmUrl: String = "https://fcm.googleapis.com",
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
    private val now: () -> Instant = Instant::now,
) : Pusher {
    private val log = LoggerFactory.getLogger("semsovet.push")
    private val lock = Mutex()

    @Volatile
    private var access: Pair<String, Instant>? = null

    override suspend fun send(token: String, data: Map<String, String>): PushResult {
        val body = buildJsonObject {
            putJsonObject("message") {
                put("token", token)
                putJsonObject("data") { data.forEach { (k, v) -> put(k, v) } }
                putJsonObject("android") {
                    put("collapse_key", "sync")
                    put("ttl", "86400s")
                }
            }
        }.toString()
        for (attempt in 0..1) {
            val bearer = try {
                accessToken(refresh = attempt > 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("Токен доступа Google не получен: ${e.message}")
                return PushResult.FAILED
            }
            val request = HttpRequest.newBuilder(URI.create("${fcmUrl.trimEnd('/')}/v1/projects/${account.projectId}/messages:send"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build()
            val response = try {
                withContext(Dispatchers.IO) { http.send(request, HttpResponse.BodyHandlers.ofString()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("FCM недоступен: ${e.message}")
                return PushResult.FAILED
            }
            val status = response.statusCode()
            val text = response.body().orEmpty()
            when {
                status in 200..299 -> return PushResult.SENT
                // Токен доступа отозван или истёк раньше срока — взять новый и попробовать ещё раз.
                status == 401 && attempt == 0 -> continue
                // Токен телефона не действует. Только по коду ошибки FCM: «404» бывает и от неверного адреса —
                // тогда забыли бы все токены.
                "UNREGISTERED" in text || "SENDER_ID_MISMATCH" in text -> return PushResult.GONE
                status == 400 && "registration token" in text -> return PushResult.GONE
                else -> {
                    // В ответе Google — код и текст ошибки, токена телефона там нет.
                    log.warn("FCM ответил $status: ${text.take(300)}")
                    return PushResult.FAILED
                }
            }
        }
        return PushResult.FAILED
    }

    /** Токен доступа OAuth 2.0 (живёт час); берём новый за 5 минут до истечения или по [refresh]. */
    private suspend fun accessToken(refresh: Boolean): String = lock.withLock {
        val cached = access
        if (!refresh && cached != null && now().isBefore(cached.second.minusSeconds(300))) return@withLock cached.first
        val form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", Charsets.UTF_8) +
            "&assertion=" + assertion()
        val request = HttpRequest.newBuilder(URI.create(account.tokenUri))
            .timeout(Duration.ofSeconds(20))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build()
        val response = withContext(Dispatchers.IO) { http.send(request, HttpResponse.BodyHandlers.ofString()) }
        check(response.statusCode() in 200..299) { "Google ответил ${response.statusCode()}: ${response.body().take(300)}" }
        val o = WireJson.parseToJsonElement(response.body()).jsonObject
        val token = o["access_token"]?.jsonPrimitive?.contentOrNull ?: error("в ответе нет access_token")
        val seconds = o["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600
        access = token to now().plusSeconds(seconds)
        token
    }

    /** Подписанный ключом сервисного аккаунта JWT: «дайте токен на отправку пушей». */
    internal fun assertion(): String {
        val iat = now().epochSecond
        val header = buildJsonObject {
            put("alg", "RS256")
            put("typ", "JWT")
            account.keyId?.let { put("kid", it) }
        }
        val claims = buildJsonObject {
            put("iss", account.clientEmail)
            put("scope", SCOPE)
            put("aud", account.tokenUri)
            put("iat", iat)
            put("exp", iat + 3600)
        }
        val unsigned = Jwt.base64(header.toString().toByteArray()) + "." + Jwt.base64(claims.toString().toByteArray())
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(account.privateKey)
            update(unsigned.toByteArray())
            sign()
        }
        return unsigned + "." + Jwt.base64(signature)
    }

    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/firebase.messaging"
    }
}

/** Ключ APNs из Apple Developer: файл .p8 (закрытый ключ EC P-256 в PEM), его номер [keyId] и номер команды [teamId]. */
class ApnsKey(val keyId: String, val teamId: String, val privateKey: PrivateKey) {
    companion object {
        fun parse(pem: String, keyId: String, teamId: String): ApnsKey {
            val der = Base64.getMimeDecoder().decode(
                pem.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "").trim(),
            )
            return ApnsKey(keyId.trim(), teamId.trim(), KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(der)))
        }
    }
}

/**
 * Тихие пуши на iPhone напрямую через APNs (шаг 12.4) — без Firebase на iPhone: HTTP/2 к Apple, вход — JWT ES256,
 * подписанный ключом [key] (Apple просит обновлять его не чаще раза в 20 минут и не реже раза в час — держим 40 минут).
 *
 * Пуш — фоновый (`content-available`, приоритет 5), без текста: приложение просыпается и забирает изменения;
 * в нём только номер последнего изменения семьи. `apns-collapse-id` — из нескольких ждущих доставки придёт последний.
 * Сначала — боевой APNs (TestFlight, App Store); токен сборки из Xcode боевой не знает — тогда «песочница».
 */
class ApnsPusher(
    private val key: ApnsKey,
    /** Идентификатор приложения (bundle id). */
    private val topic: String,
    private val production: String = "https://api.push.apple.com",
    private val sandbox: String = "https://api.sandbox.push.apple.com",
    private val http: HttpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_2).connectTimeout(Duration.ofSeconds(10)).build(),
    private val now: () -> Instant = Instant::now,
) : Pusher {
    private val log = LoggerFactory.getLogger("semsovet.push")

    @Volatile
    private var jwt: Pair<String, Instant>? = null

    override suspend fun send(token: String, data: Map<String, String>): PushResult {
        val body = buildJsonObject {
            putJsonObject("aps") { put("content-available", 1) }
            data.forEach { (k, v) -> put(k, v) }
        }.toString()
        for (host in listOf(production, sandbox)) {
            when (val result = post(host, token, body)) {
                // Токен не этого APNs (сборка из Xcode — «песочница») — пробуем другой.
                Reply.BAD_TOKEN -> continue
                else -> return result.push
            }
        }
        return PushResult.GONE
    }

    private enum class Reply(val push: PushResult) { SENT(PushResult.SENT), GONE(PushResult.GONE), FAILED(PushResult.FAILED), BAD_TOKEN(PushResult.GONE) }

    private suspend fun post(host: String, token: String, body: String): Reply {
        for (attempt in 0..1) {
            val request = HttpRequest.newBuilder(URI.create("${host.trimEnd('/')}/3/device/$token"))
                .timeout(Duration.ofSeconds(20))
                .header("authorization", "bearer ${providerToken(refresh = attempt > 0)}")
                .header("apns-topic", topic)
                .header("apns-push-type", "background")
                .header("apns-priority", "5")
                .header("apns-expiration", (now().epochSecond + 86_400).toString())
                .header("apns-collapse-id", "sync")
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build()
            val response = try {
                withContext(Dispatchers.IO) { http.send(request, HttpResponse.BodyHandlers.ofString()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("APNs недоступен: ${e.message}")
                return Reply.FAILED
            }
            val status = response.statusCode()
            val reason = runCatching {
                WireJson.parseToJsonElement(response.body()).jsonObject["reason"]?.jsonPrimitive?.contentOrNull
            }.getOrNull().orEmpty()
            when {
                status in 200..299 -> return Reply.SENT
                // Ключ входа устарел или отозван раньше срока — новый и ещё раз.
                status == 403 && (reason == "ExpiredProviderToken" || reason == "InvalidProviderToken") && attempt == 0 -> continue
                status == 410 || reason == "Unregistered" -> return Reply.GONE
                status == 400 && reason == "BadDeviceToken" -> return Reply.BAD_TOKEN
                // Токен другого приложения — забыть.
                status == 400 && reason == "DeviceTokenNotForTopic" -> return Reply.GONE
                else -> {
                    // В ответе Apple — только причина, токена телефона там нет.
                    log.warn("APNs ответил $status $reason")
                    return Reply.FAILED
                }
            }
        }
        return Reply.FAILED
    }

    /** JWT для APNs: ES256, `kid` — номер ключа, `iss` — команда; новый — через 40 минут или по [refresh]. */
    internal fun providerToken(refresh: Boolean = false): String {
        val cached = jwt
        if (!refresh && cached != null && now().isBefore(cached.second.plusSeconds(TOKEN_SECONDS))) return cached.first
        val iat = now()
        val header = buildJsonObject {
            put("alg", "ES256")
            put("kid", key.keyId)
        }
        val claims = buildJsonObject {
            put("iss", key.teamId)
            put("iat", iat.epochSecond)
        }
        val unsigned = Jwt.base64(header.toString().toByteArray()) + "." + Jwt.base64(claims.toString().toByteArray())
        // Подпись JWT — 64 байта R‖S (P1363), а не DER.
        val signature = Signature.getInstance("SHA256withECDSAinP1363Format").run {
            initSign(key.privateKey)
            update(unsigned.toByteArray())
            sign()
        }
        val token = unsigned + "." + Jwt.base64(signature)
        jwt = token to iat
        return token
    }

    companion object {
        const val TOKEN_SECONDS = 40L * 60
    }
}

/** JWT: части — base64url без «=». */
object Jwt {
    fun unbase64(text: String): ByteArray = Base64.getUrlDecoder().decode(text.trimEnd('='))

    fun base64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun json(part: String): JsonObject = WireJson.parseToJsonElement(String(unbase64(part), Charsets.UTF_8)).jsonObject
}

/**
 * Очередь пушей по семьям: после «есть новое» ([Live.Event]) — тихий пуш на телефоны семьи с токеном, но не чаще
 * раза в [interval] на семью; события за это время уходят одним пушем. Кого будить — то же правило, что у открытых
 * приложений ([Live.wakes]): не телефон, приславший правку, и не человек, которому видны только `gift:<он сам>` —
 * тайна подарков.
 */
class PushQueue(
    private val database: Database,
    private val pushers: Map<Platform, Pusher>,
    private val scope: CoroutineScope,
    private val interval: Long = INTERVAL_MS,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val log = LoggerFactory.getLogger("semsovet.push")

    private class State {
        var lastSent = Long.MIN_VALUE / 2
        val events = mutableListOf<Live.Event>()
        var job: Job? = null
    }

    private val families = ConcurrentHashMap<String, State>()

    val enabled get() = pushers.values.any { it.enabled }

    /** В семье есть новое: пуш — сразу или в конце 30 секунд после прошлого. */
    fun changed(event: Live.Event) {
        if (!enabled) return
        val state = families.computeIfAbsent(event.family) { State() }
        synchronized(state) {
            state.events += event
            if (state.job != null) return
            val wait = (state.lastSent + interval - now()).coerceAtLeast(0)
            state.job = scope.launch {
                delay(wait)
                flush(event.family, state)
            }
        }
    }

    private suspend fun flush(family: String, state: State) {
        val events = synchronized(state) {
            state.lastSent = now()
            state.job = null
            state.events.toList().also { state.events.clear() }
        }
        try {
            val targets = database.tx { c ->
                c.query(
                    """
                    SELECT d.id, d.person_id, d.platform, d.push_token FROM device d JOIN person p ON p.id = d.person_id
                    WHERE p.family_id = ? AND p.left_at IS NULL AND d.push_token IS NOT NULL
                    ORDER BY d.id
                    """.trimIndent(),
                    family,
                ) { Target(it.getLong(1), it.getString(2), it.getString(3), it.getString(4)) }
            }
            val data = mapOf("type" to "sync")
            for (target in targets) {
                if (events.none { Live.wakes(it, target.device, target.person) }) continue
                val platform = Platform.entries.firstOrNull { it.wire == target.platform } ?: continue
                val pusher = pushers[platform]?.takeIf { it.enabled } ?: continue
                if (pusher.send(target.token, data) == PushResult.GONE) {
                    database.tx { it.update("UPDATE device SET push_token = NULL WHERE id = ? AND push_token = ?", target.device, target.token) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error("Пуши семье не отправлены", e)
        }
    }

    private class Target(val device: Long, val person: String, val platform: String, val token: String)

    companion object {
        const val INTERVAL_MS = 30_000L
    }
}
