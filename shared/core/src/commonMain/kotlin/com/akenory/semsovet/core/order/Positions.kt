package com.akenory.semsovet.core.order

/**
 * Дробные позиции для порядка (architecture.md п. 3.3): желания по важности, разделы магазина.
 *
 * Позиция — строка из цифр 0–9, A–Z, a–z, порядок — обычное сравнение строк. Чтобы переставить запись,
 * меняется позиция только её одной — между соседями. Поэтому перестановки на двух телефонах не ломают
 * друг друга. Если два телефона одновременно поставили разные записи на одно место, позиции совпадут —
 * тогда порядок решает идентификатор записи ([compare]), у всех телефонов одинаково.
 */
object Positions {
    private const val DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    private val ZERO = DIGITS[0]

    /** Позиция первой записи в пустом списке. */
    fun first(): String = between(null, null)

    /** Позиция строго между [before] и [after]; `null` — края списка. */
    fun between(before: String?, after: String?): String {
        before?.let { require(isValid(it)) { "Неверная позиция: «$it»" } }
        after?.let { require(isValid(it)) { "Неверная позиция: «$it»" } }
        if (before != null && after != null) require(before < after) { "Позиции не по порядку: «$before» и «$after»" }
        return midpoint(before ?: "", after)
    }

    /**
     * Позиция для вставки на место [index] в списке позиций [sorted] (по порядку). Если на этом месте стоят
     * записи с одинаковой позицией, новая встаёт сразу после них.
     */
    fun forIndex(sorted: List<String>, index: Int): String {
        require(index in 0..sorted.size)
        val before = sorted.getOrNull(index - 1)
        val after = sorted.drop(index).firstOrNull { before == null || it > before }
        return between(before, after)
    }

    /** Порядок записей: по позиции, при равных позициях — по идентификатору. */
    fun compare(positionA: String, idA: String, positionB: String, idB: String): Int =
        compareValuesBy(positionA to idA, positionB to idB, { it.first }, { it.second })

    fun isValid(position: String): Boolean =
        position.isNotEmpty() && position.last() != ZERO && position.all { it in DIGITS }

    // Середина между дробями 0.a и 0.b по основанию 62 (b == null — единица). Без нулей в конце,
    // чтобы перед любой позицией всегда нашлось место.
    private fun midpoint(a: String, b: String?): String {
        if (b != null) {
            var n = 0
            while (n < b.length && (a.getOrNull(n) ?: ZERO) == b[n]) n++
            if (n > 0) return b.substring(0, n) + midpoint(a.drop(n), b.substring(n))
        }
        val digitA = if (a.isNotEmpty()) DIGITS.indexOf(a[0]) else 0
        val digitB = if (b != null) DIGITS.indexOf(b[0]) else DIGITS.length
        return if (digitB - digitA > 1) {
            DIGITS[(digitA + digitB + 1) / 2].toString()
        } else if (b != null && b.length > 1) {
            b.substring(0, 1)
        } else {
            DIGITS[digitA] + midpoint(a.drop(1), null)
        }
    }
}
