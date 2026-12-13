package com.akenory.semsovet.core.format

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Даты по-русски (CLAUDE.md → «Язык интерфейса»): «вт 22.12», «22.12.2026», «сегодня», «вчера». День берётся
 * в поясе телефона: в 00:30 по Тюмени «сегодня» — уже новый день, хотя по UTC ещё вчера.
 */
object Dates {
    private val WEEKDAYS = mapOf(
        DayOfWeek.MONDAY to "пн",
        DayOfWeek.TUESDAY to "вт",
        DayOfWeek.WEDNESDAY to "ср",
        DayOfWeek.THURSDAY to "чт",
        DayOfWeek.FRIDAY to "пт",
        DayOfWeek.SATURDAY to "сб",
        DayOfWeek.SUNDAY to "вс",
    )

    /** День в поясе [zone] для времени [millis] (миллисекунды от 1970 года, UTC). */
    fun day(millis: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date

    /** «чт» — день недели коротко (хотелка «в меню на чт», 04-menu п. 4.1). */
    fun weekday(date: LocalDate): String = WEEKDAYS.getValue(date.dayOfWeek)

    /** «вт 22.12» — день недели и число без года. */
    fun short(date: LocalDate): String = "${WEEKDAYS.getValue(date.dayOfWeek)} ${two(date.day)}.${two(date.month.ordinal + 1)}"

    /** «22.12» — число без года и дня недели (праздник, день рождения). */
    fun dayMonth(date: LocalDate): String = "${two(date.day)}.${two(date.month.ordinal + 1)}"

    /** «22.12.2026». */
    fun full(date: LocalDate): String = "${two(date.day)}.${two(date.month.ordinal + 1)}.${date.year}"

    /**
     * Прошедший день коротко: «сегодня», «вчера», в этом году — «вт 22.12», раньше — «22.12.2025».
     * День позже сегодняшнего (часы телефона отстают) — «сегодня».
     */
    fun past(date: LocalDate, today: LocalDate): String = when {
        date >= today -> "сегодня"
        date == today.minus(DatePeriod(days = 1)) -> "вчера"
        date.year == today.year -> short(date)
        else -> full(date)
    }

    /**
     * Дата, набранная человеком: «14.03.2019», «14/03/2019», «14 03 2019». Не дата или год до 1900 и после
     * 2200 — null.
     */
    fun parse(text: String): LocalDate? {
        val parts = text.trim().split('.', '/', '-', ' ').filter { it.isNotEmpty() }.map { it.toIntOrNull() }
        if (parts.size != 3 || parts.any { it == null }) return null
        val (day, month, year) = parts.map { it!! }
        if (year !in 1900..2200) return null
        return runCatching { LocalDate(year, month, day) }.getOrNull()
    }

    private fun two(n: Int) = n.toString().padStart(2, '0')
}
