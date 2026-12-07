package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.Platform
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

    @Test
    fun oldestAppVersionPerPlatform() {
        assertEquals(emptyMap(), ServerConfig.fromEnv(base).minVersions)
        val config = ServerConfig.fromEnv(base + (ServerConfig.MIN_ANDROID to "0.1.50"))
        assertEquals(mapOf(Platform.ANDROID to AppVersion(0, 1, 50)), config.minVersions)
        assertTrue("android ≥ 0.1.50" in config.toString(), config.toString())
    }

    @Test
    fun badMailAndVersionSettingsAreReported() {
        val error = assertFailsWith<IllegalArgumentException> {
            ServerConfig.fromEnv(
                base + mapOf(
                    ServerConfig.SMTP_HOST to "smtp.mail.ru",
                    ServerConfig.SMTP_PORT to "порт",
                    ServerConfig.SMTP_TLS to "да",
                    ServerConfig.MIN_IOS to "новая",
                ),
            )
        }
        val text = error.message!!
        assertTrue(ServerConfig.SMTP_PORT in text, text)
        assertTrue(ServerConfig.SMTP_TLS in text && "«да»" in text, text)
        assertTrue(ServerConfig.MIN_IOS in text, text)
    }
}
