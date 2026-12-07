package com.akenory.semsovet.core.format

import kotlin.test.Test
import kotlin.test.assertEquals

class PluralTest {
    private fun minutes(n: Int) = Plural.count(n, "минута", "минуты", "минут")

    @Test
    fun formsByLastDigits() {
        assertEquals("1 минута", minutes(1))
        assertEquals("2 минуты", minutes(2))
        assertEquals("4 минуты", minutes(4))
        assertEquals("5 минут", minutes(5))
        assertEquals("0 минут", minutes(0))
        assertEquals("11 минут", minutes(11))
        assertEquals("12 минут", minutes(12))
        assertEquals("14 минут", minutes(14))
        assertEquals("21 минута", minutes(21))
        assertEquals("22 минуты", minutes(22))
        assertEquals("25 минут", minutes(25))
        assertEquals("101 минута", minutes(101))
        assertEquals("111 минут", minutes(111))
        assertEquals("минута", Plural.form(-1, "минута", "минуты", "минут"))
    }

    @Test
    fun waitsInWords() {
        assertEquals("1 секунду", Waits.text(0))
        assertEquals("1 секунду", Waits.text(1))
        assertEquals("40 секунд", Waits.text(40))
        assertEquals("42 секунды", Waits.text(42))
        assertEquals("89 секунд", Waits.text(89))
        assertEquals("2 минуты", Waits.text(90))
        assertEquals("5 минут", Waits.text(300))
        assertEquals("21 минуту", Waits.text(1260))
        assertEquals("59 минут", Waits.text(3540))
        // 59 минут с секундами — уже «1 час», а не «60 минут».
        assertEquals("1 час", Waits.text(3541))
        assertEquals("1 час", Waits.text(3600))
        assertEquals("2 часа", Waits.text(3601))
        assertEquals("24 часа", Waits.text(86_400))
    }
}
