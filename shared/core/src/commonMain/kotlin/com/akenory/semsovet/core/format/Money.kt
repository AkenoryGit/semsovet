package com.akenory.semsovet.core.format

/**
 * Деньги по-русски (CLAUDE.md → «Язык интерфейса»): «12 000 ₽» — разряды и знак рубля через узкий
 * неразрывный пробел (U+202F): строка не переносится посреди числа, а шрифт приложения его рисует.
 */
object Money {
    const val SPACE = ' '

    /** «12 000» — разряды по три цифры. */
    fun group(amount: Long): String {
        val digits = kotlin.math.abs(amount).toString()
        val grouped = digits.reversed().chunked(3).joinToString(SPACE.toString()).reversed()
        return if (amount < 0) "−$grouped" else grouped
    }

    /** «12 000 ₽». */
    fun rub(amount: Long): String = "${group(amount)}$SPACE₽"
}
