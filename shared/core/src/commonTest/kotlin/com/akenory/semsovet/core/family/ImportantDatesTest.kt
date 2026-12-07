package com.akenory.semsovet.core.family

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImportantDatesTest {
    private val today = LocalDate(2026, 12, 6)

    private fun own(title: String, date: LocalDate, yearly: Boolean = true, person: String? = null) =
        ImportantDate(title, title, date, yearly, person, DateKind.OWN)

    @Test
    fun nextOccurrence() {
        val anniversary = own("Годовщина", LocalDate(2015, 8, 22))
        assertEquals(LocalDate(2027, 8, 22), ImportantDates.next(anniversary, today))
        assertEquals(today, ImportantDates.next(own("Сегодня", LocalDate(2001, 12, 6)), today))
        assertEquals(LocalDate(2026, 12, 19), ImportantDates.next(own("ДР", LocalDate(1990, 12, 19)), today))
        // 29 февраля в обычный год — 28-го.
        assertEquals(LocalDate(2027, 2, 28), ImportantDates.next(own("Високосный", LocalDate(2016, 2, 29)), today))
        assertEquals(LocalDate(2028, 2, 29), ImportantDates.next(own("Високосный", LocalDate(2016, 2, 29)), LocalDate(2027, 3, 1)))
        // Разовая: впереди — она сама, прошла — не показываем.
        assertEquals(LocalDate(2027, 6, 20), ImportantDates.next(own("Выпускной", LocalDate(2027, 6, 20), yearly = false), today))
        assertNull(ImportantDates.next(own("Прошло", LocalDate(2026, 6, 20), yearly = false), today))
    }

    @Test
    fun familyListSortedByNext() {
        val people = mapOf("anya" to "Аня", "tema" to "Тёма")
        val profiles = mapOf("anya" to Profile(birthday = LocalDate(1990, 12, 19)), "tema" to Profile())
        val settings = mapOf(Holiday.FEB_23.field to "false")
        val dates = ImportantDates.all(people, profiles, settings, listOf(own("Годовщина", LocalDate(2015, 1, 10))), today)
        val list = ImportantDates.upcoming(dates, today)
        assertEquals(listOf("День рождения · Аня", "Новый год", "Годовщина", "8 марта"), list.map { it.date.title })
        assertEquals("anya", list.first().date.personId)
        assertEquals("сб 19.12 · через 13 дней", ImportantDates.whenText(list.first()))
    }

    @Test
    fun giftOccasionForPerson() {
        val people = mapOf("anya" to "Аня", "tema" to "Тёма", "nina" to "Нина")
        val profiles = mapOf("anya" to Profile(birthday = LocalDate(1990, 12, 19)), "tema" to Profile(birthday = LocalDate(2019, 3, 14)))
        val graduation = own("Выпускной", LocalDate(2026, 12, 25), yearly = false, person = "tema")
        val dates = ImportantDates.all(people, profiles, emptyMap(), listOf(graduation, own("Годовщина", LocalDate(2015, 12, 10))), today)
        // У Ани ближе всего её день рождения, у Тёмы — его выпускной, у Нины без даты рождения — Новый год.
        val anya = ImportantDates.occasion("anya", dates, today)!!
        assertEquals("ДР · сб 19.12 · через 13 дней", ImportantDates.occasionText(anya))
        assertEquals("Выпускной · пт 25.12 · через 19 дней", ImportantDates.occasionText(ImportantDates.occasion("tema", dates, today)!!))
        assertEquals("Новый год · чт 31.12 · через 25 дней", ImportantDates.occasionText(ImportantDates.occasion("nina", dates, today)!!))
        // Чужая годовщина и 8 марта — не повод дарить Нине; Новый год выключен — повода нет.
        val noNewYear = ImportantDates.all(people, profiles, mapOf(Holiday.NEW_YEAR.field to "false"), emptyList(), today)
        assertNull(ImportantDates.occasion("nina", noNewYear, today))
    }

    @Test
    fun afterOccasion() {
        val people = mapOf("anya" to "Аня", "nina" to "Нина")
        val profiles = mapOf("anya" to Profile(birthday = LocalDate(1990, 11, 30)))
        val dates = ImportantDates.all(people, profiles, emptyMap(), emptyList(), today)
        // 06.12.2026: ДР Ани было 30.11 — 6 дней назад, спрашиваем «Вам подарили?».
        val last = ImportantDates.lastOccasion("anya", dates, today)!!
        assertEquals(LocalDate(2026, 11, 30), last.next)
        assertEquals(6, last.inDays)
        assertEquals("на день рождения", ImportantDates.onText(ImportantDates.justPassed("anya", dates, today)!!.date))
        // У Нины последний повод — Новый год год назад: спрашивать поздно.
        assertEquals(LocalDate(2025, 12, 31), ImportantDates.lastOccasion("nina", dates, today)!!.next)
        assertNull(ImportantDates.justPassed("nina", dates, today))
        assertEquals("на Новый год", ImportantDates.onText(ImportantDates.lastOccasion("nina", dates, today)!!.date))
        // Через 14 дней после ДР ещё спрашиваем, через 15 — нет.
        assertEquals(14, ImportantDates.justPassed("anya", dates, LocalDate(2026, 12, 14))!!.inDays)
        assertNull(ImportantDates.justPassed("anya", dates, LocalDate(2026, 12, 15)))
        assertEquals(LocalDate(2026, 6, 20), ImportantDates.previous(own("Выпускной", LocalDate(2026, 6, 20), yearly = false), today))
    }

    @Test
    fun onlyAdultsEdit() {
        assertEquals(true, ImportantDates.canEdit(Person("p", Role.ADULT)))
        assertEquals(false, ImportantDates.canEdit(Person("p", Role.ADULT, left = true)))
        assertEquals(false, ImportantDates.canEdit(Person("t", Role.CHILD)))
        assertEquals(false, ImportantDates.canEdit(Person("n", Role.RELATIVE)))
    }

    @Test
    fun textsAndFields() {
        assertEquals("сегодня", ImportantDates.inDays(0))
        assertEquals("завтра", ImportantDates.inDays(1))
        assertEquals("через 2 дня", ImportantDates.inDays(2))
        assertEquals("через 21 день", ImportantDates.inDays(21))
        assertEquals("Годовщина свадьбы", ImportantDates.title("  Годовщина   свадьбы "))
        assertNull(ImportantDates.title(" "))
        assertNull(ImportantDates.title("я".repeat(61)))
        assertEquals(LocalDate(2015, 8, 22), ImportantDates.date("22.08.2015"))
        assertNull(ImportantDates.date("22.08"))

        val date = own("Выпускной", LocalDate(2027, 6, 20), yearly = false, person = "tema")
        assertEquals(date, ImportantDates.parse(date.id, ImportantDates.fields(date)))
        assertNull(ImportantDates.parse("x", ImportantDates.fields(date) + ("deleted" to "true")))
        assertNull(ImportantDates.parse("x", mapOf(ImportantDates.TITLE to "Без даты")))
    }
}
