package com.akenory.semsovet.core.format

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class DatesTest {
    private val today = LocalDate(2026, 12, 22)

    @Test
    fun shortAndFull() {
        assertEquals("вт 22.12", Dates.short(today))
        assertEquals("пн 05.01", Dates.short(LocalDate(2026, 1, 5)))
        assertEquals("вс 06.12", Dates.short(LocalDate(2026, 12, 6)))
        assertEquals("22.12.2026", Dates.full(today))
        assertEquals("01.02.2025", Dates.full(LocalDate(2025, 2, 1)))
    }

    @Test
    fun typedDates() {
        assertEquals(LocalDate(2019, 3, 14), Dates.parse(" 14.03.2019 "))
        assertEquals(LocalDate(2019, 3, 14), Dates.parse("14/3/2019"))
        assertEquals(LocalDate(2027, 6, 20), Dates.parse("20 06 2027"))
        assertEquals(null, Dates.parse("31.02.2019"))
        assertEquals(null, Dates.parse("14.03.19"))
        assertEquals(null, Dates.parse("14.03"))
        assertEquals(null, Dates.parse("завтра"))
        assertEquals("08.03", Dates.dayMonth(LocalDate(2027, 3, 8)))
    }

    @Test
    fun pastDays() {
        assertEquals("сегодня", Dates.past(today, today))
        assertEquals("вчера", Dates.past(LocalDate(2026, 12, 21), today))
        assertEquals("пт 18.12", Dates.past(LocalDate(2026, 12, 18), today))
        assertEquals("22.12.2025", Dates.past(LocalDate(2025, 12, 22), today))
        // Вчера — через Новый год.
        assertEquals("вчера", Dates.past(LocalDate(2025, 12, 31), LocalDate(2026, 1, 1)))
        // Часы телефона отстали — «завтра» не бывает.
        assertEquals("сегодня", Dates.past(LocalDate(2026, 12, 23), today))
    }

    @Test
    fun dayInPhoneZone() {
        // 21.12.2026 20:30 UTC — в Тюмени (UTC+5) уже 22.12, 01:30.
        val millis = 1_797_885_000_000L
        assertEquals(LocalDate(2026, 12, 21), Dates.day(millis, TimeZone.UTC))
        assertEquals(LocalDate(2026, 12, 22), Dates.day(millis, TimeZone.of("Asia/Yekaterinburg")))
    }

    @Test
    fun countdownClock() {
        assertEquals("0:42", Waits.clock(42))
        assertEquals("0:05", Waits.clock(5))
        assertEquals("1:00", Waits.clock(60))
        assertEquals("12:05", Waits.clock(725))
        assertEquals("0:00", Waits.clock(0))
        assertEquals("0:00", Waits.clock(-3))
    }
}
