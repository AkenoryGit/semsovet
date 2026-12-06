package com.akenory.semsovet.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Настройки из окружения службы: свой порт 8100, только локальный адрес, все ошибки сразу. */
class ServerConfigTest {
    private val base = mapOf(
        ServerConfig.DB_URL to "jdbc:postgresql://127.0.0.1:5432/semsovet",
        ServerConfig.DB_USER to "semsovet",
        ServerConfig.DB_PASSWORD to "секрет",
    )

    @Test
    fun defaultsAreOwnPortOnLocalhost() {
        val config = ServerConfig.fromEnv(base)
        assertEquals(8100, config.port)
        assertEquals("127.0.0.1", config.host)
    }

    @Test
    fun portCanBeChanged() {
        assertEquals(8101, ServerConfig.fromEnv(base + (ServerConfig.PORT to "8101")).port)
    }

    @Test
    fun allProblemsAreReportedAtOnce() {
        val error = assertFailsWith<IllegalArgumentException> {
            ServerConfig.fromEnv(mapOf(ServerConfig.DB_URL to "mysql://x", ServerConfig.PORT to "99999"))
        }
        val text = error.message!!
        assertTrue(ServerConfig.DB_USER in text && ServerConfig.DB_PASSWORD in text, text)
        assertTrue("jdbc:postgresql" in text, text)
        assertTrue("99999" in text, text)
    }

    @Test
    fun passwordNeverGoesToLog() {
        assertFalse("секрет" in ServerConfig.fromEnv(base).toString())
    }
}
