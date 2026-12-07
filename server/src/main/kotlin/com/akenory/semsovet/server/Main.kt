package com.akenory.semsovet.server

import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.autohead.AutoHeadResponse
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.routing.routing
import kotlin.system.exitProcess
import org.slf4j.LoggerFactory

/** Версия сборки (0.1.N) — из манифеста файла сервера; при запуске из Gradle — «разработка». */
val serverVersion: String = Database::class.java.`package`?.implementationVersion ?: "разработка"

/** Всё приложение сервера: подключается и в службе, и в тестах (`testApplication`). */
fun Application.semsovet(database: Database, version: String = serverVersion) {
    install(CallLogging) {
        // В журнал службы — только код ответа, метод и путь: без тел запросов и данных семьи.
        format { call -> "${call.response.status()}: ${call.request.local.method.value} ${call.request.local.uri.substringBefore('?')}" }
    }
    // HEAD — тот же ответ, что GET, без тела: UptimeRobot проверяет /health запросом HEAD (без этого — 405).
    install(AutoHeadResponse)
    monitor.subscribe(ApplicationStopped) { database.close() }
    routing {
        health(version, database)
    }
}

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
    embeddedServer(Netty, port = config.port, host = config.host) {
        semsovet(database)
    }.start(wait = true)
}
