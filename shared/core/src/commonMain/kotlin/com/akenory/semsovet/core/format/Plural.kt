package com.akenory.semsovet.core.format

/**
 * Склонение числительных (CLAUDE.md → «Язык интерфейса»): «1 минута», «3 минуты», «5 минут», «11 минут», «21 минута».
 * Все тексты с числами — через эти функции, и на телефоне, и в ответах сервера.
 */
object Plural {
    /** Форма слова для числа [n]: [one] — 1, 21, 101; [few] — 2–4, 22–24; [many] — 0, 5–20, 25–30. */
    fun form(n: Long, one: String, few: String, many: String): String {
        val abs = if (n < 0) -n else n
        return when {
            abs % 100 in 11..14 -> many
            abs % 10 == 1L -> one
            abs % 10 in 2..4 -> few
            else -> many
        }
    }

    fun form(n: Int, one: String, few: String, many: String): String = form(n.toLong(), one, few, many)

    /** Число и слово: «5 минут». */
    fun count(n: Int, one: String, few: String, many: String): String = "$n ${form(n, one, few, many)}"
}

/** Сроки ожидания для текстов «попробуйте через …». */
object Waits {
    /**
     * Сколько ждать, словами: до полутора минут — секундами («40 секунд»), дальше — минутами с округлением вверх
     * («2 минуты», «59 минут»), от часа — часами вверх («1 час»). Меньше секунды — «1 секунду».
     */
    fun text(seconds: Int): String {
        val s = seconds.coerceAtLeast(1)
        if (s < 90) return Plural.count(s, "секунду", "секунды", "секунд")
        val minutes = (s + 59) / 60
        if (minutes < 60) return Plural.count(minutes, "минуту", "минуты", "минут")
        return Plural.count((s + 3599) / 3600, "час", "часа", "часов")
    }

    /** Отсчёт на экране, минуты и секунды: «0:42», «1:00», «12:05»; меньше нуля — «0:00». */
    fun clock(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }
}
