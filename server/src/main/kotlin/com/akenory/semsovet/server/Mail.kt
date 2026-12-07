package com.akenory.semsovet.server

import com.akenory.semsovet.core.account.LoginCodes
import com.akenory.semsovet.core.format.Plural
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Письма (коды входа). Не удалось отправить — [MailException]. */
interface Mailer {
    val enabled: Boolean get() = true

    suspend fun send(to: String, subject: String, text: String)
}

class MailException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Почта не настроена: вход по почте отвечает «не настроен». */
object NoMailer : Mailer {
    override val enabled = false

    override suspend fun send(to: String, subject: String, text: String) = throw MailException("Отправка писем не настроена")
}

/**
 * Письма через ящик по SMTP — ящик Планово на Mail.ru, как у Персоналки (architecture.md п. 6). Отправитель —
 * [from] («Семсовет <адрес ящика>»): чужой адрес Mail.ru не примет. В тексте ошибки адрес получателя заменён
 * на «<адрес>»: адресов людей в журнале сервера нет.
 */
class SmtpMailer(
    private val client: SmtpClient,
    private val from: String,
    private val now: () -> ZonedDateTime = { ZonedDateTime.now(ZoneOffset.UTC) },
) : Mailer {
    override suspend fun send(to: String, subject: String, text: String) {
        val message = MailMessage.build(from, to, subject, text, now())
        try {
            withContext(Dispatchers.IO) { client.send(mailAddress(from), to, message) }
        } catch (e: SmtpException) {
            throw MailException("${client.host}: ${e.message.orEmpty().replace(to, "<адрес>")}", e)
        } catch (e: java.io.IOException) {
            throw MailException("${client.host}:${client.port} недоступен: ${e.message.orEmpty().replace(to, "<адрес>")}", e)
        }
    }
}

/** Почта из настроек: есть ящик — SMTP, иначе письма не отправляются. */
fun ServerConfig.mailer(): Mailer {
    val smtp = smtp ?: return NoMailer
    return SmtpMailer(SmtpClient(smtp.host, smtp.port, smtp.security, smtp.user, smtp.password), smtp.from)
}

/** Письмо: тема и текст. */
data class Letter(val subject: String, val text: String)

object Letters {
    /** Код входа (01-family п. 1.1): код — и в теме, его видно прямо в уведомлении почты. */
    fun loginCode(code: String, minutes: Int = LoginCodes.VALID_MINUTES) = Letter(
        subject = "Код для входа в Семсовет: $code",
        text = """
            Ваш код для входа в Семсовет: $code

            Он действует ${Plural.count(minutes, "минуту", "минуты", "минут")}. Если вы не просили код, просто удалите это письмо: без кода в вашу семью никто не войдёт.

            Семсовет — подарки, покупки, меню и документы для всей семьи
        """.trimIndent(),
    )
}
