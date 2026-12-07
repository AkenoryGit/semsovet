package com.akenory.semsovet.core.gifts

import com.akenory.semsovet.core.family.DateKind
import com.akenory.semsovet.core.family.ImportantDate
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class RemindersTest {
    private val today = LocalDate(2026, 12, 7)
    private val names = mapOf("pasha" to "Паша", "anya" to "Аня", "nina" to "бабушка Нина")
    private val dates = listOf(
        ImportantDate("birthday-anya", "День рождения · Аня", LocalDate(1992, 1, 10), yearly = true, personId = "anya", kind = DateKind.BIRTHDAY),
        ImportantDate("birthday-pasha", "День рождения · Паша", LocalDate(1990, 1, 5), yearly = true, personId = "pasha", kind = DateKind.BIRTHDAY),
        ImportantDate("birthday-nina", "День рождения · бабушка Нина", LocalDate(1950, 12, 15), yearly = true, personId = "nina", kind = DateKind.BIRTHDAY),
        ImportantDate("holiday-holiday_new_year", "Новый год", LocalDate(2026, 12, 31), yearly = true, personId = null, kind = DateKind.HOLIDAY),
        ImportantDate("own-1", "Годовщина свадьбы", LocalDate(2018, 6, 30), yearly = true, personId = null, kind = DateKind.OWN),
    )

    @Test
    fun fourteenDaysBeforeForGivers() {
        val plan = GiftReminders.plan("pasha", dates, names, today)
        assertEquals(
            listOf(
                Reminder("holiday-holiday_new_year-2026-12-31", LocalDate(2026, 12, 17), "Новый год через 14 дней", "Пора решить подарки"),
                Reminder("birthday-anya-2027-01-10", LocalDate(2026, 12, 27), "ДР Ани через 14 дней", "Пора решить подарок"),
            ),
            plan,
        )
        // Своего ДР нет; у бабушки ДР через 8 дней — напоминание уже прошло; годовщина — дальше 90 дней.
        assertEquals(listOf("ДР Паши через 14 дней", "Новый год через 14 дней"), GiftReminders.plan("anya", dates, names, LocalDate(2026, 12, 15)).map { it.title }.sorted())
    }
}
