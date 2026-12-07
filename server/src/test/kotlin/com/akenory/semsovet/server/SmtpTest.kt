package com.akenory.semsovet.server

import kotlinx.coroutines.runBlocking
import java.net.ServerSocket
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Письма через почтовый ящик (SMTP): разговор с сервером, само письмо с кодом входа, ошибки, выбор почты
 * по настройкам. Клиент — из Планово и Персоналки, там же TLS (465 и STARTTLS) проверен на поддельном сервере
 * с самоподписанным сертификатом; здесь — без шифрования.
 */
class SmtpTest {
    /** Поддельный SMTP без TLS: запоминает команды и письмо; [reject] — что ответить на команду с этим началом. */
    private class FakeSmtp(private val password: String = "пароль-приложения", private val reject: Pair<String, String>? = null) : AutoCloseable {
        private val server = ServerSocket(0)
        val port get() = server.localPort
        val commands = mutableListOf<String>()
        var message = ""

        init {
            thread(isDaemon = true) {
                runCatching {
                    server.accept().use { s ->
                        val input = s.getInputStream().bufferedReader(Charsets.UTF_8)
                        val output = s.getOutputStream()
                        fun say(line: String) = output.write("$line\r\n".toByteArray()).also { output.flush() }
                        say("220 fake")
                        while (true) {
                            val line = input.readLine() ?: break
                            commands += line
                            val r = reject
                            when {
                                r != null && line.startsWith(r.first) -> say(r.second)
                                line.startsWith("EHLO") -> { say("250-fake"); say("250-SIZE 1000000"); say("250 AUTH LOGIN PLAIN") }
                                line.startsWith("AUTH PLAIN ") -> {
                                    val (_, _, p) = String(Base64.getDecoder().decode(line.removePrefix("AUTH PLAIN ")), Charsets.UTF_8).split('\u0000')
                                    say(if (p == password) "235 ok" else "535 5.7.8 Authentication failed")
                                }
                                line == "DATA" -> {
                                    say("354 go")
                                    val text = StringBuilder()
                                    while (true) {
                                        val l = input.readLine() ?: break
                                        if (l == ".") break
                                        text.append(l).append("\n")
                                    }
                                    message = text.toString()
                                    say("250 queued")
                                }
                                line == "QUIT" -> { say("221 bye"); break }
                                else -> say("250 ok")
                            }
                        }
                    }
                }
            }
        }

        override fun close() = server.close()
    }

    private val time = ZonedDateTime.of(2026, 10, 14, 13, 30, 0, 0, ZoneOffset.UTC)

    private fun mailer(fake: FakeSmtp, password: String = "пароль-приложения") = SmtpMailer(
        SmtpClient("127.0.0.1", fake.port, SmtpSecurity.NONE, "box@mail.ru", password),
        "Семсовет <box@mail.ru>",
        now = { time },
    )

    /** Слова `=?UTF-8?B?…?=` обратно в текст. */
    private fun decode(header: String) = Regex("=\\?UTF-8\\?B\\?([^?]*)\\?=").findAll(header)
        .joinToString("") { String(Base64.getDecoder().decode(it.groupValues[1]), Charsets.UTF_8) }


    @Test
    fun loginCodeByMail() {
        FakeSmtp().use { fake ->
            val letter = Letters.loginCode("048151")
            runBlocking { mailer(fake).send("pasha@example.com", letter.subject, letter.text) }

            val auth = fake.commands.single { it.startsWith("AUTH") }
            assertEquals("\u0000box@mail.ru\u0000пароль-приложения", String(Base64.getDecoder().decode(auth.removePrefix("AUTH PLAIN ")), Charsets.UTF_8))
            assertTrue("MAIL FROM:<box@mail.ru>" in fake.commands)
            assertTrue("RCPT TO:<pasha@example.com>" in fake.commands)
            assertEquals("QUIT", fake.commands.last())

            val (head, body) = fake.message.split("\n\n", limit = 2)
            val headers = head.lines().fold(mutableListOf<String>()) { acc, l -> if (l.startsWith(" ")) acc[acc.lastIndex] += l else acc += l; acc }
                .associate { it.substringBefore(": ") to it.substringAfter(": ") }
            assertEquals("Семсовет", decode(headers["From"]!!.substringBefore(" <")))
            assertTrue(headers["From"]!!.endsWith(" <box@mail.ru>"))
            assertEquals("Код для входа в Семсовет: 048151", decode(headers["Subject"]!!))
            assertEquals("Wed, 14 Oct 2026 13:30:00 GMT", headers["Date"])
            val decoded = String(Base64.getMimeDecoder().decode(body.trim()), Charsets.UTF_8)
            assertTrue("Ваш код для входа в Семсовет: 048151\r\n" in decoded, decoded)
            assertTrue("Он действует 10 минут." in decoded, decoded)
        }
    }

