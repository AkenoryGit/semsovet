package com.akenory.semsovet.core.gifts

import com.akenory.semsovet.core.family.DateKind
import com.akenory.semsovet.core.family.ImportantDate
import com.akenory.semsovet.core.family.ImportantDates
import com.akenory.semsovet.core.format.Names
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Напоминание на телефоне: в [day] в [GiftReminders.HOUR]:00 по его часам. [id] — один и тот же при пересчёте. */
data class Reminder(val id: String, val day: LocalDate, val title: String, val text: String)

/**
 * Напоминания о поводах (02-gifts п. 2.7, шаг 2.9): за [DAYS_BEFORE] дней — «ДР Ани через 14 дней», «Пора решить
 * подарок». Только тем, кто дарит: свой день рождения не напоминаем. Без голосов и названий подарков — текст виден
 * на заблокированном экране. Телефон ставит их сам, без сервера; пересчёт — при каждом открытии.
 */
object GiftReminders {
    const val DAYS_BEFORE = 14
    const val HOUR = 10

    /** Насколько вперёд ставить: iPhone держит не больше 64 напоминаний, приложение открывают чаще. */
    const val AHEAD_DAYS = 90

    /** Что поставить на ближайшие [AHEAD_DAYS] дней: [me] — кто на телефоне, [names] — имена семьи. */
    fun plan(me: String, dates: List<ImportantDate>, names: Map<String, String>, today: LocalDate): List<Reminder> =
        ImportantDates.upcoming(dates.filter { it.personId != me }, today)
            .mapNotNull { up ->
                val day = up.next.minus(DatePeriod(days = DAYS_BEFORE))
                if (day < today || day > today.plus(DatePeriod(days = AHEAD_DAYS))) return@mapNotNull null
                val name = up.date.personId?.let(names::get)
                Reminder("${up.date.id}-${up.next}", day, "${title(up.date, name)} через ${DAYS_BEFORE} дней", text(up.date))
            }

    /** Когда показать — миллисекунды UTC: [HOUR]:00 по часам телефона. */
    fun at(reminder: Reminder, zone: TimeZone): Long = reminder.day.atTime(HOUR, 0).toInstant(zone).toEpochMilliseconds()

    private fun title(date: ImportantDate, name: String?): String = when {
        date.kind == DateKind.BIRTHDAY && name != null -> "ДР ${Names.genitive(name)}"
        else -> date.title
    }

    private fun text(date: ImportantDate): String = if (date.personId == null) "Пора решить подарки" else "Пора решить подарок"
}
