package com.akenory.semsovet.core.wire

import kotlin.test.*

class GarageTest {
    private val car = Car("a", "me", "Авто", 500, tasks = listOf(
        GarageTask("1", "Масло", estimate = 1234, due = "2026-03-01", atKm = 600),
        GarageTask("2", "Осмотр", Urgency.NOW),
    ))

    @Test fun thresholdsAndOrder() {
        assertEquals("2", car.ordered().first().id)
        assertEquals(1, car.alerts("2026-02-28").size)
        assertEquals(2, car.alerts("2026-03-01").size)
        assertEquals(2, car.copy(km = 600).alerts("2026-02-28").size)
    }

    @Test fun completion() {
        val record = ServiceEntry("3", "Масло", "2026-02-28", km = 400, cost = parseKopecks("12,5"))
        val next = car.record(record, "1")
        assertTrue(next.valid())
        assertEquals(500, next.km)
        assertEquals(1250L, next.spent("2026"))
        assertEquals(0L, next.planned())
        assertFailsWith<IllegalArgumentException> { next.record(record.copy(id = "4"), "1") }
        assertFalse(car.record(record.copy(date = "2026-02-29")).valid())
        assertNull(parseKopecks("-1"))
    }

    @Test fun recurringMaintenance() {
        val task = car.tasks.first().copy(everyKm = 8000, everyMonths = 1)
        val next = car.copy(tasks = listOf(task)).record(ServiceEntry("done", "ТО", "2028-01-31", km = 600), task.id)
        assertTrue(next.valid())
        assertEquals(8600, next.tasks.single().atKm)
        assertEquals("2028-02-29", next.tasks.single().due)
        assertEquals("done", next.tasks.single().source)
        assertNotEquals(task.id, next.tasks.single().id)
    }

    @Test fun legacyAndAmounts() {
        val old = WireJson.decodeFromString(Car.serializer(),
            """{"id":"a","owner":"me","name":"Авто","entries":[{"id":"e","title":"ТО","date":"2025-12-31","photo":true,"cost":99}]}""")
        assertTrue(old.valid())
        assertTrue(old.entries.single().photo)
        assertEquals(0, old.entries.single().extraPhotos)
        val current = old.copy(make = "Volkswagen", model = "Golf V", year = 2006, paint = 0x173660)
            .record(ServiceEntry("new", "Работа", "2026-01-01", cost = parseKopecks("10,01"), photo = true, extraPhotos = 3))
        assertEquals(current, WireJson.decodeFromString(Car.serializer(), WireJson.encodeToString(Car.serializer(), current)))
        assertEquals(0L, current.spent("2024"))
        assertEquals(99L, current.spent("2025"))
        assertEquals(1001L, current.spent("2026-01"))
        assertEquals("11,00 ₽", rubles(current.spent()))
        assertFalse(current.copy(paint = -1).valid())
        assertFalse(current.copy(year = 22).valid())
    }

    @Test fun privateByDefault() {
        assertFalse(car.sees("other"))
        assertFalse(car.copy(everyone = true).edits("other"))
        assertTrue(car.copy(editors = setOf("other")).sees("other"))
    }
}