    @Test
    fun wrongPasswordAndRejectedAddress() {
        FakeSmtp().use { fake ->
            val e = assertFailsWith<MailException> { runBlocking { mailer(fake, password = "не тот").send("pasha@example.com", "s", "t") } }
            assertTrue("535" in e.message!!, e.message)
            assertFalse("не тот" in e.message!!, "пароля в ошибке быть не должно")
        }
        FakeSmtp(reject = "RCPT" to "550 5.1.1 <pasha@example.com>: user unknown").use { fake ->
            val e = assertFailsWith<MailException> { runBlocking { mailer(fake).send("pasha@example.com", "s", "t") } }
            assertTrue("550" in e.message!!, e.message)
            assertFalse("pasha@example.com" in e.message!!, "адреса в журнале сервера быть не должно: ${e.message}")
        }
        val closed = ServerSocket(0).use { it.localPort }
        val unreachable = SmtpMailer(SmtpClient("127.0.0.1", closed, SmtpSecurity.NONE, "u@mail.ru", "p"), "u@mail.ru")
        assertFailsWith<MailException> { runBlocking { unreachable.send("a@b.c", "s", "t") } }
        // Без шифрования — только на этом же компьютере (проверки в CI).
        val remote = SmtpMailer(SmtpClient("smtp.example.com", 25, SmtpSecurity.NONE, "u@mail.ru", "p"), "u@mail.ru")
        assertFailsWith<MailException> { runBlocking { remote.send("a@b.c", "s", "t") } }
    }

    @Test
    fun mailerFromSettings() {
        val base = mapOf(
            ServerConfig.DB_URL to "jdbc:postgresql://127.0.0.1/semsovet",
            ServerConfig.DB_USER to "semsovet",
            ServerConfig.DB_PASSWORD to "x",
        )
        assertIs<NoMailer>(ServerConfig.fromEnv(base).mailer())
        // Так их пишет deploy/setup.sh: порт и TLS из настроек Планово могут быть пустыми.
        val config = ServerConfig.fromEnv(
            base + mapOf(
                ServerConfig.SMTP_HOST to "smtp.mail.ru",
                ServerConfig.SMTP_PORT to "",
                ServerConfig.SMTP_TLS to "",
                ServerConfig.SMTP_USER to "box@mail.ru",
                ServerConfig.SMTP_PASSWORD to "секрет",
                ServerConfig.MAIL_FROM to "Семсовет <box@mail.ru>",
            ),
        )
        val smtp = config.smtp!!
        assertEquals(465, smtp.port)
        assertEquals(SmtpSecurity.SSL, smtp.security)
        assertEquals("Семсовет <box@mail.ru>", smtp.from)
        assertIs<SmtpMailer>(config.mailer())
        assertFalse("секрет" in config.toString(), config.toString())
        assertFalse("box@mail.ru" in config.toString(), config.toString())
        assertTrue("smtp.mail.ru:465 ssl, bo***@mail.ru" in config.toString(), config.toString())
        assertEquals(SmtpSecurity.STARTTLS, SmtpSecurity.parse(null, 587))
        val noFrom = ServerConfig.fromEnv(base + mapOf(ServerConfig.SMTP_HOST to "smtp.mail.ru", ServerConfig.SMTP_USER to "box@mail.ru"))
        assertEquals("Семсовет <box@mail.ru>", noFrom.smtp!!.from)
    }
}
