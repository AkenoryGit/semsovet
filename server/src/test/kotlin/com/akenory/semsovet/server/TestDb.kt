package com.akenory.semsovet.server

import java.sql.DriverManager

/**
 * Пустая база PostgreSQL для тестов. Адрес — SEMSOVET_TEST_DB_URL (и _USER, _PASSWORD): в Actions его задаёт
 * служба postgres:16 сборки, в облачной сессии — PostgreSQL контейнера (CLAUDE.md → «Сборка»). Перед каждым
 * тестом схема public пересоздаётся — тесты не видят следов друг друга.
 */
object TestDb {
    private fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }

    val config: ServerConfig by lazy {
        val url = env("SEMSOVET_TEST_DB_URL") ?: error(
            "Тестам сервера нужен PostgreSQL 16: задайте SEMSOVET_TEST_DB_URL (jdbc:postgresql://…), SEMSOVET_TEST_DB_USER, SEMSOVET_TEST_DB_PASSWORD",
        )
        ServerConfig(
            dbUrl = url,
            dbUser = env("SEMSOVET_TEST_DB_USER") ?: "semsovet_test",
            dbPassword = env("SEMSOVET_TEST_DB_PASSWORD") ?: "",
        )
    }

    fun fresh(): ServerConfig {
        DriverManager.getConnection(config.dbUrl, config.dbUser, config.dbPassword).use { connection ->
            connection.createStatement().use {
                it.execute("DROP SCHEMA IF EXISTS public CASCADE")
                it.execute("CREATE SCHEMA public")
            }
        }
        return config
    }
}
