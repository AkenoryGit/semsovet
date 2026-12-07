package com.akenory.semsovet.core.account

import com.akenory.semsovet.core.format.Plural
import com.akenory.semsovet.core.format.Waits

/**
 * Правила входа по почте (01-family п. 1.1): общие для телефона и сервера — телефон не шлёт заведомо неверное,
 * сервер проверяет то же самое.
 */
object Emails {
    private val PATTERN = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""")

    /** Самый длинный адрес почты по правилам (RFC 5321). */
    const val MAX_LENGTH = 254

    /**
     * Адрес почты как ключ аккаунта: без пробелов по краям, маленькими буквами («Pasha@Example.com» и
     * «pasha@example.com» — один человек). Неверный — null.
     */
    fun normalize(text: String): String? = text.trim().lowercase().takeIf { it.length <= MAX_LENGTH && PATTERN.matches(it) }
}

/** Код из письма: 6 цифр, вход сам после шестой (design.md → «Макеты»). */
object LoginCodes {
    const val LENGTH = 6

    /** Сколько минут код действует — пишется в письме и на экране кода. */
    const val VALID_MINUTES = 10

    /** Неверных попыток на один код; дальше — «запросите новый». */
    const val MAX_ATTEMPTS = 5

    /** Из того, что ввели или вставили: только цифры, не больше шести («481 516» из письма — «481516»). */
    fun clean(text: String): String = text.filter { it in '0'..'9' }.take(LENGTH)

    /** Введены все шесть цифр — можно проверять. */
    fun isComplete(code: String): Boolean = code.length == LENGTH && code.all { it in '0'..'9' }
}

/** Тексты входа, которые собирает приложение само (тексты ошибок сервера приходят готовыми в `ErrorBody.message`). */
object LoginTexts {
    /** Сервер недоступен: нет сети, сервер выключен, обрыв. */
    const val OFFLINE = "Нет связи с сервером — проверьте интернет"

    /** Ответ не от Семсовета или без понятной ошибки (страница Caddy, обрыв посреди ответа). */
    const val SERVER = "Сервер не отвечает — попробуйте позже"

    /** Телефон не шлёт заведомо неверный адрес; текст — как у сервера. */
    const val EMAIL_WRONG = "Проверьте адрес почты"

    /** Через сколько секунд можно попросить код снова, если сервер не сказал. */
    const val RESEND_SECONDS = 60

    /** Под письмом на экране кода: «Код действует 10 минут.» */
    fun validFor(minutes: Int): String = "Код действует ${Plural.count(minutes, "минуту", "минуты", "минут")}."

    /** «Отправить снова через 0:42», а когда можно — «Отправить снова». */
    fun resend(secondsLeft: Int): String = if (secondsLeft > 0) "Отправить снова через ${Waits.clock(secondsLeft)}" else "Отправить снова"
}
