package com.akenory.semsovet.core.account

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
