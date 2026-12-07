package com.akenory.semsovet.core.format

/**
 * Имена в родительном падеже: «идея Паши», «Идея для Ани», «список бабушки Нины» (шаг 2.7). Правила — для
 * обычных русских имён; чего не знаем (латиница, несклоняемые «Тео», «Мари») — оставляем как есть.
 */
object Names {
    private const val HUSHING = "гкхжшщч"
    private const val UNCHANGED = "еёиоуыэю"
    private val SPECIAL = mapOf("пётр" to "петра", "петр" to "петра", "павел" to "павла", "лев" to "льва", "любовь" to "любови")

    fun genitive(name: String): String = name.trim().split(' ').joinToString(" ") { word(it) }

    private fun word(word: String): String {
        if (word.length < 2 || word.any { it.isLetter() && it.lowercaseChar() !in 'а'..'я' && it.lowercaseChar() != 'ё' } || word.any { !it.isLetter() && it != '-' }) return word
        val lower = word.lowercase()
        SPECIAL[lower]?.let { return keepCase(word, it) }
        val last = lower.last()
        val stem = word.dropLast(1)
        return when {
            last == 'я' -> stem + "и"
            last == 'а' -> stem + if (lower[lower.length - 2] in HUSHING) "и" else "ы"
            last == 'й' || last == 'ь' -> stem + "я"
            last in UNCHANGED -> word
            else -> word + "а"
        }
    }

    private fun keepCase(word: String, lower: String): String =
        if (word.first().isUpperCase()) lower.replaceFirstChar { it.uppercaseChar() } else lower
}
