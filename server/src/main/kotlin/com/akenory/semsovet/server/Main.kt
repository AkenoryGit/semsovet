package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.core.wire.WireJson
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.autohead.AutoHeadResponse
import io.ktor.server.plugins.bodylimit.RequestBodyLimit
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import kotlin.system.exitProcess
import org.slf4j.LoggerFactory

/** Версия сборки (0.1.N) — из манифеста файла сервера; при запуске из Gradle — «разработка». */
val serverVersion: String = Database::class.java.`package`?.implementationVersion ?: "разработка"

/**
 * Всё, что нужно обработчикам: база, почта, пределы версий приложения и хранилища входа.
 * В тестах почта подменяется.
 */
class Services(
    val database: Database,
    val mailer: Mailer = NoMailer,
    val minVersions: Map<Platform, AppVersion> = emptyMap(),
) {
    val logins = Logins()
    val accounts = Accounts()
}

/** Всё приложение сервера: подключается и в службе, и в тестах (`testApplication`). */
fun Application.semsovet(services: Services, version: String = serverVersion) {
    install(CallLogging) {
        // В журнал службы — только код ответа, метод и путь: без тел запросов, почты и данных семьи.
        format { call -> "${call.response.status()}: ${call.request.local.method.value} ${call.request.local.uri.substringBefore('?')}" }
    }
    // HEAD — тот же ответ, что GET, без тела: UptimeRobot проверяет /health запросом HEAD (без этого — 405).
    install(AutoHeadResponse)
    install(ContentNegotiation) { json(WireJson) }
    // Запросы входа — несколько строк JSON; больше — ошибка, а не память службы. Обмену (шаг 1.9) — свой предел.
    install(RequestBodyLimit) { bodyLimit { MAX_BODY_BYTES } }
    installErrors()
    monitor.subscribe(ApplicationStopped) { services.database.close() }
    routing {
        health(version, services.database)
        auth(services)
    }
}

/** То же без почты и пределов версий — для тестов, которым вход не нужен. */
fun Application.semsovet(database: Database, version: String = serverVersion) = semsovet(Services(database), version)

/** Самый большой запрос к серверу, байт. */
const val MAX_BODY_BYTES = 64L * 1024

/**
 * Запуск службы `semsovet.service`: настройки из окружения, миграции, затем порт.
 * Ошибка настроек или базы — выход с кодом 1: systemd перезапустит службу, а выкладка увидит,
 * что /health не отвечает, и откатит версию (шаг 1.6).
 */
fun main() {
    val log = LoggerFactory.getLogger("semsovet")
    val config = try {
        ServerConfig.fromEnv()
    } catch (e: IllegalArgumentException) {
        log.error(e.message)
        exitProcess(1)
    }
    log.info("Сервер «Семсовета» $serverVersion: $config")
    val database = try {
        Database.connect(config)
    } catch (e: Exception) {
        log.error("База не открылась: ${e.message}", e)
        exitProcess(1)
    }
    log.info("Схема базы — версия ${database.schemaVersion}")
    val services = Services(database, config.mailer(), config.minVersions)
    embeddedServer(Netty, port = config.port, host = config.host) {
        semsovet(services)
    }.start(wait = true)
}
